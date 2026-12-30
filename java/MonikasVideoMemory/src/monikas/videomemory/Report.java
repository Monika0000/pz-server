package monikas.videomemory;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import monikas.videomemory.GlCensus.Item;
import monikas.videomemory.Owners.Group;
import monikas.videomemory.Owners.Owner;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import zombie.GameWindow;
import zombie.ZomboidFileSystem;
import zombie.characters.IsoPlayer;
import zombie.core.Core;
import zombie.network.GameClient;

final class Report {
    private static final double MIB = 1048576.0;
    private static final int TOP_OBJECTS = 200;
    private static final int TOP_SIZES = 60;
    private static final int TOP_PROGRAMS = 15;
    private static final int COMPRESS = 4;
    private static final String[] KINDS = {"текстура", "буфер", "рендербуфер"};

    private record Entry(Item item, Owner owner) {
        long bytes() {
            return item.view() ? 0 : item.bytes();
        }
    }

    private static final class Sum {
        int count;
        long bytes;

        void add(long more) {
            count++;
            bytes += more;
        }
    }

    private final int number;
    private final LocalDateTime time = LocalDateTime.now();
    private final StringBuilder text = new StringBuilder();
    private final List<Entry> entries = new ArrayList<>();
    private WindowsMemory.Usage windows;
    private String windowsError;
    private String card = "";
    private String driverMemory = "";
    private String state = "";
    private GlCensus census;

    Report(int number) {
        this.number = number;
    }

    void readState() {
        if (WindowsMemory.supported()) {
            try {
                windows = WindowsMemory.read();
            } catch (Throwable error) {
                windowsError = error.toString();
            }
        }
        IsoPlayer player = IsoPlayer.getInstance();
        Object current = GameWindow.states.current;
        state = String.format(Locale.ROOT, "%s%s%s", current == null ? "?" : current.getClass().getSimpleName(),
                GameClient.client ? ", сервер" : "",
                player == null ? "" : String.format(Locale.ROOT, ", игрок %.0f, %.0f, %.0f", player.getX(), player.getY(), player.getZ()));
    }

    void readCard() {
        card = GL11C.glGetString(GL11C.GL_RENDERER) + ", " + GL11C.glGetString(GL11C.GL_VERSION);
        if (GL.getCapabilities().GL_ATI_meminfo) {
            int[] texture = new int[4];
            GL11C.glGetIntegerv(0x87FC, texture);
            driverMemory = String.format(Locale.ROOT, "GL_ATI_meminfo: свободно %d МиБ, самый большой блок %d МиБ; в общей памяти свободно %d МиБ",
                    texture[0] / 1024, texture[1] / 1024, texture[2] / 1024);
        } else if (GL.getCapabilities().GL_NVX_gpu_memory_info) {
            driverMemory = String.format(Locale.ROOT, "GL_NVX_gpu_memory_info: свободно %d из %d МиБ, вытеснено %d МиБ",
                    GL11C.glGetInteger(0x9049) / 1024, GL11C.glGetInteger(0x9048) / 1024, GL11C.glGetInteger(0x904B) / 1024);
        }
    }

    void assign(GlCensus census, Owners owners) {
        this.census = census;
        for (Item item : census.items) {
            entries.add(new Entry(item, owners.of(item)));
        }
        entries.sort(Comparator.comparingLong(Entry::bytes).reversed());
    }

    Path write(Path folder) throws IOException {
        header();
        card();
        totals();
        owners();
        formats();
        pools();
        sizes();
        objects();
        settings();
        Files.createDirectories(folder);
        String name = "census-" + time.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path file = folder.resolve(name + ".txt");
        Files.writeString(file, text);
        Files.writeString(folder.resolve(name + ".csv"), csv());
        return file;
    }

    private void line(String format, Object... values) {
        text.append(String.format(Locale.ROOT, format, values)).append('\n');
    }

    private void title(String title) {
        text.append("\n== ").append(title).append(" ==\n");
    }

