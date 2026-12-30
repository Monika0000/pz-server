package monikas.videomemory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/**
 * Испытания: подключается к запущенной игре через jcmd JVMTI.agent_load.
 * Команды: set ключ значение; get ключ; frames секунд; memory.
 */
public final class VmAgent {
    public static void agentmain(String arguments) throws Exception {
        String[] parts = arguments.split(",");
        String answer;
        try {
            answer = switch (parts[1]) {
                case "set" -> set(parts[2], parts[3]);
                case "get" -> String.valueOf(text(setting(parts[2])));
                case "frames" -> frames(Double.parseDouble(parts[2]));
                case "memory" -> memory();
                default -> "unknown command " + parts[1];
            };
        } catch (Throwable error) {
            answer = "error " + error;
        }
        Path file = Path.of(parts[0]);
        Path draft = Path.of(parts[0] + ".tmp");
        Files.writeString(draft, answer + "\n");
        Files.move(draft, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static Object setting(String key) throws Exception {
        Method find = Class.forName("viewpoint.platform.LiveSettings").getDeclaredMethod("find", String.class);
        find.setAccessible(true);
        Object setting = find.invoke(null, key);
        if (setting == null) {
            throw new IllegalArgumentException("no setting " + key);
        }
        return setting;
    }

    private static Object text(Object setting) throws Exception {
        Method text = setting.getClass().getDeclaredMethod("text");
        text.setAccessible(true);
        return text.invoke(setting);
    }

    private static String set(String key, String value) throws Exception {
        Object setting = setting(key);
        Object before = text(setting);
        Method read = setting.getClass().getDeclaredMethod("read", String.class);
        read.setAccessible(true);
        read.invoke(setting, value);
        return key + ": " + before + " -> " + text(setting);
    }

    /** Время кадров за последние секунды по данным Viewpoint. */
    private static String frames(double seconds) throws Exception {
        Class<?> times = Class.forName("viewpoint.platform.FrameTimes");
        long[] at = (long[]) field(times, "at");
        float[] interval = (float[]) field(times, "intervalMs");
        long count = (long) field(times, "count");
        long since = System.nanoTime() - (long) (seconds * 1e9);
        float[] taken = new float[4064];
        int size = 0;
        for (long i = count - 1; i >= 0 && size < taken.length && at[(int) (i & 4095)] >= since; i--) {
            taken[size++] = interval[(int) (i & 4095)];
        }
        float[] sorted = Arrays.copyOf(taken, size);
        Arrays.sort(sorted);
        double sum = 0;
        for (float value : sorted) {
            sum += value;
        }
        return String.format(Locale.ROOT, "frames %d mean %.2f p50 %.2f p99 %.2f p99.9 %.2f worst %.2f over33 %d over50 %d", size, sum / size,
                at(sorted, 0.5), at(sorted, 0.99), at(sorted, 0.999), at(sorted, 1), over(sorted, 33.4f), over(sorted, 50));
    }

    private static float at(float[] sorted, double part) {
        return sorted.length == 0 ? 0 : sorted[(int) Math.min(sorted.length - 1, Math.floor(part * sorted.length))];
    }

    private static int over(float[] sorted, float limit) {
        int count = 0;
        for (float value : sorted) {
            count += value > limit ? 1 : 0;
        }
        return count;
    }

    private static Object field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static String memory() throws Exception {
        try {
            WindowsMemory.Usage usage = WindowsMemory.read();
            WindowsMemory.Program self = usage.self();
            return String.format(Locale.ROOT, "card %d game %d shared %d others %d budget %d", usage.adapterDedicated() >> 20,
                    self.dedicated() >> 20, self.shared() >> 20, usage.adapterDedicated() - self.dedicated() >> 20, usage.budget() >> 20);
        } catch (Throwable error) {
            throw new Exception(error);
        }
    }
}
