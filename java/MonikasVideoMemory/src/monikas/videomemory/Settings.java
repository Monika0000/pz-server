package monikas.videomemory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import org.lwjglx.input.Keyboard;

record Settings(boolean enabled, String keyName, int key, boolean depthTiles) {
    private static final String DEFAULT_KEY = "PAUSE";
    private static final String DEFAULTS = """
            # false: the mod changes nothing and measures nothing
            enabled=true
            # the key of the census, a name from org.lwjglx.input.Keyboard without KEY_
            key=PAUSE
            # tile depth textures are created in their final format: about 750 MB less with an AMD driver
            depthTiles=true
            """;

    static Settings load(Path file) throws IOException {
        if (!Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, DEFAULTS);
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        String keyName = properties.getProperty("key", DEFAULT_KEY).strip().toUpperCase(Locale.ROOT);
        int key = Keyboard.getKeyIndex(keyName);
        if (key <= 0) {
            Main.log("unknown key " + keyName + ", using " + DEFAULT_KEY);
            keyName = DEFAULT_KEY;
            key = Keyboard.getKeyIndex(DEFAULT_KEY);
        }
        return new Settings(flag(properties, "enabled"), keyName, key, flag(properties, "depthTiles"));
    }

    private static boolean flag(Properties properties, String name) {
        return Boolean.parseBoolean(properties.getProperty(name, "true").strip());
    }
}
