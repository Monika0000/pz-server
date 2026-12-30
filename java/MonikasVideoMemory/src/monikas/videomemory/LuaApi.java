package monikas.videomemory;

import se.krka.kahlua.integration.annotations.LuaMethod;

/** Перепись без клавиши: из консоли отладки или из испытаний. */
public final class LuaApi {
    private LuaApi() {
    }

    @LuaMethod(name = "monikasVideoMemoryCensus", global = true)
    public static boolean census() {
        Worker.request();
        return Main.active();
    }
}