    private void header() {
        Core core = Core.getInstance();
        line("Перепись видеопамяти %d, %s", number, time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        line("Мод %s, игра %s, Viewpoint %s", Main.VERSION, core.getGameVersion(), Viewpoint.version());
        line("Карта: %s", card);
        line("Состояние: %s, игра запущена %d мин назад", state, ManagementFactory.getRuntimeMXBean().getUptime() / 60_000);
        line("Экран %dx%d, сжатие текстур %s, maxTextureSize %d, maxVehicleTextureSize %d", core.getScreenWidth(), core.getScreenHeight(),
                core.getOptionTextureCompression() ? "включено" : "выключено", core.getOptionMaxTextureSize(), core.getOptionMaxVehicleTextureSize());
        line("Перепись заняла на потоке рендера %.1f мс за %d порций, самая долгая %.1f мс; ошибок OpenGL до неё %d, из-за неё %d",
                census.totalNanos / 1e6, census.steps, census.longestStepNanos / 1e6, census.glErrors[0], census.glErrors[1]);
    }

    private void card() {
        title("Карта");
        if (windows == null) {
            line("Данных Windows нет%s", windowsError == null ? "" : ": " + windowsError);
        } else {
            WindowsMemory.Program self = windows.self();
            line("%s, выделенной памяти %.0f МиБ", windows.adapter(), windows.dedicatedTotal() / MIB);
            line("DXGI, процесс игры: занято %.0f из бюджета %.0f МиБ, в общей памяти %.0f МиБ", windows.local() / MIB, windows.budget() / MIB,
                    windows.nonLocal() / MIB);
            line("Счётчики Windows, вся карта: выделенная %.0f МиБ, общая %.0f МиБ", windows.adapterDedicated() / MIB, windows.adapterShared() / MIB);
            line("Игра: выделенная %.0f МиБ, общая %.0f МиБ", self.dedicated() / MIB, self.shared() / MIB);
            line("Всё, кроме игры: выделенная %.0f МиБ, общая %.0f МиБ", (windows.adapterDedicated() - self.dedicated()) / MIB,
                    (windows.adapterShared() - self.shared()) / MIB);
            line("%12s %10s  %s", "выделенная", "общая", "программа");
            windows.programs().stream().limit(TOP_PROGRAMS).forEach(program -> line("%12.0f %10.0f  %s (%d)", program.dedicated() / MIB,
                    program.shared() / MIB, program.name(), program.pid()));
        }
        if (!driverMemory.isEmpty()) {
            line("%s", driverMemory);
        }
    }

    private void totals() {
        title("Сводка, МиБ");
        long all = 0;
        long clientSide = 0;
        for (int kind = 0; kind < KINDS.length; kind++) {
            Sum sum = new Sum();
            for (Entry entry : entries) {
                if (entry.item().kind() == kind) {
                    sum.add(entry.bytes());
                    clientSide += entry.item().clientSide() ? entry.bytes() : 0;
                }
            }
            all += sum.bytes;
            line("%10.1f  %6d шт.  %s", sum.bytes / MIB, sum.count, List.of("текстуры", "буферы", "рендербуферы").get(kind));
        }
        line("%10.1f  всего видно через OpenGL, из них %.1f в буферах с постоянным отображением (драйвер может держать их в обычной памяти)",
                all / MIB, clientSide / MIB);
        if (windows != null) {
            WindowsMemory.Program self = windows.self();
            line("%10.1f  не видно через OpenGL: Vulkan, экранные буферы, шейдеры, выравнивание (выделенная и общая память игры минус строка выше)",
                    (self.dedicated() + self.shared() - all) / MIB);
        }
        text.append('\n');
        Map<Group, Sum> groups = new EnumMap<>(Group.class);
        for (Entry entry : entries) {
            groups.computeIfAbsent(entry.owner().group(), ignored -> new Sum()).add(entry.bytes());
        }
        for (Group group : Group.values()) {
            Sum sum = groups.getOrDefault(group, new Sum());
            line("%10.1f  %6d шт.  %s", sum.bytes / MIB, sum.count, group.title);
        }
    }

    private void owners() {
        title("Владельцы, МиБ");
        table(entry -> entry.owner().group().title + ": " + entry.owner().name(), entry -> true, Integer.MAX_VALUE);
    }

    private void formats() {
        title("Форматы текстур игры, МиБ");
        Predicate<Entry> game = entry -> entry.item().kind() == 0 && entry.owner().group().ordinal() <= Group.GAME_PATHLESS.ordinal();
        table(entry -> entry.owner().group().title + ": " + Formats.name(entry.item().format()), game, Integer.MAX_VALUE);
        Sum ignored = new Sum();
        Sum unknown = new Sum();
        for (Entry entry : entries) {
            if (game.test(entry) && !entry.item().compressed()) {
                if (entry.owner().flags() < 0) {
                    unknown.add(entry.bytes());
                } else if ((entry.owner().flags() & COMPRESS) != 0) {
                    ignored.add(entry.bytes());
                }
            }
        }
        line("Сжатие запрошено, но текстура не сжата: %d шт., %.1f МиБ", ignored.count, ignored.bytes / MIB);
        line("Не сжаты, запрос неизвестен (созданы до мода): %d шт., %.1f МиБ", unknown.count, unknown.bytes / MIB);
    }

    private void pools() {
        List<Viewpoint.PoolUse> pools = Viewpoint.pools();
        if (pools.isEmpty()) {
            return;
        }
        title("Пулы Viewpoint, МиБ (часть живёт в обычной памяти или на диске)");
        line("%10s %8s  %s", "занято", "лимит", "настройка");
        pools.stream().sorted(Comparator.comparingLong(Viewpoint.PoolUse::used).reversed())
                .forEach(pool -> line("%10.1f %8.0f  %s", pool.used() / MIB, pool.cap() / MIB, pool.setting()));
    }

    private void sizes() {
        title("Одинаковые объекты, первые " + TOP_SIZES + ", МиБ");
        table(entry -> shape(entry.item()) + "  " + entry.owner().name(), entry -> true, TOP_SIZES);
    }

    private void table(Function<Entry, String> key, Predicate<Entry> filter, int limit) {
        Map<String, Sum> sums = new HashMap<>();
        for (Entry entry : entries) {
            if (filter.test(entry)) {
                sums.computeIfAbsent(key.apply(entry), ignored -> new Sum()).add(entry.bytes());
            }
        }
        sums.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, Sum> entry) -> entry.getValue().bytes).reversed())
                .limit(limit)
                .forEach(entry -> line("%10.1f  %6d шт.  %s", entry.getValue().bytes / MIB, entry.getValue().count, entry.getKey()));
    }

    private void objects() {
        title("Самые большие объекты, первые " + TOP_OBJECTS + ", МиБ");
        entries.stream().limit(TOP_OBJECTS).forEach(entry -> line("%10.2f  %s #%d  %s  %s  [%s]", entry.bytes() / MIB,
                KINDS[entry.item().kind()], entry.item().name(), shape(entry.item()), entry.owner().name(), entry.owner().detail()));
    }

    private static String shape(Item item) {
        if (item.kind() == Creators.BUFFERS) {
            return String.format(Locale.ROOT, "буфер %.2f МиБ", item.bytes() / MIB);
        }
        String size = item.width() + "x" + item.height() + (item.depth() > 1 ? "x" + item.depth() : "");
        String target = item.kind() == Creators.TEXTURES ? Formats.target(item.target()) : "RB";
        return target + " " + size + " " + Formats.name(item.format()) + (item.levels() > 1 ? ", уровней " + item.levels() : "")
                + (item.samples() > 1 ? ", MSAA " + item.samples() : "") + (item.view() ? ", вид на другую текстуру" : "");
    }

    private void settings() {
        title("Настройки Viewpoint");
        Path file = Path.of(ZomboidFileSystem.instance.getCacheDir(), "viewpoint-live.properties");
        try {
            Files.readAllLines(file).stream().filter(row -> row.startsWith("graphics.") || row.startsWith("memory.") || row.startsWith("antialias")
                    || row.contains("upscal")).forEach(row -> line("%s", row));
        } catch (IOException missing) {
            line("нет файла %s", file);
        }
    }

    private String csv() {
        StringBuilder csv = new StringBuilder("kind;name;bytes;target;format;width;height;depth;levels;samples;compressed;client_side;view;group;owner;flags;detail\n");
        for (Entry entry : entries) {
            Item item = entry.item();
            Owner owner = entry.owner();
            csv.append(String.join(";", List.of("texture", "buffer", "renderbuffer").get(item.kind()), "" + item.name(), "" + entry.bytes(),
                    item.kind() == 0 ? Formats.target(item.target()) : "", item.kind() == 1 ? "" : Formats.name(item.format()), "" + item.width(),
                    "" + item.height(), "" + item.depth(), "" + item.levels(), "" + item.samples(), "" + item.compressed(), "" + item.clientSide(),
                    "" + item.view(), owner.group().name(), owner.name(), "" + owner.flags(), owner.detail())).append('\n');
        }
        return csv.toString();
    }
}
