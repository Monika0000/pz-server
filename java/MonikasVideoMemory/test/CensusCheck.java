package monikas.videomemory;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL44;
import org.lwjgl.opengl.GL45;

/** Проверка без игры: скрытое окно, объекты известного размера, настоящий загрузчик патчей ZombieBuddy. */
public final class CensusCheck {
    private static Instrumentation instrumentation;
    private static int failures;

    public static void premain(String arguments, Instrumentation given) {
        instrumentation = given;
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] arguments) throws Throwable {
        GLFW.glfwInit();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        long window = GLFW.glfwCreateWindow(64, 64, "check", 0, 0);
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        System.out.println(GL11.glGetString(GL11.GL_RENDERER));

        int early = texture(256, 256, 0x8058, false);
        Class<?> loader = Class.forName("me.zed_0xff.zombie_buddy.Loader");
        Field field = loader.getDeclaredField("g_instrumentation");
        field.setAccessible(true);
        field.set(null, instrumentation);
        Field jars = loader.getDeclaredField("g_known_jars");
        jars.setAccessible(true);
        ((java.util.Set<Object>) jars.get(null)).add(java.nio.file.Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        Field active = Main.class.getDeclaredField("active");
        active.setAccessible(true);
        active.setBoolean(null, true);
        me.zed_0xff.zombie_buddy.PatchEngine.applyPatches("monikas.videomemory.hooks", null);

        Map<Integer, Long> textures = new HashMap<>();
        textures.put(early, 256L * 256 * 4);
        int plain = texture(1024, 512, 0x8058, false);
        textures.put(plain, 1024L * 512 * 4);
        int mipped = texture(1024, 1024, 0x8058, true);
        textures.put(mipped, mips(1024, 1024, 4));
        int packed = texture(1024, 1024, 0x84EE, false);
        textures.put(packed, 1024L * 1024);
        int half = texture(640, 360, 0x881A, false);
        textures.put(half, 640L * 360 * 8);
        int layered = GL45.glCreateTextures(0x8C1A);
        GL45.glTextureStorage3D(layered, 4, 0x8058, 512, 512, 10);
        textures.put(layered, 10 * (512L * 512 + 256 * 256 + 128 * 128 + 64 * 64) * 4);
        int view = GL11.glGenTextures();
        GL43.glTextureView(view, 0x0DE1, layered, 0x8058, 0, 1, 3, 1);
        int depth = texture(800, 600, 0x81A6, false);
        textures.put(depth, 800L * 600 * 4);
        int multisampled = GL45.glCreateTextures(0x9100);
        GL45.glTextureStorage2DMultisample(multisampled, 4, 0x8058, 128, 128, true);
        textures.put(multisampled, 128L * 128 * 4 * 4);
        int buffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 12345678L, GL15.GL_STATIC_DRAW);
        int mapped = GL45.glCreateBuffers();
        GL45.glNamedBufferStorage(mapped, 1048576L, GL44.GL_MAP_PERSISTENT_BIT | GL30.GL_MAP_WRITE_BIT);
        int texel = GL11.glGenTextures();
        GL11.glBindTexture(0x8C2A, texel);
        org.lwjgl.opengl.GL31.glTexBuffer(0x8C2A, 0x8058, buffer);
        int render = GL30.glGenRenderbuffers();
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, render);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, 0x88F0, 1920, 1080);
        int[] several = new int[3];
        GL11.glGenTextures(several);
        expect("no errors from the setup", 0, GL11.glGetError());

        GlCensus census = new GlCensus(new int[]{Creators.highest(0), Creators.highest(1), Creators.highest(2)});
        while (!census.step(2_000_000)) {
            GL11.glFlush();
        }
        System.out.printf("steps %d, total %.1f ms, longest %.1f ms%n", census.steps, census.totalNanos / 1e6, census.longestStepNanos / 1e6);
        expect("errors", 0, census.glErrors[0] + census.glErrors[1]);
        Map<String, GlCensus.Item> found = new HashMap<>();
        census.items.forEach(item -> found.put(item.kind() + "/" + item.name(), item));
        textures.forEach((name, bytes) -> {
            GlCensus.Item item = found.get("0/" + name);
            System.out.println("  " + Formats.name(item.format()) + " " + item);
            expect("texture " + name, bytes, item.bytes());
        });
        expect("compressed", 1, found.get("0/" + packed).compressed() ? 1 : 0);
        expect("view", 1, found.get("0/" + view).view() ? 1 : 0);
        expect("texel buffer has no size", 0, found.get("0/" + texel).bytes());
        expect("buffer", 12345678L, found.get("1/" + buffer).bytes());
        expect("mapped", 1, found.get("1/" + mapped).clientSide() ? 1 : 0);
        expect("renderbuffer", 1920L * 1080 * 4, found.get("2/" + render).bytes());
        expect("early has no creator", 1, Creators.callers(0, early) == null ? 1 : 0);
        for (String callers : new String[]{Creators.callers(0, plain), Creators.callers(0, layered), Creators.callers(1, buffer),
                Creators.callers(1, mapped), Creators.callers(2, render), Creators.callers(0, several[2])}) {
            expect("creator " + callers, 1, callers != null && callers.startsWith("monikastest") || callers != null && callers.isEmpty() ? 1 : 0);
        }

        long start = System.nanoTime();
        WindowsMemory.Usage usage = WindowsMemory.read();
        System.out.printf("Windows read in %.0f ms%n%s%n", (System.nanoTime() - start) / 1e6, usage);
        expect("the own process is listed", 1, usage.self().dedicated() > 0 ? 1 : 0);
        System.out.println(failures == 0 ? "PASSED" : "FAILED: " + failures);
        System.exit(failures == 0 ? 0 : 1);
    }

    private static int texture(int width, int height, int format, boolean mips) {
        int name = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        boolean depth = format == 0x81A6;
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, width, height, 0, depth ? 0x1902 : 0x1908, 0x1401, (ByteBuffer) null);
        if (mips) {
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        }
        return name;
    }

    private static long mips(int width, int height, int texel) {
        long bytes = 0;
        for (; width > 0 || height > 0; width /= 2, height /= 2) {
            bytes += (long) Math.max(1, width) * Math.max(1, height) * texel;
        }
        return bytes;
    }

    private static void expect(String what, long wanted, long got) {
        if (wanted != got) {
            failures++;
            System.out.println("  WRONG " + what + ": wanted " + wanted + ", got " + got);
        }
    }
}
