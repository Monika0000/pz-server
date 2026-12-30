package monikas.videomemory;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import zombie.asset.Asset;
import zombie.core.textures.TextureID;
import zombie.core.textures.TextureIDAssetManager;

/** Относит объекты OpenGL к владельцам. */
final class Owners {
    enum Group {
        GAME_RELOADABLE("Текстуры игры и модов, которые можно перечитать с диска"),
        GAME_INTERFACE("Интерфейс, шрифты, карта"),
        GAME_PATHLESS("Текстуры игры без пути"),
        GAME_TARGETS("Цели рендера игры"),
        VIEWPOINT("Viewpoint"),
        OTHER("Остальной код"),
        EARLY("Создано до загрузки мода");

        final String title;

        Group(String title) {
            this.title = title;
        }
    }

    record Owner(Group group, String name, String detail, int flags) {
    }

    private static final int TARGET_FLAGS = 16 | 512;
    private static final int TRIES = 20;
    private static final String PACK = "@pack@/";
    private static final Pattern WORKSHOP = Pattern.compile("/108600/(\\d+)/mods/([^/]+)/");
    private static final Pattern LOCAL_MOD = Pattern.compile("/(?:mods|workshop/[^/]+/contents/mods)/([^/]+)/", Pattern.CASE_INSENSITIVE);
    private static final List<String> INTERFACE_PACKS = List.of("UI", "UI2", "ApComUI", "IconsMoveables", "RadioIcons", "Mechanics", "Clock2x");
    private static final List<String> WRAPPERS = List.of("viewpoint.platform.Gl.", "viewpoint.platform.GlProgram.");

    private final Map<Integer, String> paths = new HashMap<>();

    /** Таблицу меняет поток игры, поэтому при столкновении чтение повторяется. */
    static Owners read() throws InterruptedException {
        for (int i = 1; ; i++) {
            try {
                Owners owners = new Owners();
                for (Object value : TextureIDAssetManager.instance.getAssetTable().values().toArray()) {
                    TextureID texture = (TextureID) (Asset) value;
                    if (texture != null && texture.getID() > 0) {
                        owners.paths.put(texture.getID(), Creators.path(texture));
                    }
                }
                return owners;
            } catch (RuntimeException collision) {
                if (i == TRIES) {
                    throw collision;
                }
                Thread.sleep(10);
            }
        }
    }

    int highestTexture() {
        return paths.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    Owner of(GlCensus.Item item) {
        String callers = Creators.callers(item.kind(), item.name());
        if (item.kind() == Creators.TEXTURES) {
            Creators.GameTexture made = Creators.gameTexture(item.name());
            String path = made != null && made.path() != null ? made.path() : paths.get(item.name());
            int flags = made == null ? -1 : made.flags();
            if (made != null && (flags & TARGET_FLAGS) != 0) {
                return new Owner(Group.GAME_TARGETS, "TextureID, флаги " + flags, path == null ? "" : path, flags);
            }
            if (path != null) {
                return file(path, flags);
            }
            if (made != null) {
                return new Owner(Group.GAME_PATHLESS, "TextureID из пикселей", "", flags);
            }
        }
        return callers == null ? new Owner(Group.EARLY, "неизвестно", "", -1) : code(callers);
    }

    private static Owner file(String path, int flags) {
        if (path.startsWith(PACK)) {
            String rest = path.substring(PACK.length());
            int slash = rest.lastIndexOf('/');
            String pack = slash < 0 ? rest : rest.substring(0, slash);
            Group group = INTERFACE_PACKS.contains(pack) ? Group.GAME_INTERFACE : Group.GAME_RELOADABLE;
            return new Owner(group, "пакет " + pack, path, flags);
        }
        String slashed = path.replace('\\', '/');
        String lower = slashed.toLowerCase(Locale.ROOT);
        boolean ui = lower.contains("media/ui/") || lower.contains("/fonts/") || lower.contains("media/maps/");
        Group group = ui ? Group.GAME_INTERFACE : Group.GAME_RELOADABLE;
        Matcher workshop = WORKSHOP.matcher(slashed);
        if (workshop.find()) {
            return new Owner(group, "PNG мода " + workshop.group(2) + " (" + workshop.group(1) + ")", path, flags);
        }
        Matcher local = LOCAL_MOD.matcher(slashed);
        if (local.find()) {
            return new Owner(group, "PNG мода " + local.group(1), path, flags);
        }
        return new Owner(group, "PNG игры", path, flags);
    }

    private static Owner code(String callers) {
        String owner = null;
        for (String caller : callers.split(" < ")) {
            if (WRAPPERS.stream().noneMatch(caller::startsWith)) {
                owner = caller;
                break;
            }
        }
        if (owner == null) {
            owner = callers;
        }
        String className = owner.substring(0, Math.max(0, owner.lastIndexOf('.')));
        int nested = className.indexOf('$');
        if (nested > 0) {
            className = className.substring(0, nested);
        }
        Group group = className.startsWith("viewpoint.") ? Group.VIEWPOINT
                : className.equals("zombie.core.textures.TextureFBO") ? Group.GAME_TARGETS : Group.OTHER;
        return new Owner(group, className, callers, -1);
    }
}
