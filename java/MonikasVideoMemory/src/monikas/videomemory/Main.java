package monikas.videomemory;

import java.nio.file.Path;
import me.zed_0xff.zombie_buddy.PatchEngine;
import zombie.ZomboidFileSystem;
import zombie.core.Core;

public final class Main {
    public static final String VERSION = "0.3.0";
    private static final String GAME_VERSION = "42.23.0";
    private static final String VIEWPOINT_VERSION = "0.1.7.2";
    private static volatile boolean active;

    private Main() {
    }

    public static void main(String[] args) {
        try {
            start();
        } catch (Throwable error) {
            fail(error);
        }
    }

    public static boolean active() {
        return active;
    }

    public static void log(String message) {
        System.out.println("[MonikasVideoMemory] " + message);
    }

    public static void fail(Throwable error) {
        active = false;
        log(VERSION + " switched off by an error: " + error);
        error.printStackTrace(System.out);
    }

    private static void start() throws Exception {
        Path folder = Path.of(ZomboidFileSystem.instance.getCacheDir(), "Lua", "MonikasVideoMemory");
        Settings settings = Settings.load(folder.resolve("settings.properties"));
        if (!settings.enabled()) {
            log(VERSION + " is off in " + folder.resolve("settings.properties"));
            return;
        }
        String mismatch = mismatch();
        if (mismatch != null) {
            log(VERSION + " is off: " + mismatch);
            return;
        }
        active = true;
        if (settings.depthTiles()) {
            DepthTiles.enable();
        }
        // ZombieBuddy сам применяет патчи только из пакета Main, поэтому выключенный мод не меняет ни одного класса.
        PatchEngine.applyPatches("monikas.videomemory.hooks", null);
        Worker.start(settings, folder);
        log(VERSION + " is on (depthTiles " + settings.depthTiles() + "), press "
                + settings.keyName() + " for a video memory census, reports go to " + folder);
    }

    private static String mismatch() {
        String game = Core.getInstance().getGameVersion().toString();
        if (!GAME_VERSION.equals(game)) {
            return "checked with the game " + GAME_VERSION + ", this is " + game;
        }
        String viewpoint = Viewpoint.version();
        if (viewpoint != null && !VIEWPOINT_VERSION.equals(viewpoint)) {
            return "checked with Viewpoint " + VIEWPOINT_VERSION + ", this is " + viewpoint;
        }
        return null;
    }
}
