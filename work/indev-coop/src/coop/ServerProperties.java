package coop;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

final class ServerProperties {
    private static final String DEFAULT_FILE = String.join("\n",
        "# IndevMP server settings. Restart after editing.",
        "# Leave server-ip blank to listen on all available interfaces.",
        "server-ip=",
        "server-port=25565",
        "max-players=16",
        "pvp=true",
        "online-mode=false",
        "spawn-monsters=true",
        "# Difficulty: 0 (Peaceful), 1 (Easy), 2 (Normal), 3 (Hard).",
        "difficulty=2",
        "# Optional path to the original game JAR. Use forward slashes on Windows.",
        "game-jar=",
        "level-name=" + BuildProfile.CURRENT.defaultSave(),
        "# Optional .mclevel path for the initial import. Use forward slashes on Windows.",
        "level-import=",
        "") + (BuildProfile.CURRENT.survivalTest() ? "hardcore=false\n" : "");

    final String bind, levelName, levelImport, gameJar;
    final int port, maxPlayers, difficulty;
    final boolean pvp, spawnMonsters, onlineMode, growTrees, hardcore;

    static ServerProperties load(Path path, String[] args) throws IOException {
        try {
            Files.write(path, DEFAULT_FILE.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
        } catch (FileAlreadyExistsException ignored) {
            // Keep existing settings and comments intact.
        }
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            values.load(reader);
        }
        Wire.addOnlineModeDefault(path, values);
        if (BuildProfile.CURRENT.survivalTest() && !values.containsKey("hardcore")) {
            Files.write(path, "\nhardcore=false\n".getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        }
        return new ServerProperties(values, args);
    }

    static String gameJarForExport(Path path) throws IOException {
        Properties values = new Properties();
        if (Files.isRegularFile(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                values.load(reader);
            }
        }
        return values.getProperty("game-jar", "").trim();
    }

    private ServerProperties(Properties values, String[] args) throws IOException {
        bind = (args.length > 2 ? args[2] : values.getProperty("server-ip", "")).trim();
        String portText = args.length > 0 ? args[0] : values.getProperty("server-port", "25565");
        port = number("server-port", portText, 1, 65535);
        levelName = (args.length > 1 ? args[1] : values.getProperty("level-name", BuildProfile.CURRENT.defaultSave())).trim();
        if (levelName.isEmpty()) throw new IOException("level-name must specify a server save filename");
        levelImport = values.getProperty("level-import", "").trim();
        gameJar = values.getProperty("game-jar", "").trim();
        maxPlayers = number("max-players", Wire.setting("maxPlayers",
            values.getProperty("max-players", "16")), 1, Wire.MAX_PLAYERS);
        difficulty = number("difficulty", Wire.setting("difficulty",
            values.getProperty("difficulty", "2")), 0, 3);
        pvp = toggle(values, "pvp");
        onlineMode = toggle(values, "online-mode", "false");
        spawnMonsters = toggle(values, "spawn-monsters");
        hardcore = BuildProfile.CURRENT.survivalTest() && toggle(values, "hardcore", "false");
        growTrees = BuildProfile.CURRENT.classicMP()
            && toggle(values, "grow-trees", values.getProperty("grow-tree", "false"));
    }

    private static int number(String key, String text, int min, int max) throws IOException {
        try {
            int number = Integer.parseInt(text.trim());
            if (number >= min && number <= max) return number;
        } catch (NumberFormatException ignored) {
            // Present the same range error for malformed and out-of-range settings.
        }
        throw new IOException(key + " must be an integer from " + min + " to " + max);
    }

    private static boolean toggle(Properties values, String key) throws IOException {
        return toggle(values, key, "true");
    }

    private static boolean toggle(Properties values, String key, String fallback) throws IOException {
        String value = values.getProperty(key, fallback).trim();
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new IOException(key + " must be true or false");
    }
}
