package monikas.videomemory;

import java.util.ArrayList;
import java.util.List;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/** Перебирает имена объектов OpenGL порциями. Вызывать только на потоке рендера. */
final class GlCensus {
    /** Столько имён подряд без единого объекта считаются концом списка. */
    private static final int GAP = 20_000;
    private static final int CLOCK_EVERY = 32;
    private static final int TEXTURE_TARGET = 0x1006;
    private static final int TEXTURE_BUFFER = 0x8C2A;
    private static final int TEXTURE_CUBE_MAP = 0x8513;
    private static final int CLIENT_SIDE_BITS = 0x0040 | 0x0200;

    record Item(int kind, int name, int target, int format, int width, int height, int depth, int levels, int samples,
                long bytes, boolean compressed, boolean clientSide, boolean view) {
    }

    final List<Item> items = new ArrayList<>();
    final int[] glErrors = new int[2];
    long longestStepNanos;
    long totalNanos;
    int steps;
    private final int[] known;
    private int kind;
    private int name;
    private int last;

    GlCensus(int[] known) {
        this.known = known;
        this.last = known[0];
    }

    static boolean supported() {
        return GL.getCapabilities().OpenGL45;
    }

    boolean step(long budgetNanos) {
        long start = System.nanoTime();
        glErrors[0] += drainErrors();
        try {
            while (kind < 3) {
                for (int i = 0; i < CLOCK_EVERY && name - last < GAP; i++) {
                    name++;
                    Item item = read();
                    if (item != null) {
                        items.add(item);
                        last = Math.max(last, name);
                    }
                }
                if (name - last >= GAP) {
                    kind++;
                    name = 0;
                    last = kind < 3 ? known[kind] : 0;
                }
                if (System.nanoTime() - start > budgetNanos) {
                    break;
                }
            }
        } finally {
            // Игра бросает исключение, если находит чужую ошибку OpenGL.
            glErrors[1] += drainErrors();
            long took = System.nanoTime() - start;
            longestStepNanos = Math.max(longestStepNanos, took);
            totalNanos += took;
            steps++;
        }
        return kind >= 3;
    }

    private static int drainErrors() {
        int count = 0;
        while (count < 100 && GL11C.glGetError() != 0) {
            count++;
        }
        return count;
    }

    private Item read() {
        return switch (kind) {
            case Creators.TEXTURES -> GL11C.glIsTexture(name) ? texture() : null;
            case Creators.BUFFERS -> GL15C.glIsBuffer(name) ? buffer() : null;
            default -> GL30C.glIsRenderbuffer(name) ? renderbuffer() : null;
        };
    }

    private Item texture() {
        boolean view = Creators.isView(name);
        // Драйвер AMD отвечает ошибкой на запрос TEXTURE_TARGET у буферной текстуры.
        if (level(0, 0x8C2D) != 0) {
            return new Item(kind, name, TEXTURE_BUFFER, 0, 0, 0, 0, 0, 0, 0, false, false, view);
        }
        int target = GL45C.glGetTextureParameteri(name, TEXTURE_TARGET);
        int width = level(0, 0x1000);
        if (width == 0) {
            return new Item(kind, name, target, 0, 0, 0, 0, 0, 0, 0, false, false, view);
        }
        int height = Math.max(1, level(0, 0x1001));
        int depth = Math.max(1, level(0, 0x8071));
        int format = level(0, 0x1003);
        int samples = Math.max(1, level(0, 0x9106));
        boolean compressed = level(0, 0x86A1) != 0;
        int faces = target == TEXTURE_CUBE_MAP ? 6 : 1;
        int most = samples > 1 ? 1 : 32 - Integer.numberOfLeadingZeros(Math.max(width, Math.max(height, depth)));
        long bits = compressed ? 0 : texelBits();
        long bytes = 0;
        int levels = 0;
        while (levels < most) {
            long levelWidth = levels == 0 ? width : level(levels, 0x1000);
            if (levelWidth == 0) {
                break;
            }
            if (compressed) {
                bytes += (long) level(levels, 0x86A0) * faces;
            } else {
                long texels = levelWidth * Math.max(1, level(levels, 0x1001)) * Math.max(1, level(levels, 0x8071));
                bytes += texels * bits / 8 * samples * faces;
            }
            levels++;
        }
        return new Item(kind, name, target, format, width, height, depth * faces, levels, samples, bytes, compressed, false, view);
    }

    private int level(int level, int parameter) {
        return GL45C.glGetTextureLevelParameteri(name, level, parameter);
    }

    private long texelBits() {
        int colour = level(0, 0x805C) + level(0, 0x805D) + level(0, 0x805E) + level(0, 0x805F) + level(0, 0x8C3F);
        return padded(colour, level(0, 0x884A), level(0, 0x88F1));
    }

    /** Карты не хранят 24 и 48 бит на точку: такие форматы занимают 32 и 64. */
    static long padded(int colour, int depth, int stencil) {
        int paddedColour = colour == 24 ? 32 : colour == 48 ? 64 : colour;
        int paddedDepth = depth == 24 && stencil == 0 ? 32 : depth;
        return paddedColour + paddedDepth + stencil;
    }

    private Item buffer() {
        long bytes = GL45C.glGetNamedBufferParameteri64(name, 0x8764);
        boolean storage = GL45C.glGetNamedBufferParameteri(name, 0x821F) != 0;
        boolean clientSide = storage && (GL45C.glGetNamedBufferParameteri(name, 0x8220) & CLIENT_SIDE_BITS) != 0;
        int usage = GL45C.glGetNamedBufferParameteri(name, 0x8765);
        return new Item(kind, name, 0, usage, 0, 0, 0, 0, 0, bytes, false, clientSide, false);
    }

    private Item renderbuffer() {
        int width = renderbuffer(0x8D42);
        int height = renderbuffer(0x8D43);
        int samples = Math.max(1, renderbuffer(0x8CAB));
        int colour = renderbuffer(0x8D50) + renderbuffer(0x8D51) + renderbuffer(0x8D52) + renderbuffer(0x8D53);
        long bits = padded(colour, renderbuffer(0x8D54), renderbuffer(0x8D55));
        long bytes = (long) width * height * samples * bits / 8;
        return new Item(kind, name, 0, renderbuffer(0x8D44), width, height, 1, 1, samples, bytes, false, false, false);
    }

    private int renderbuffer(int parameter) {
        return GL45C.glGetNamedRenderbufferParameteri(name, parameter);
    }
}
