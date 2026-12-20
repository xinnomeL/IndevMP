package coop;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Finds an original game JAR for a dedicated server. */
public final class GameJarLocator {
    private GameJarLocator() {}

    public static Path find(Class<?> server, String configured, String downloadUrl, String... buildIds)
            throws IOException, URISyntaxException {
        String override = System.getProperty("indevmp.game", System.getProperty("indevcoop.game", configured));
        if (!override.isEmpty()) return Paths.get(override);

        Path workingDirectory = Paths.get("").toAbsolutePath();
        Path location = Paths.get(server.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path serverDirectory = Files.isDirectory(location) ? location : location.getParent();
        for (Path directory : new Path[] {workingDirectory, serverDirectory}) {
            for (String id : buildIds) {
                Path original = directory.resolve(id + ".jar");
                if (Files.isRegularFile(original)) return original;
                Path prism = directory.resolve(prismName(id));
                if (Files.isRegularFile(prism)) return prism;
            }
        }

        String appData = System.getenv("APPDATA");
        if (appData != null) {
            Path library = Paths.get(appData, "PrismLauncher", "libraries", "com", "mojang", "minecraft");
            for (String id : buildIds) {
                Path prism = library.resolve(id).resolve(prismName(id));
                if (Files.isRegularFile(prism)) return prism;
            }
        }

        throw new IOException("Missing original game JAR " + buildIds[0] + ".jar. Download it from "
            + downloadUrl + " and put it in " + serverDirectory + ", or set game-jar in server.properties.");
    }

    private static String prismName(String id) {
        return "minecraft-" + id + "-client.jar";
    }
}
