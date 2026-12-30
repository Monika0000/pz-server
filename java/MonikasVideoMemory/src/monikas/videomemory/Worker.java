package monikas.videomemory;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import zombie.core.opengl.RenderThread;
import zombie.input.GameKeyboard;

/** Ждёт клавишу и проводит перепись. На поток рендера уходят только короткие порции вызовов OpenGL. */
final class Worker {
    private static final long STEP_NANOS = 2_000_000;
    private static final long PAUSE_MILLIS = 10;
    private static final long POLL_MILLIS = 20;
    private static final long STEP_TIMEOUT_SECONDS = 60;

    private interface GlWork {
        void run() throws Throwable;
    }

    private static volatile boolean requested;

    private final Settings settings;
    private final Path folder;
    private int number;

    private Worker(Settings settings, Path folder) {
        this.settings = settings;
        this.folder = folder;
    }

    static void start(Settings settings, Path folder) {
        Thread thread = new Thread(new Worker(settings, folder)::loop, "MonikasVideoMemory");
        thread.setDaemon(true);
        thread.start();
    }

    static void request() {
        requested = true;
    }

    private void loop() {
        try {
            boolean wasDown = false;
            while (Main.active()) {
                boolean down = GameKeyboard.isKeyDown(settings.key());
                if (requested || down && !wasDown) {
                    requested = false;
                    tryCensus();
                }
                wasDown = down;
                Thread.sleep(POLL_MILLIS);
            }
        } catch (Throwable error) {
            Main.fail(error);
        }
    }

    /** Неудачная перепись не выключает мод: экономия памяти от неё не зависит. */
    private void tryCensus() {
        try {
            census();
        } catch (Throwable error) {
            Main.log("census " + number + " failed: " + error);
        }
    }

    private void census() throws Throwable {
        number++;
        Report report = new Report(number);
        report.readState();
        Main.log("census " + number + " started");
        Owners owners = Owners.read();
        int[] known = {owners.highestTexture(), 0, 0};
        GlCensus[] census = new GlCensus[1];
        onRenderThread(() -> {
            if (!GlCensus.supported()) {
                throw new IllegalStateException("the census needs OpenGL 4.5");
            }
            report.readCard();
            for (int i = 0; i < known.length; i++) {
                known[i] = Math.max(known[i], Creators.highest(i));
            }
            census[0] = new GlCensus(known);
        });
        boolean[] done = new boolean[1];
        while (!done[0]) {
            onRenderThread(() -> done[0] = census[0].step(STEP_NANOS));
            Thread.sleep(PAUSE_MILLIS);
        }
        onRenderThread(() -> report.assign(census[0], owners));
        Path file = report.write(folder);
        Main.log("census " + number + " is written: " + file);
        if (WindowsMemory.supported()) {
            WindowsMemory.beep();
        }
    }

    private static void onRenderThread(GlWork work) throws Throwable {
        CountDownLatch finished = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        RenderThread.queueInvokeOnRenderContext(() -> {
            try {
                work.run();
            } catch (Throwable error) {
                failure[0] = error;
            } finally {
                finished.countDown();
            }
        });
        if (!finished.await(STEP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("the render thread did not answer for " + STEP_TIMEOUT_SECONDS + " s");
        }
        if (failure[0] != null) {
            throw failure[0];
        }
    }
}
