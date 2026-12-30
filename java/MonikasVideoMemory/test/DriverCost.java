package monikas.videomemory;

import java.nio.ByteBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.system.MemoryUtil;

/**
 * Сколько видеопамяти драйвер на самом деле тратит на один объект. Аргумент — номер опыта: драйвер придерживает
 * освобождённую память, поэтому каждому опыту нужен свой процесс. Игра во время замера должна быть закрыта.
 */
public final class DriverCost {
    private static int only;
    private static int pauses;
    private static long pauseNanos;
    private static int idle;
    private static int asked;
    private static int maxLevel = -1;
    private static boolean backwards;
    private static final ByteBuffer PIXELS = MemoryUtil.memCalloc(4096 * 4096 * 4);

    public static void main(String[] arguments) throws Throwable {
        GLFW.glfwInit();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        long window = GLFW.glfwCreateWindow(64, 64, "cost", 0, 0);
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        for (int i = 0; i < PIXELS.capacity(); i += 4) {
            PIXELS.putInt(i, i * 2654435 ^ i >>> 7);
        }
        only = arguments.length > 0 ? Integer.parseInt(arguments[0]) : 0;
        measure("R8 128x256", 3000, 32, () -> image(0x1903, 0x1903, 128, 256, 1));
        measure("RGBA8 128x256 then R8", 3000, 32, () -> again(image(0x1908, 0x1908, 128, 256, 1), 0x1903));
        measure("RGBA8 128x256 empty then R8", 3000, 32, () -> again(empty(0x1908, 128, 256), 0x1903));
        measure("RGBA8 128x256 then R8 storage, same name", 3000, 32, () -> {
            int name = image(0x1908, 0x1908, 128, 256, 1);
            GL42.glTexStorage2D(GL11.GL_TEXTURE_2D, 1, 0x8229, 128, 256);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 128, 256, 0x1903, 0x1401, PIXELS);
            use();
            return name;
        });
        measure("RGBA8 128x256 then 0x0 then R8", 3000, 32, () -> {
            int name = image(0x1908, 0x1908, 128, 256, 1);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, 0x1908, 0, 0, 0, 0x1908, 0x1401, (ByteBuffer) null);
            return again(name, 0x1903);
        });
        measure("RGBA8 128x256", 3000, 128, () -> image(0x1908, 0x1908, 128, 256, 1));
        measure("RGBA8 256x256, 9 levels", 1000, 341, () -> image(0x1908, 0x1908, 256, 256, 9));
        measure("DXT3 1024, 1 level", 300, 1024, () -> image(0x84EE, 0x1908, 1024, 1024, 1));
        measure("DXT3 1024, 11 levels one by one", 300, 1365, () -> image(0x84EE, 0x1908, 1024, 1024, 11));
        measure("DXT3 1024, 11 levels, MAX_LEVEL first", 300, 1365, () -> {
            maxLevel = 10;
            return image(0x84EE, 0x1908, 1024, 1024, 11);
        });
        measure("DXT3 1024, 11 levels, smallest first", 300, 1365, () -> {
            backwards = true;
            return image(0x84EE, 0x1908, 1024, 1024, 11);
        });
        measure("DXT3 1024, 11 levels, storage", 300, 1365, () -> levels(0x83F2, 1024, 1024, 11));
        measure("RGBA8 1024, 11 levels one by one", 200, 5461, () -> image(0x1908, 0x1908, 1024, 1024, 11));
        measure("RGBA8 1024, 11 levels, storage", 200, 5461, () -> levels(0x8058, 1024, 1024, 11));
        measure("DXT3 512x512", 1000, 256, () -> image(0x84EE, 0x1908, 512, 512, 1));
        measure("DXT3 512x512 storage", 1000, 256, () -> levels(0x83F2, 512, 512, 1));
        measure("RGBA8 1024x1024", 200, 4096, () -> image(0x1908, 0x1908, 1024, 1024, 1));
        measure("RGBA8 1024x1024 storage", 200, 4096, () -> levels(0x8058, 1024, 1024, 1));
        measure("RGBA8 2064x2064 storage, 4 levels", 60, 22187, () -> levels(0x8058, 2064, 2064, 4));
        measure("buffer 4 KiB", 5000, 4, () -> buffer(4096));
        measure("depth buffer D24S8 4096x4096, cleared", 12, 65536, () -> depth(4096, 4096));
        measure("R8 128x256 empty then R8", 3000, 32, () -> again(empty(0x1903, 128, 256), 0x1903));
        measure("RGBA8 256x256, 9 levels, storage", 1000, 341, () -> levels(0x8058, 256, 256, 9));
        measure("RGBA8 256x256, generated levels", 1000, 341, () -> {
            int name = image(0x1908, 0x1908, 256, 256, 1);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            return name;
        });
        measure("RGBA8 1024x1024, frame every 2", 200, 4096, () -> {
            int name = image(0x1908, 0x1908, 1024, 1024, 1);
            if (name % 2 == 0) {
                GLFW.glfwSwapBuffers(GLFW.glfwGetCurrentContext());
            }
            return name;
        });
        measure("RGBA8 1024x1024, finish every 2", 200, 4096, () -> {
            int name = image(0x1908, 0x1908, 1024, 1024, 1);
            if (name % 2 == 0) {
                GL11.glFinish();
            }
            return name;
        });
        measure("RGBA8 1024x1024, 8 s of idle frames after", 200, 4096, () -> {
            idle = 8000;
            return image(0x1908, 0x1908, 1024, 1024, 1);
        });
        measure("R8 as RGBA8, new name", 3000, 32, () -> {
            GL11.glDeleteTextures(empty(0x1908, 128, 256));
            return image(0x1903, 0x1903, 128, 256, 1);
        });
        measure("RGBA8 1024x1024, flush every 4", 200, 4096, () -> paused(4, GL11::glFlush));
        measure("RGBA8 1024x1024, finish every 8", 200, 4096, () -> paused(8, GL11::glFinish));
        measure("RGBA8 1024x1024, finish every 16", 200, 4096, () -> paused(16, GL11::glFinish));
        measure("RGBA8 1024x1024, flush every 1", 200, 4096, () -> paused(1, GL11::glFlush));
        measure("RGBA8 256 9 levels, finish every 24", 1000, 341, () -> {
            int name = image(0x1908, 0x1908, 256, 256, 9);
            if (name % 24 == 0) {
                GL11.glFinish();
            }
            return name;
        });
        measure("DXT3 1024 11 levels, finish every 4", 300, 1365, () -> {
            int name = image(0x84EE, 0x1908, 1024, 1024, 11);
            if (name % 4 == 0) {
                GL11.glFinish();
            }
            return name;
        });
        measure("DXT3 512x512, finish every 16", 1000, 256, () -> {
            int name = image(0x84EE, 0x1908, 512, 512, 1);
            if (name % 16 == 0) {
                GL11.glFinish();
            }
            return name;
        });
        measure("target RGBA 1024 empty twice", 200, 4096, () -> {
            int name = empty(0x1908, 1024, 1024);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, 0x1908, 1024, 1024, 0, 0x1908, 0x1401, (ByteBuffer) null);
            return name;
        });
        System.out.println("OpenGL error 0x" + Integer.toHexString(GL11.glGetError()));
        System.exit(0);
    }

    private static void measure(String title, int count, double wantedKib, java.util.function.IntSupplier make) throws Throwable {
        if (asked++ != only) {
            return;
        }
        long before = settled();
        long[] taken = new long[2];
        for (int half = 0; half < 2; half++) {
            for (int i = 0; i < count / 2; i++) {
                make.getAsInt();
            }
            long now = settled();
            taken[half] = now - before;
            before = now;
        }
        double each = count / 2 * 1024.0;
        System.out.printf("%-44s x%-5d wanted %6.0f KiB, taken %8.1f then %8.1f, ratio %.2f%n", title, count, wantedKib, taken[0] / each,
                taken[1] / each, (taken[0] + taken[1]) / 2 / each / wantedKib);
        if (pauses > 0) {
            System.out.printf("   wanted pauses %d, %.2f ms each%n", pauses, pauseNanos / 1e6 / pauses);
        }
    }

    private static long settled() throws Throwable {
        GL11.glFinish();
        for (int i = 0; i < 12 + idle / 40; i++) {
            Thread.sleep(40);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GLFW.glfwSwapBuffers(GLFW.glfwGetCurrentContext());
            GL11.glFinish();
        }
        Thread.sleep(400);
        WindowsMemory.Usage usage = WindowsMemory.read();
        return usage.local() + usage.nonLocal();
    }

    private static int image(int internal, int format, int width, int height, int levels) {
        int name = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, levels > 1 ? 9987 : 9729);
        if (maxLevel >= 0) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, 0x813D, maxLevel);
        }
        for (int i = 0; i < levels; i++) {
            int level = backwards ? levels - 1 - i : i;
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, level, internal, Math.max(1, width >> level), Math.max(1, height >> level), 0, format, 0x1401, PIXELS);
        }
        use();
        return name;
    }

    private static int empty(int format, int width, int height) {
        int name = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, 9729);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, width, height, 0, format, 0x1401, (ByteBuffer) null);
        return name;
    }

    private static int paused(int every, Runnable pause) {
        int name = image(0x1908, 0x1908, 1024, 1024, 1);
        if (name % every == 0) {
            long start = System.nanoTime();
            pause.run();
            pauses++;
            pauseNanos += System.nanoTime() - start;
        }
        return name;
    }

    private static int again(int name, int format) {
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, 128, 256, 0, format, 0x1401, PIXELS);
        use();
        return name;
    }

    private static int levels(int internal, int width, int height, int levels) {
        int name = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, levels > 1 ? 9987 : 9729);
        GL42.glTexStorage2D(GL11.GL_TEXTURE_2D, levels, internal, width, height);
        for (int level = 0; level < levels; level++) {
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, level, 0, 0, Math.max(1, width >> level), Math.max(1, height >> level), 0x1908, 0x1401, PIXELS);
        }
        use();
        return name;
    }

    private static void use() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBegin(GL11.GL_TRIANGLES);
        GL11.glTexCoord2f(0, 0);
        GL11.glVertex2f(-1, -1);
        GL11.glTexCoord2f(1, 0);
        GL11.glVertex2f(1, -1);
        GL11.glTexCoord2f(0, 1);
        GL11.glVertex2f(-1, 1);
        GL11.glEnd();
    }

    private static int buffer(int bytes) {
        int name = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, name);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, PIXELS.slice(0, bytes), GL15.GL_STATIC_DRAW);
        return name;
    }

    private static int depth(int width, int height) {
        int frame = GL30.glGenFramebuffers();
        int name = GL30.glGenRenderbuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, name);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, 0x88F0, width, height);
        GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, 0x821A, GL30.GL_RENDERBUFFER, name);
        GL11.glDrawBuffer(0);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        return name;
    }
}
