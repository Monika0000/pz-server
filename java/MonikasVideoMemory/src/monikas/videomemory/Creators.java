package monikas.videomemory;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import zombie.core.textures.TextureID;

/** Кто создал объект OpenGL. Всё вызывается только на потоке рендера. */
public final class Creators {
    static final int TEXTURES = 0;
    static final int BUFFERS = 1;
    static final int RENDERBUFFERS = 2;
    private static final int CALLERS = 4;
    private static final StackWalker WALKER = StackWalker.getInstance();

    /** Текстура игры. Движок стирает флаги и путь к странице пакета сразу после заливки. */
    record GameTexture(String path, int flags) {
    }

    private static final String[][] callers = new String[3][1024];
    private static final Map<String, String> known = new HashMap<>();
    private static final Map<Integer, GameTexture> gameTextures = new HashMap<>();
    private static final Map<Integer, Boolean> views = new HashMap<>();
    private static final int[] highest = new int[3];
    private static VarHandle paramFlags;
    private static int startedFlags;

    private Creators() {
    }

    public static void created(int kind, int name) {
        if (!Main.active()) {
            return;
        }
        try {
            remember(kind, name, callers());
        } catch (Throwable error) {
            Main.fail(error);
        }
    }

    public static void created(int kind, IntBuffer names) {
        if (!Main.active()) {
            return;
        }
        try {
            String callers = callers();
            for (int i = names.position(); i < names.limit(); i++) {
                remember(kind, names.get(i), callers);
            }
        } catch (Throwable error) {
            Main.fail(error);
        }
    }

    public static void created(int kind, int[] names) {
        created(kind, IntBuffer.wrap(names));
    }

    public static void viewed(int name) {
        if (Main.active()) {
            views.put(name, Boolean.TRUE);
        }
    }

    public static void textureStarted(TextureID texture) {
        if (!Main.active()) {
            return;
        }
        try {
            if (texture.assetParams == null) {
                startedFlags = TextureID.useCompressionOption ? 4 : 0;
                return;
            }
            if (paramFlags == null) {
                Class<?> owner = TextureID.TextureIDAssetParams.class;
                paramFlags = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, "flags", int.class);
            }
            startedFlags = (int) paramFlags.get(texture.assetParams);
        } catch (Throwable error) {
            Main.fail(error);
        }
    }

    public static void textureMade(TextureID texture) {
        if (!Main.active()) {
            return;
        }
        try {
            gameTextures.put(texture.getID(), new GameTexture(path(texture), startedFlags));
        } catch (Throwable error) {
            Main.fail(error);
        }
    }

    static String path(TextureID texture) {
        if (texture.getPath() != null && texture.getPath().getPath() != null) {
            return texture.getPath().getPath();
        }
        return texture.getPathFileName();
    }

    static String callers(int kind, int name) {
        return name < callers[kind].length ? callers[kind][name] : null;
    }

    static GameTexture gameTexture(int name) {
        return gameTextures.get(name);
    }

    static boolean isView(int name) {
        return views.containsKey(name);
    }

    static int highest(int kind) {
        return highest[kind];
    }

    private static void remember(int kind, int name, String callers) {
        if (name <= 0) {
            return;
        }
        if (name >= Creators.callers[kind].length) {
            Creators.callers[kind] = Arrays.copyOf(Creators.callers[kind], Math.max(name + 1, Creators.callers[kind].length * 2));
        }
        Creators.callers[kind][name] = callers;
        highest[kind] = Math.max(highest[kind], name);
        // Драйвер выдаёт имена удалённых объектов повторно.
        if (kind == TEXTURES) {
            gameTextures.remove(name);
            views.remove(name);
        }
    }

    private static String callers() {
        String chain = WALKER.walk(frames -> {
            List<String> names = new ArrayList<>(CALLERS);
            frames.filter(frame -> !skipped(frame.getClassName()))
                    .limit(CALLERS)
                    .forEach(frame -> names.add(frame.getClassName() + "." + frame.getMethodName()));
            return String.join(" < ", names);
        });
        String same = known.putIfAbsent(chain, chain);
        return same == null ? chain : same;
    }

    private static boolean skipped(String className) {
        return className.startsWith("org.lwjgl.") || className.startsWith("monikas.") || className.startsWith("java.");
    }
}
