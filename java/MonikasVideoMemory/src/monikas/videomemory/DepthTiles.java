package monikas.videomemory;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import zombie.core.textures.Texture;
import zombie.tileDepth.TileDepthTexture;

/**
 * Игра создаёт текстуру глубины плитки как RGBA8 и тут же заливает её заново как R8. Драйвер AMD оставляет за ней
 * место от первого формата с запасом: 190-280 КиБ вместо 32. Здесь пустая текстура сразу создаётся в R8.
 */
public final class DepthTiles {
    private static final int GL_RED = 0x1903;
    private static volatile boolean on;
    private static VarHandle texture;

    private DepthTiles() {
    }

    static void enable() throws ReflectiveOperationException {
        texture = MethodHandles.privateLookupIn(TileDepthTexture.class, MethodHandles.lookup())
                .findVarHandle(TileDepthTexture.class, "texture", Texture.class);
        on = true;
    }

    public static void prepare(TileDepthTexture tile) {
        if (!on || !Main.active()) {
            return;
        }
        try {
            if (texture.get(tile) == null) {
                Texture made = new Texture(tile.getWidth(), tile.getHeight(), 0, GL_RED, GL_RED);
                made.setNameOnly("DEPTH_" + tile.getName());
                texture.set(tile, made);
            }
        } catch (Throwable error) {
            Main.fail(error);
        }
    }
}
