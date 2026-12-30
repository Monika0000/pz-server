package monikas.videomemory;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Видеопамять по данным Windows: своя через DXGI, всех программ через счётчики производительности. */
final class WindowsMemory {
    record Program(long pid, String name, long dedicated, long shared) {
    }

    record Usage(String adapter, long dedicatedTotal, long budget, long local, long nonLocal, long adapterDedicated,
                 long adapterShared, List<Program> programs) {
        Program self() {
            long pid = ProcessHandle.current().pid();
            return programs.stream().filter(program -> program.pid() == pid).findFirst().orElse(new Program(pid, "?", 0, 0));
        }
    }

    private static final int DESC_BYTES = 312;
    private static final int NOT_FOUND = 0x887A0002;
    private static final int MORE_DATA = 0x800007D2;
    private static final int FORMAT_LARGE = 0x400;
    private static final int COUNTER_ITEM_BYTES = 24;
    private static final int PROCESS_ENTRY_BYTES = 568;
    private static final byte[] FACTORY1 = guid(0x770aae78, 0xf26f, 0x4dba, 0xa829253c83d1b387L);
    private static final byte[] ADAPTER3 = guid(0x645967a4, 0x1392, 0x4310, 0xa7988053ce3e93fdL);
    private static final FunctionDescriptor POINTER_CALL = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS);

    private final Linker linker = Linker.nativeLinker();
    private final Arena arena;

    private WindowsMemory(Arena arena) {
        this.arena = arena;
    }

    static boolean supported() {
        return System.getProperty("os.name", "").startsWith("Windows");
    }

    static Usage read() throws Throwable {
        try (Arena arena = Arena.ofConfined()) {
            return new WindowsMemory(arena).usage();
        }
    }

    private Usage usage() throws Throwable {
        Map<String, Long> dedicated = new HashMap<>();
        Map<String, Long> shared = new HashMap<>();
        Map<String, Long> adapterDedicated = new HashMap<>();
        Map<String, Long> adapterShared = new HashMap<>();
        counters(List.of("\\GPU Process Memory(*)\\Dedicated Usage", "\\GPU Process Memory(*)\\Shared Usage",
                "\\GPU Adapter Memory(*)\\Dedicated Usage", "\\GPU Adapter Memory(*)\\Shared Usage"),
                List.of(dedicated, shared, adapterDedicated, adapterShared));
        List<Usage> adapters = adapters();
        String own = "pid_" + ProcessHandle.current().pid() + "_";
        Usage best = null;
        String bestLuid = null;
        long most = -1;
        for (Usage adapter : adapters) {
            String luid = adapter.adapter().substring(0, adapter.adapter().indexOf('|'));
            long used = sum(dedicated, own, luid);
            if (used > most) {
                most = used;
                best = adapter;
                bestLuid = luid;
            }
        }
        if (best == null) {
            throw new IllegalStateException("DXGI lists no adapters");
        }
        Map<Long, String> names = programNames();
        Map<Long, long[]> byPid = new HashMap<>();
        collect(dedicated, bestLuid, byPid, 0);
        collect(shared, bestLuid, byPid, 1);
        List<Program> programs = new ArrayList<>();
        byPid.forEach((pid, used) -> programs.add(new Program(pid, names.getOrDefault(pid, "?"), used[0], used[1])));
        programs.sort((left, right) -> Long.compare(right.dedicated(), left.dedicated()));
        String name = best.adapter().substring(best.adapter().indexOf('|') + 1);
        return new Usage(name, best.dedicatedTotal(), best.budget(), best.local(), best.nonLocal(),
                sum(adapterDedicated, "", bestLuid), sum(adapterShared, "", bestLuid), programs);
    }

    private static long sum(Map<String, Long> values, String prefix, String luid) {
        return values.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(prefix) && entry.getKey().contains(luid))
                .mapToLong(Map.Entry::getValue).sum();
    }

    private static void collect(Map<String, Long> values, String luid, Map<Long, long[]> byPid, int column) {
        values.forEach((instance, bytes) -> {
            if (instance.startsWith("pid_") && instance.contains(luid)) {
                long pid = Long.parseLong(instance.substring(4, instance.indexOf('_', 4)));
                byPid.computeIfAbsent(pid, ignored -> new long[2])[column] += bytes;
            }
        });
    }

    private List<Usage> adapters() throws Throwable {
        MethodHandle create = function("dxgi", "CreateDXGIFactory1", POINTER_CALL);
        MemorySegment out = arena.allocate(ADDRESS);
        check((int) create.invokeExact(bytes(FACTORY1), out), "CreateDXGIFactory1");
        MemorySegment factory = out.get(ADDRESS, 0);
        List<Usage> adapters = new ArrayList<>();
        try {
            MethodHandle enumerate = method(factory, 12, FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS));
            for (int i = 0; ; i++) {
                int result = (int) enumerate.invokeExact(factory, i, out);
                if (result == NOT_FOUND) {
                    return adapters;
                }
                check(result, "EnumAdapters1");
                MemorySegment adapter = out.get(ADDRESS, 0);
                try {
                    adapters.add(adapter(adapter));
                } finally {
                    release(adapter);
                }
            }
        } finally {
            release(factory);
        }
    }

    private Usage adapter(MemorySegment adapter) throws Throwable {
        MemorySegment description = arena.allocate(DESC_BYTES, 8);
        MethodHandle describe = method(adapter, 10, POINTER_CALL);
        check((int) describe.invokeExact(adapter, description), "GetDesc1");
        String name = description.getString(0, StandardCharsets.UTF_16LE);
        String luid = String.format(Locale.ROOT, "luid_0x%08X_0x%08X", description.get(JAVA_INT, 300), description.get(JAVA_INT, 296));
        long[] local = new long[2];
        long[] nonLocal = new long[2];
        MemorySegment out = arena.allocate(ADDRESS);
        MethodHandle query = method(adapter, 0, FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
        if ((int) query.invokeExact(adapter, bytes(ADAPTER3), out) == 0) {
            MemorySegment adapter3 = out.get(ADDRESS, 0);
            try {
                local = memory(adapter3, 0);
                nonLocal = memory(adapter3, 1);
            } finally {
                release(adapter3);
            }
        }
        return new Usage(luid + "|" + name, description.get(JAVA_LONG, 272), local[0], local[1], nonLocal[1], 0, 0, List.of());
    }

    private long[] memory(MemorySegment adapter3, int group) throws Throwable {
        MemorySegment info = arena.allocate(32, 8);
        MethodHandle query = method(adapter3, 14, FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS));
        check((int) query.invokeExact(adapter3, 0, group, info), "QueryVideoMemoryInfo");
        return new long[]{info.get(JAVA_LONG, 0), info.get(JAVA_LONG, 8)};
    }

    private void counters(List<String> paths, List<Map<String, Long>> results) throws Throwable {
        MethodHandle open = function("pdh", "PdhOpenQueryW", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS));
        MethodHandle add = function("pdh", "PdhAddEnglishCounterW",
                FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS));
        MethodHandle collect = function("pdh", "PdhCollectQueryData", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        MethodHandle close = function("pdh", "PdhCloseQuery", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        MemorySegment out = arena.allocate(ADDRESS);
        check((int) open.invokeExact(MemorySegment.NULL, 0L, out), "PdhOpenQueryW");
        MemorySegment query = out.get(ADDRESS, 0);
        try {
            List<MemorySegment> counters = new ArrayList<>();
            for (String path : paths) {
                MemorySegment text = arena.allocateFrom(path, StandardCharsets.UTF_16LE);
                check((int) add.invokeExact(query, text, 0L, out), "PdhAddEnglishCounterW " + path);
                counters.add(out.get(ADDRESS, 0));
            }
            check((int) collect.invokeExact(query), "PdhCollectQueryData");
            for (int i = 0; i < counters.size(); i++) {
                values(counters.get(i), results.get(i));
            }
        } finally {
            int ignored = (int) close.invokeExact(query);
        }
    }

    private void values(MemorySegment counter, Map<String, Long> result) throws Throwable {
        MethodHandle format = function("pdh", "PdhGetFormattedCounterArrayW",
                FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
        MemorySegment size = arena.allocate(JAVA_INT);
        MemorySegment count = arena.allocate(JAVA_INT);
        int status = (int) format.invokeExact(counter, FORMAT_LARGE, size, count, MemorySegment.NULL);
        if (status != MORE_DATA) {
            check(status, "PdhGetFormattedCounterArrayW");
            return;
        }
        MemorySegment items = arena.allocate(size.get(JAVA_INT, 0), 8);
        check((int) format.invokeExact(counter, FORMAT_LARGE, size, count, items), "PdhGetFormattedCounterArrayW");
        for (int i = 0; i < count.get(JAVA_INT, 0); i++) {
            long offset = (long) i * COUNTER_ITEM_BYTES;
            MemorySegment name = items.get(ADDRESS, offset).reinterpret(2048);
            result.merge(name.getString(0, StandardCharsets.UTF_16LE), items.get(JAVA_LONG, offset + 16), Long::sum);
        }
    }

    private Map<Long, String> programNames() throws Throwable {
        MethodHandle snapshot = function("kernel32", "CreateToolhelp32Snapshot", FunctionDescriptor.of(ADDRESS, JAVA_INT, JAVA_INT));
        MethodHandle first = function("kernel32", "Process32FirstW", POINTER_CALL);
        MethodHandle next = function("kernel32", "Process32NextW", POINTER_CALL);
        MethodHandle close = function("kernel32", "CloseHandle", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        Map<Long, String> names = new HashMap<>();
        MemorySegment handle = (MemorySegment) snapshot.invokeExact(2, 0);
        MemorySegment entry = arena.allocate(PROCESS_ENTRY_BYTES, 8);
        entry.set(JAVA_INT, 0, PROCESS_ENTRY_BYTES);
        int more = (int) first.invokeExact(handle, entry);
        while (more != 0) {
            names.put(Integer.toUnsignedLong(entry.get(JAVA_INT, 8)), entry.getString(44, StandardCharsets.UTF_16LE));
            more = (int) next.invokeExact(handle, entry);
        }
        int ignored = (int) close.invokeExact(handle);
        return names;
    }

    static void beep() throws Throwable {
        try (Arena arena = Arena.ofConfined()) {
            MethodHandle beep = new WindowsMemory(arena).function("user32", "MessageBeep", FunctionDescriptor.of(JAVA_INT, JAVA_INT));
            int ignored = (int) beep.invokeExact(0x40);
        }
    }

    private MethodHandle function(String library, String name, FunctionDescriptor descriptor) {
        MemorySegment address = SymbolLookup.libraryLookup(library, Arena.global()).find(name)
                .orElseThrow(() -> new IllegalStateException(library + " has no " + name));
        return linker.downcallHandle(address, descriptor);
    }

    private MethodHandle method(MemorySegment object, int index, FunctionDescriptor descriptor) {
        MemorySegment table = object.reinterpret(8).get(ADDRESS, 0).reinterpret((index + 1) * 8L);
        return linker.downcallHandle(table.get(ADDRESS, index * 8L), descriptor);
    }

    private void release(MemorySegment object) throws Throwable {
        int ignored = (int) method(object, 2, FunctionDescriptor.of(JAVA_INT, ADDRESS)).invokeExact(object);
    }

    private MemorySegment bytes(byte[] value) {
        MemorySegment segment = arena.allocate(value.length, 8);
        MemorySegment.copy(value, 0, segment, java.lang.foreign.ValueLayout.JAVA_BYTE, 0, value.length);
        return segment;
    }

    private static byte[] guid(int first, int second, int third, long rest) {
        byte[] guid = new byte[16];
        for (int i = 0; i < 4; i++) {
            guid[i] = (byte) (first >>> 8 * i);
        }
        guid[4] = (byte) second;
        guid[5] = (byte) (second >>> 8);
        guid[6] = (byte) third;
        guid[7] = (byte) (third >>> 8);
        for (int i = 0; i < 8; i++) {
            guid[8 + i] = (byte) (rest >>> 56 - 8 * i);
        }
        return guid;
    }

    private static void check(int result, String call) {
        if (result != 0) {
            throw new IllegalStateException(call + " failed: 0x" + Integer.toHexString(result));
        }
    }
}
