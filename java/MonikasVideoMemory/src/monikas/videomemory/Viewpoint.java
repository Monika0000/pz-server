package monikas.videomemory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import viewpoint.platform.Build;
import viewpoint.platform.Pool;

/** Все обращения к классам Viewpoint: без него мод тоже должен работать. */
final class Viewpoint {
    record PoolUse(String setting, long used, long cap) {
    }

    private Viewpoint() {
    }

    static String version() {
        try {
            return Build.VERSION;
        } catch (LinkageError missing) {
            return null;
        }
    }

    static List<PoolUse> pools() {
        List<PoolUse> pools = new ArrayList<>();
        try {
            for (Field field : Pool.class.getFields()) {
                if (field.getType() == Pool.class) {
                    Pool pool = (Pool) field.get(null);
                    pools.add(new PoolUse(pool.setting(), pool.used(), pool.cap()));
                }
            }
        } catch (LinkageError | ReflectiveOperationException missing) {
            pools.clear();
        }
        return pools;
    }
}
