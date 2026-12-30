package monikas.videomemory;

import java.util.HashMap;
import java.util.Map;

final class Formats {
    private static final Map<Integer, String> NAMES = new HashMap<>();
    private static final Map<Integer, String> TARGETS = Map.of(0x0DE0, "1D", 0x0DE1, "2D", 0x806F, "3D", 0x8C1A, "2D[]",
            0x8513, "куб", 0x8C2A, "буфер", 0x9100, "2D MS", 0x84F5, "прямоуг.", 0x8C18, "1D[]", 0x9009, "куб[]");

    static {
        Object[] names = {
                0x1908, "RGBA", 0x1907, "RGB", 0x1903, "RED", 0x8058, "RGBA8", 0x8051, "RGB8", 0x8C43, "SRGB8_A8", 0x8229, "R8", 0x822B, "RG8",
                0x881A, "RGBA16F", 0x881B, "RGB16F", 0x8814, "RGBA32F", 0x8815, "RGB32F", 0x8C3A, "R11G11B10F", 0x8C3D, "RGB9_E5",
                0x822D, "R16F", 0x822E, "R32F", 0x822F, "RG16F", 0x8230, "RG32F", 0x805B, "RGBA16", 0x8059, "RGB10_A2", 0x906F, "RGB10_A2UI",
                0x822A, "R16", 0x822C, "RG16", 0x8232, "R8UI", 0x8234, "R16UI", 0x8236, "R32UI", 0x8238, "RG8UI", 0x823A, "RG16UI",
                0x823C, "RG32UI", 0x8D70, "RGBA32UI", 0x8D76, "RGBA16UI", 0x8D7C, "RGBA8UI", 0x8D82, "RGBA32I", 0x8F97, "RGBA8_SNORM",
                0x8F94, "R8_SNORM", 0x8F95, "RG8_SNORM", 0x8231, "R8I", 0x8233, "R16I", 0x8235, "R32I",
                0x81A5, "DEPTH16", 0x81A6, "DEPTH24", 0x81A7, "DEPTH32", 0x88F0, "DEPTH24_STENCIL8", 0x8CAC, "DEPTH32F", 0x8CAD, "DEPTH32F_STENCIL8",
                0x1902, "DEPTH", 0x83F0, "DXT1 RGB", 0x83F1, "DXT1 RGBA", 0x83F2, "DXT3", 0x83F3, "DXT5",
                0x8DBB, "BC4", 0x8DBD, "BC5", 0x8E8C, "BC7", 0x8E8D, "BC7 sRGB", 0x8E8E, "BC6H", 0x8E8F, "BC6H U"};
        for (int i = 0; i < names.length; i += 2) {
            NAMES.put((Integer) names[i], (String) names[i + 1]);
        }
    }

    private Formats() {
    }

    static String name(int format) {
        return NAMES.getOrDefault(format, "0x" + Integer.toHexString(format));
    }

    static String target(int target) {
        return TARGETS.getOrDefault(target, "0x" + Integer.toHexString(target));
    }
}
