package coop;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.file.Paths;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static coop.Wire.*;

public final class DedicatedServer {
    private final NativeIndev game;
    private final Path gameJar;
    private final Path save;
    private final ServerProperties settings;
    private volatile ServerWorld world;
    private ConnectedPlayer creator;
    private boolean stopping;
    private final java.util.concurrent.BlockingQueue<String> commands = new java.util.concurrent.ArrayBlockingQueue<>(64);
    private final ConnectedPlayer[] players;
    private int nextPlayerId = 1;
    private final java.util.Map<String, WorldSlot> worlds = new java.util.concurrent.ConcurrentHashMap<>();
    private WorldSlot primary;
    private WorldSlot active;
    private int lastWorldCount;

    private static final class WorldSlot {
        final String name;
        final ServerWorld world;
        final byte[] baseline, metadata;

        WorldSlot(String name, ServerWorld world) {
            this.name = name;
            this.world = world;
            baseline = world == null ? null : world.blocks().clone();
            metadata = world == null ? null : world.blockData().clone();
        }
    }

    private void select(WorldSlot slot) {
        active = slot;
        world = slot.world;
    }

    private DedicatedServer(NativeIndev game, Path gameJar, ServerProperties settings) {
        this.game = game;
        this.gameJar = gameJar;
        this.settings = settings;
        String filename = BuildProfile.CURRENT.infdev() || BuildProfile.CURRENT.usesIndexedInventory() ? settings.levelName
            : BuildProfile.mclevelName(settings.levelName);
        if (BuildProfile.CURRENT.infdevAlphaSave() && filename.endsWith(".infdev"))
            filename = filename.substring(0, filename.length() - ".infdev".length());
        Path existing = Paths.get(filename);
        save = existing.getParent() == null ? Paths.get("worlds").resolve(existing) : existing;
        players = new ConnectedPlayer[settings.maxPlayers];
        primary = new WorldSlot("world", null);
        select(primary);
    }

    private void initialize(ServerWorld world) throws IOException {
        world.save();
        primary = new WorldSlot("world", world);
        worlds.put(primary.name, primary);
        select(primary);
    }

    public static void main(String[] args) throws Exception {
        ServerLog.start(BuildProfile.CURRENT.multiplayerName(), BuildProfile.CURRENT.id);
        try {
            runServer(args);
        } catch (Exception | Error failure) {
            ServerLog.crash(Thread.currentThread(), failure);
            System.exit(1);
        }
    }

    private static void runServer(String[] args) throws Exception {
        if (BuildProfile.CURRENT.infdev() && args.length == 7 && args[0].equals("--export-mclevel-region")) {
            try {
                Class.forName("coop.InfdevWorld").getDeclaredMethod("exportRegion", Path.class, Path.class,
                    int.class, int.class, int.class, int.class).invoke(null, Paths.get(args[1]), Paths.get(args[2]),
                        Integer.parseInt(args[3]), Integer.parseInt(args[4]), Integer.parseInt(args[5]), Integer.parseInt(args[6]));
            } catch (java.lang.reflect.InvocationTargetException failure) {
                throw new IOException("Cannot export Infdev region", failure.getCause());
            }
            System.out.println("Exported " + args[2]);
            return;
        }
        if (args.length == 3 && args[0].equals("--export-mclevel")) {
            Path source = Paths.get(args[1]), output = Paths.get(args[2]);
            FiniteTerrain.exportMcLevel(source, output);
            System.out.println("Exported " + args[2]);
            return;
        }
        if (args.length > 3 || args.length > 0 && args[0].equals("--help")) {
            System.out.println("Usage: java -jar server.jar (settings in server.properties)");
            System.out.println("       java -jar server.jar --export-mclevel input output.mclevel");
            if (BuildProfile.CURRENT.infdev()) {
                System.out.println("       java -jar server.jar --export-mclevel-region world-directory output.mclevel x z width length");
            }
            return;
        }
        ServerProperties settings = ServerProperties.load(Paths.get("server.properties"), args);
        Path gameJar = originalGame(settings.gameJar);
        NativeIndev game = BuildProfile.CURRENT.earlyClassic() || BuildProfile.CURRENT.infdev() ? null : new NativeIndev(gameJar);
        DedicatedServer server = new DedicatedServer(game, gameJar, settings);
        if (BuildProfile.CURRENT.infdev()) {
            server.initialize(server.openWorld(null));
        } else {
            server.initializeFiniteWorld();
        }
        Files.createDirectories(Paths.get("worlds"));
        if (!BuildProfile.CURRENT.infdev()) server.worldFiles();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.saveAllWorlds();
            } catch (IOException exception) {
                System.err.println("Save failed: " + exception);
            }
        }, "save-world"));
        server.startConsole();
        server.run(settings.bind, settings.port);
    }

    private void initializeFiniteWorld() throws IOException {
        Path previous = Paths.get(settings.levelName);
        if (!BuildProfile.CURRENT.usesIndexedInventory() && previous.equals(save)) {
            previous = Paths.get(settings.levelName.substring(0, settings.levelName.length() - ".mclevel".length()) + ".dat");

        }
        if (!Files.isRegularFile(previous)) {
            Path previousNative = Paths.get(BuildProfile.mclevelName(settings.levelName));
            if (!BuildProfile.CURRENT.usesIndexedInventory() && Files.isRegularFile(previousNative)) {
                previous = previousNative;
            }
        }
        if (!Files.isRegularFile(previous) || previous.equals(save)) {
            if (save.getFileName().toString().equals(BuildProfile.CURRENT.defaultSave())) {
                Path legacy = Paths.get(BuildProfile.CURRENT.legacySave());
                Path nativeLegacy = Paths.get(BuildProfile.mclevelName(legacy.toString()));
                previous = !BuildProfile.CURRENT.usesIndexedInventory() && Files.isRegularFile(nativeLegacy)
                    ? nativeLegacy : legacy;
            }
        }
        if (Files.exists(save)) {
            initialize(openWorld(save, null));
        } else if (Files.isRegularFile(previous)) {
            initialize(openWorld(previous, null));
            System.out.println("Migrated " + previous + " to " + save);
        } else {
            Path level = findLevel(settings.levelImport);
            if (level == null) {
                Path defaultInWorlds = Paths.get("worlds", BuildProfile.CURRENT.defaultSave());
                String stem = save.getFileName().toString().replaceFirst("\\.(mclevel|dat)$", "");
                Path earlyDefault = Paths.get("worlds", stem + ".dat");
                Path exchange = Paths.get("worlds", stem + ".mclevel");
                if (isUsableImport(defaultInWorlds)) level = defaultInWorlds;
                else if (isUsableImport(earlyDefault)) level = earlyDefault;
                else if (isUsableImport(exchange)) level = exchange;
            }
            if (level != null) {
                initialize(openWorld(level, null));
                System.out.println("Imported " + level);
            } else if (BuildProfile.CURRENT.earlyClassic() || Wire.setting("terrain", null) != null) {
                initialize(openWorld(null));
            }
        }
    }

    private ServerWorld openWorld(Object initialWorld) throws IOException {
        return openWorld(null, initialWorld);
    }

    private ServerWorld openWorld(Path source, Object initialWorld) throws IOException {
        return openWorld(save, source, initialWorld);
    }

    private ServerWorld openWorld(Path destination, Path source, Object initialWorld) throws IOException {
        if (BuildProfile.CURRENT.infdev()) {
            try {
                return (ServerWorld) Class.forName("coop.InfdevWorld")
                    .getDeclaredConstructor(Path.class, Path.class, String.class, boolean.class, int.class, boolean.class)
                    .newInstance(gameJar, destination, settings.levelImport, settings.pvp,
                        settings.difficulty, settings.spawnMonsters);
            } catch (ReflectiveOperationException failure) {
                throw new IOException("Could not open Infdev world " + destination,
                    failure.getCause() == null ? failure : failure.getCause());
            }
        }
        if (BuildProfile.CURRENT.earlyClassic()) {
            try {
                if (BuildProfile.CURRENT.survivalTest()) {
                    return (ServerWorld) Class.forName("coop.SurvivalTestWorld")
                            .getDeclaredConstructor(Path.class, Path.class, Path.class, boolean.class, boolean.class, boolean.class)
                            .newInstance(gameJar, destination, source, settings.growTrees, settings.pvp, settings.spawnMonsters);
                }
                return (ServerWorld) Class.forName("coop.ClassicWorldAdapter")
                    .getDeclaredConstructor(Path.class, Path.class, Path.class, boolean.class)
                    .newInstance(gameJar, destination, source, settings.growTrees);
            } catch (ReflectiveOperationException failure) {
                throw new IOException("Could not open Classic world " + destination, failure.getCause() == null ? failure : failure.getCause());
            }
        }
        return new IndevWorld(game, destination, source, initialWorld, settings.difficulty, settings.pvp, settings.spawnMonsters);
    }

    private static Path findLevel(String property) throws IOException {
        String configured = Wire.setting("level", property);
        if (!configured.isEmpty()) return Paths.get(configured);
        try (Stream<Path> files = Files.list(Paths.get("."))) {
            List<Path> levels = files.filter(Files::isRegularFile)
                .filter(DedicatedServer::isWorldImport)
                .limit(2).collect(Collectors.toList());
            if (levels.size() > 1) throw new IOException("Multiple world files. Set level-import in server.properties to select one.");
            return levels.isEmpty() ? null : levels.get(0);
        }
    }

    private static boolean isUsableImport(Path path) {
        return Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
            && (isWorldImport(path) || BuildProfile.CURRENT.usesIndexedInventory()
                && path.getFileName().toString().equals("world.dat"));
    }

    private static boolean isWorldImport(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (BuildProfile.CURRENT.earlyClassic()) return name.endsWith(".dat") || name.endsWith(".mclevel");
        if (name.endsWith(".mclevel")) return true;
        if (!name.endsWith(".dat")) return false;
        try (DataInputStream input = new DataInputStream(Files.newInputStream(path))) {
            int header = input.readInt();
            return BuildProfile.earlySaveProfile(header) != null || BuildProfile.isWrappedIndevSave(header)
                || FiniteTerrain.isRubyDung(path) || FiniteTerrain.isClassicVersionOne(path)
                || FiniteTerrain.isClassicVersionTwo(path) || FiniteTerrain.isMcLevel(path);
        } catch (IOException unreadable) {
            return false;
        }
    }

    private void startConsole() {
        Thread console = new Thread(() -> {
            try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in))) {
                String line;
                while ((line = input.readLine()) != null) commands.put(line);
            } catch (IOException exception) {
                System.err.println("Console: " + exception.getMessage());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }, "indev-console");
        console.setDaemon(true);
        console.start();
    }

    private void command(String line) throws IOException {
        line = line.trim();
        if (line.startsWith("/")) line = line.substring(1);
        if (line.isEmpty()) return;
        String[] words = line.split("\\s+");
        try {
            switch (words[0].toLowerCase(Locale.ROOT)) {
                case "stop":
                    stopping = true;
                    break;
                case "help":
                    System.out.println("/give <player> <item-id> [count] [damage] | /list | /say <message> | /save-all | /stop");
                    break;
                case "list":
                    List<String> names = new ArrayList<>();
                    for (ConnectedPlayer player : players) {
                        if (player != null && player.handle != null) names.add(player.displayName);
                    }
                    System.out.println(names.size() + " online: " + String.join(", ", names));
                    break;
                case "save-all":
                    saveAllWorlds();
                    System.out.println("Worlds saved");
                    break;
                case "say":
                    String message = line.substring(3).trim();
                    if (message.isEmpty() || message.length() > MAX_CHAT_LENGTH) {
                        throw new IllegalArgumentException("/say <message> (up to " + MAX_CHAT_LENGTH + " characters)");
                    }
                    byte[] notice = frame(CHAT, out -> out.writeUTF("[Server] " + message));
                    sendGlobal(notice);
                    break;
                case "give":
                    give(words);
                    break;
                default:
                    System.out.println("Unknown command. Use /help.");
            }
        } catch (IllegalArgumentException exception) {
            System.out.println(exception.getMessage());
        }
    }

    private void give(String[] words) throws IOException {
        if (words.length < 3 || words.length > 5) throw new IllegalArgumentException("/give <player> <item-id> [count] [damage]");
        int id = Integer.parseInt(words[2]);
        int count = words.length > 3 ? Integer.parseInt(words[3]) : 1;
        int metadata = words.length > 4 ? Integer.parseInt(words[4]) : 0;
        if (count < 1 || count > 2304 || metadata < 0 || metadata > 32767) throw new IllegalArgumentException("Invalid count or damage");
        for (ConnectedPlayer player : players) {
            if (player == null || player.handle == null || !player.displayName.equalsIgnoreCase(words[1])) continue;
            if (player.dead) throw new IllegalArgumentException("Player must respawn first");
            select(player.room);
            int given = world.give(player.handle, id, count, metadata);
            sendInventory(player);
            System.out.println("Gave " + given + "/" + count + " of item " + id + " to " + player.displayName);
            return;
        }
        throw new IllegalArgumentException("Player is not online");
    }

    private static Path originalGame(String configuredJar) throws IOException, java.net.URISyntaxException {
        if (BuildProfile.CURRENT.infdev()) {
            String archive = BuildProfile.CURRENT.alpha() ? "https://files.betacraft.uk/launcher/assets/versions/"
                    : "https://vault.omniarchive.uk/archive/java/client-infdev/";
            return GameJarLocator.find(DedicatedServer.class, configuredJar, archive + BUILD + ".jar", BUILD);
        }
        if (BUILD.startsWith("rd-")) {
            return GameJarLocator.find(DedicatedServer.class, configuredJar,
                "https://launcher.mojang.com/v1/objects/" + BuildProfile.CURRENT.checksum + "/client.jar", BUILD);
        }
        if (BuildProfile.CURRENT.classicMP()) {
            java.util.Properties profile = new java.util.Properties();
            try (java.io.InputStream input = DedicatedServer.class.getResourceAsStream("/classicmp-build.properties")) {
                if (input == null) throw new IOException("Missing ClassicMP build profile");
                profile.load(input);
            }
            return GameJarLocator.find(DedicatedServer.class, configuredJar,
                profile.getProperty("download"), profile.getProperty("jar-ids").split(","));
        }
        if (BuildProfile.CURRENT == BuildProfile.CLASSIC_13_03) {
            return GameJarLocator.find(DedicatedServer.class, configuredJar,
                "https://vault.omniarchive.uk/archive/java/client-classic/c0.0.13a_03.jar", BUILD, BUILD + "-launcher");
        }
        if (BuildProfile.CURRENT.earlyClassic()) {
            return GameJarLocator.find(DedicatedServer.class, configuredJar,
                "https://vault.omniarchive.uk/archive/java/client-classic/"
                    + (BuildProfile.CURRENT == BuildProfile.CLASSIC_TEST_1 ? "c0.0.15a-05311904"
                        : BuildProfile.CURRENT == BuildProfile.CLASSIC_12_03 ? "c0.0.12a_03-200018"
                        : BuildProfile.CURRENT == BuildProfile.CLASSIC_13_DEV ? "c0.0.13a-launcher"
                        : BuildProfile.CURRENT == BuildProfile.CLASSIC_11_DEV ? "c0.0.11a-launcher" : BUILD) + ".jar",
                BUILD, BuildProfile.CURRENT == BuildProfile.CLASSIC_TEST_1 ? "c0.0.15a-05311904" : BUILD);
        }
        return GameJarLocator.find(DedicatedServer.class, configuredJar,
            "https://vault.omniarchive.uk/archive/java/client-indev/" + BUILD + ".jar", BUILD);
    }

    private void run(String bind, int port) throws IOException {
        try (ServerSocket server = new ServerSocket()) {
            server.bind(bind.isEmpty() || bind.equalsIgnoreCase("all") || bind.equals("*")
                ? new InetSocketAddress(port) : new InetSocketAddress(bind, port));
            server.setSoTimeout(BuildProfile.CURRENT.infdevAlphaSave() ? 1 : 5);
            System.out.println(BuildProfile.CURRENT.multiplayerName() + " " + BUILD + " listening on " + server.getLocalSocketAddress() + " (" + players.length + " slots)");
            long nextSave = System.nanoTime() + 5_000_000_000L;
            long nextTick = System.nanoTime();
            int ticks = 0;
            int terrainCursor = 0;
            boolean profileTicks = BuildProfile.CURRENT.infdevAlphaSave() && Boolean.getBoolean("alphamp.profileTicks");
            while (!stopping) {
                for (int i = 0; i < 16; i++) {
                    String command = commands.poll();
                    if (command == null) break;
                    command(command);
                    if (stopping) break;
                }
                if (stopping) break;
                acceptOne(server);
                for (int index = 0; index < players.length; index++) {
                    process(index);
                }
                long now = System.nanoTime();
                if (worlds.isEmpty()) continue;
                if (now >= nextTick) {
                    long catchup = Wire.TICK_NANOS * (BuildProfile.CURRENT.infdevAlphaSave() ? 4 : 1);
                    nextTick = Math.max(nextTick + Wire.TICK_NANOS, now - catchup);
                    ticks++;
                    for (WorldSlot slot : worlds.values()) {
                        select(slot);
                        if (slot != primary && !hasPlayers(slot)) continue;
                        long stage = System.nanoTime();
                        world.tick();
                        if (profileTicks) recordSlowStage("simulation", stage);
                        if (BuildProfile.CURRENT.infdevMinecartRiding()) {
                            for (ConnectedPlayer player : players) {
                                if (player != null && player.room == active && player.handle != null) {
                                    Pose mounted = world.mountedPose(player.handle);
                                    if (mounted != null) {
                                        player.pose = mounted;
                                        world.remember(player.name, mounted);
                                    }
                                }
                            }
                        }
                        if (world instanceof ChunkWorld) {
                            stage = System.nanoTime();
                            for (byte[] update : ((ChunkWorld) world).drainBlockChanges()) sendChunkUpdate(update);
                            if (profileTicks) recordSlowStage("block updates", stage);
                        }
                        if (ticks % 2 == 0 && anyPlayerReady()) trackChanges();
                        for (ConnectedPlayer player : players) {
                            if (player == null || player.room != active || player.peer.closed || player.dirtyBlocks == null) continue;
                            if (player.handle != null || player.snapshotReady) flushChanges(player);
                            if (BuildProfile.REWRITE && player.handle != null) flushChunkUpdates(player);
                            if (player.snapshotReady && player.handle == null && player.dirtyBlocks.isEmpty()) enter(player);
                            if (!BuildProfile.CURRENT.infdevAlphaSave() && world instanceof ChunkWorld && player.handle != null)
                                streamChunks(player, (ChunkWorld) world, Long.MAX_VALUE);
                        }
                        if (anyPlayerReady()) {
                            if (BuildProfile.CURRENT.hasDaylightCycle() && ticks % 5 == 0) sendAll(world.clock());
                            for (ConnectedPlayer player : players) {
                                if (player != null && player.room == active && player.handle != null) {
                                    sendVitals(player);
                                    if (!player.dead) {
                                        for (IndevWorld.Pickup pickup : world.collect(player.handle, player.bounds)) {
                                            sendPickup(player, pickup);
                                        }
                                    }
                                    sendInventory(player);
                                    sendMenu(player);
                                }
                            }
                            if (BuildProfile.REWRITE) publishTrackedEntities(world.trackedEntities());
                            else sendAll(world.entities());
                            byte[] steves = world.steves();
                            if (steves != null) sendAll(steves);
                            sendPoses();
                        }
                        for (byte[] sound : world.drainSounds()) sendTransient(sound);
                        byte[] explosion = world.drainExplosionParticles();
                        if (explosion != null) sendTransient(explosion);
                    }
                    if (BuildProfile.CURRENT.infdevAlphaSave()) {
                        long stage = System.nanoTime();
                        terrainCursor = streamPreviewTerrain(terrainCursor, nextTick - 8_000_000L);
                        if (profileTicks) recordSlowStage("terrain", stage);
                    }
                }
                if (BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether()) travelThroughPortals();
                if (now >= nextSave) {
                    long stage = System.nanoTime();
                    saveAllWorlds(true);
                    if (profileTicks) recordSlowStage("checkpoint", stage);
                    nextSave = now + 5_000_000_000L;
                }
            }
        } finally {
            for (ConnectedPlayer player : players) {
                if (player != null) {
                    player.peer.close();
                }
            }
        }
        saveAllWorlds();
    }

    private static void recordSlowStage(String stage, long start) {
        long milliseconds = (System.nanoTime() - start) / 1_000_000L;
        if (milliseconds >= 25) System.out.println("Slow " + stage + " (" + milliseconds + " ms)");
    }

    private void saveAllWorlds() throws IOException {
        saveAllWorlds(false);
    }

    private void saveAllWorlds(boolean checkpoint) throws IOException {
        for (ConnectedPlayer player : players) {
            if (player != null && player.handle != null && player.room != primary) {
                saveSharedItems(player);
            }
        }
        for (WorldSlot slot : worlds.values()) {
            if (checkpoint) slot.world.checkpoint();
            else slot.world.save();
        }
    }

    private void saveSharedItems(ConnectedPlayer player) {
        if (player.room != primary) {
            primary.world.storePlayerItems(player.name, player.room.world.playerItems(player.name));
        }
    }

    private boolean hasPlayers(WorldSlot slot) {
        for (ConnectedPlayer player : players) {
            if (player != null && player.room == slot) return true;
        }
        return false;
    }

    private boolean anyPlayerReady() {
        for (ConnectedPlayer player : players) {
            if (player != null && player.room == active && player.handle != null) {
                return true;
            }
        }
        return false;
    }

    private void acceptOne(ServerSocket server) throws IOException {
        Socket socket;
        try {
            socket = server.accept();
        } catch (SocketTimeoutException timeout) {
            return;
        }
        for (int index = 0; index < players.length; index++) {
            if (players[index] == null) {
                players[index] = new ConnectedPlayer(new Peer(socket, BuildProfile.CURRENT.infdev() ? 256 : 128,
                    BUILD, 64 + 4 * players.length), nextPlayerId++);
                return;
            }
        }
        socket.close();
    }

    private void process(int index) throws IOException {
        ConnectedPlayer player = players[index];
        if (player == null) {
            return;
        }
        select(player.room == null ? primary : player.room);
        try {
            for (int count = 0; count < 64 && !player.peer.closed; count++) {
                byte[] packet = player.peer.incoming.poll();
                if (packet == null) {
                    break;
                }
                receive(player, packet);
                select(player.room == null ? primary : player.room);
            }
            if (player.authResult != null && player.authResult.isDone()) {
                String verified = player.authResult.getNow(null);
                player.authResult = null;
                if (verified == null) {
                    System.out.println("Minecraft session service did not verify " + player.authName);
                    reject(player, "The server could not verify your Minecraft session. Check the server log.");
                }
                else login(player, verified);
            }
            if (player.name == null && System.nanoTime() > player.loginDeadline) {
                player.peer.close();
            }
            if (player.handle == null && player.dirtyBlocks != null && System.nanoTime() > player.snapshotDeadline) {
                System.err.println("World download timed out for " + player.displayName);
                player.peer.close();
            }
        } catch (IOException invalid) {
            System.err.println("Client disconnected: " + invalid.getMessage());
            player.peer.close();
        }
        if (player.peer.closed) {
            players[index] = null;
            if (player.handle != null) {
                rememberHardcoreDeath(player);
                world.leave(player.name);
                saveSharedItems(player);
                sendAll(frame(PLAYER_LEFT, out -> out.writeInt(player.id)));
                if (player.room != primary && !dimensionTravel())
                    sendAll(systemChat(player.displayName + " left " + player.room.name));
            }
            if (player.handle != null || player.switching) {
                String message = player.displayName + " left the game";
                sendGlobal(systemChat(message));
                System.out.println(message);
            }
            if (player == creator) {
                creator = null;
                for (ConnectedPlayer waiting : players) {
                    if (waiting != null && waiting.name != null) {
                        offerCreation(waiting);
                        break;
                    }
                }
            }
        }
    }

    private void receive(ConnectedPlayer player, byte[] packet) throws IOException {
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(packet));
        int id = input.readUnsignedByte();
        if (player.handle == null) {
            if (player.name == null && player.authChallenge == null && id == LOGIN && packet.length <= 21) {
                String requested = input.readUTF();
                player.breakProgress = input.available() > 0 && input.readUnsignedByte() == BREAK_PROGRESS;
                player.minecartRiding = BuildProfile.CURRENT.infdevMinecartRiding() && player.breakProgress
                        && input.available() == 1 && input.readUnsignedByte() == INTERACT_MINECART;
                if (settings.onlineMode && requested.matches("[A-Za-z0-9_]{1,16}")) {
                    player.authName = requested;
                    player.authChallenge = Wire.sessionChallenge();
                    player.peer.send(frame(AUTH_CHALLENGE, out -> out.writeUTF(player.authChallenge)));
                } else login(player, requested);
            } else if (player.name == null && settings.onlineMode && player.authChallenge != null
                    && player.authResult == null && id == AUTH_READY && packet.length == 2) {
                int proof = input.readUnsignedByte();
                if (proof != 1) {
                    String reason;
                    switch (proof) {
                        case 0: reason = "Prism did not pass a Minecraft login. Select your Microsoft account and relaunch."; break;
                        case 2: reason = "Minecraft rejected the login. Refresh your Microsoft account in Prism and relaunch."; break;
                        case 3: reason = "The client could not reach the Minecraft session service. Try again shortly."; break;
                        default: throw new IOException("Invalid account verification response");
                    }
                    System.out.println("Online login failed for " + player.authName + ". " + reason);
                    reject(player, reason);
                    return;
                }
                String ip = player.peer.remoteAddress();
                player.authResult = java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> Wire.verifySession(player.authName, player.authChallenge, ip));
            } else if (player == creator && id == CREATE_LEVEL && packet.length == 5) {
                int size = input.readUnsignedByte(), shape = input.readUnsignedByte();
                int type = input.readUnsignedByte(), theme = input.readUnsignedByte();
                if (size > 2 || shape > 2 || type > 3 || theme > BuildProfile.CURRENT.maxWorldTheme()) throw new IOException("Invalid level settings");
                initialize(openWorld(game.generate(player.displayName, size, shape, type, theme)));
                creator = null;
                for (ConnectedPlayer waiting : players) {
                    if (waiting != null && waiting.name != null && !waiting.peer.closed) {
                        waiting.room = primary;
                        sendSnapshot(waiting);
                    }
                }
            } else if (id == JOIN_READY && (packet.length == 1 || packet.length == 2 && world instanceof ChunkWorld
                    && input.readUnsignedByte() == CHUNK_APPLIED) && player.dirtyBlocks != null && !player.snapshotReady) {
                player.acknowledgeChunks = packet.length == 2;
                trackChanges();
                player.snapshotReady = true;
            } else if (!player.switching) {
                throw new IOException("Unexpected packet before world join");
            }
        } else if (id == CHUNK_APPLIED && packet.length == 9 && player.acknowledgeChunks) {
            player.pendingChunks.remove((long) input.readInt() << 32 | (input.readInt() & 0xffffffffL));
        } else if (id == POSITION && packet.length == PLAYER_POSITION_SIZE + (BuildProfile.REWRITE_FISHING ? 1 : 0)) {
            if (player.dead) return;
            Pose pose = Pose.readUnchecked(input);
            if (!pose.isFinite()) {
                if (player.awaitingRespawnPose) return;
                throw new IOException("Invalid player position");
            }
            if (world instanceof ChunkWorld && player.awaitingRespawnPose
                    && player.pose.distanceSquared(pose.x, pose.y, pose.z) > 16) return;
            float[] bounds = readBounds(input, pose, player.awaitingRespawnPose);
            if (bounds == null) return;
            player.awaitingRespawnPose = false;
            player.pose = pose;
            player.bounds = bounds;
            world.position(player.handle, player.pose, player.bounds);
            world.playerVelocity(player.handle, velocity(input), velocity(input), velocity(input));
            if (BuildProfile.REWRITE_FISHING) {
                int slot = input.readUnsignedByte();
                if (slot >= 9) throw new IOException("Invalid selected hotbar slot");
                world.selectedSlot(player.handle, slot);
            }
            Pose mounted = world.mountedPose(player.handle);
            if (mounted != null) player.pose = mounted;
            world.remember(player.name, player.pose);
        } else if (id == BREAK_PROGRESS && packet.length == 14) {
            int x = input.readInt(), y = input.readInt(), z = input.readInt();
            int stage = input.readUnsignedByte();
            long now = System.nanoTime();
            if (!player.dead && stage >= 1 && stage <= 10 && now >= player.nextBreakUpdate
                    && player.pose != null && world.editableIndex(x, y, z) >= 0
                    && player.pose.distanceSquared(x + .5f, y + .5f, z + .5f) <= 64) {
                player.nextBreakUpdate = now + 40_000_000L;
                byte[] progress = frame(BREAK_PROGRESS, out -> {
                    out.writeInt(x);
                    out.writeInt(y);
                    out.writeInt(z);
                    out.writeByte(stage);
                });
                for (ConnectedPlayer other : players) {
                    if (other != null && other != player && other.room == player.room
                            && other.handle != null && other.pose != null && other.breakProgress
                            && other.pose.distanceSquared(x + .5f, y + .5f, z + .5f) <= 1024
                            && other.peer.canQueueBulk()) other.peer.send(progress);
                }
            }
        } else if (id == EDIT && packet.length == 17) {
            int x = input.readInt(), y = input.readInt(), z = input.readInt();
            int cell = world.editableIndex(x, y, z);
            if (!player.dead && cell >= 0 && player.pose != null
                    && player.pose.distanceSquared(x + 0.5f, y + 0.5f, z + 0.5f) <= 64) {
                int expected = input.readUnsignedByte(), block = input.readUnsignedByte();
                int slot = input.readUnsignedByte(), face = input.readByte();
                if (block != 0 || !world.aimedAtEntity(player.handle, player.pose, x, y, z)) {
                    world.edit(player.handle, x, y, z, cell, expected, block, slot, face);
                }
                // Return the canonical cell even if this edit was rejected.
                if (world instanceof ChunkWorld) {
                    ChunkWorld terrain = (ChunkWorld) world;
                    int canonical = terrain.blockAt(x, y, z);
                    sendChunkUpdate(frame(CHUNK_BLOCK, out -> {
                        out.writeInt(x);
                        out.writeInt(y);
                        out.writeInt(z);
                        out.writeByte(canonical);
                        if (BuildProfile.CURRENT.infdevAlphaSave()) out.writeByte(terrain.blockMetadata(x, y, z));
                    }));
                    if (BuildProfile.CURRENT.infdevAlphaSave() && block != 0 && canonical != block)
                        player.inventoryFrame = null;
                } else sendPatchTo(player, cell);
                sendInventory(player);
            }
        } else if (id == DROP && packet.length == 2 && player.pose != null && !player.dead) {
            world.drop(player.handle, input.readUnsignedByte());
            sendInventory(player);
        } else if (id == SWAP && packet.length == 3) {
            world.swap(player.handle, input.readUnsignedByte(), input.readUnsignedByte());
            sendInventory(player);
        } else if (id == MENU_OPEN && packet.length == 18) {
            int token = input.readInt();
            boolean personal = input.readBoolean();
            player.menuToken = token;
            player.menuFrame = null;
            world.openMenu(player.name, token, personal, input.readInt(), input.readInt(), input.readInt(), player.pose);
            sendInventory(player);
            sendMenu(player);
        } else if (id == MENU_CLICK && packet.length == 7) {
            int token = input.readInt();
            int slot = input.readUnsignedByte();
            boolean right = input.readBoolean();
            synchronized (world) {
                WorldMenu menu = world.menu(player.name, player.pose);
                if (menu != null && menu.token() == token) {
                    menu.click(slot, right);
                }
            }
            sendInventory(player);
            sendMenu(player);
        } else if (id == MENU_CLOSE && packet.length == 5) {
            if (player.menuToken == input.readInt()) {
                world.closeMenu(player.name);
                player.menuToken = 0;
                player.menuFrame = null;
                sendInventory(player);
            }
        } else if (id == WORLD_REQUEST && packet.length <= MAX_CHAT_LENGTH + 3) {
            if (world instanceof ChunkWorld && !(BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether())) {
                player.peer.send(systemChat("Imported worlds are part of this Infdev map."));
                return;
            }
            changeWorld(player, input.readUTF());
        } else if (id == CHAT && packet.length <= MAX_CHAT_LENGTH + 3) {
            String message = input.readUTF().trim();
            if (!message.isEmpty() && message.length() <= MAX_CHAT_LENGTH && message.matches("[ -~]+")) {
                if (message.startsWith("/")) playerCommand(player, message);
                else sendGlobal(frame(CHAT, out -> out.writeUTF("<" + player.displayName + "> " + message)));
            }
        } else if (id == CHUNK_INVENTORY && world instanceof ChunkWorld) {
            if (!player.dead) {
                ((ChunkWorld) world).acceptInventory(player.handle, input);
                player.inventoryFrame = ((ChunkWorld) world).inventoryPacket(player.handle);
            }
        } else if (id == CHUNK_HEALTH && packet.length == 2
                && (world instanceof ChunkWorld || BuildProfile.CURRENT.survivalTest())) {
            int health = input.readUnsignedByte();
            if (world instanceof ChunkWorld) ((ChunkWorld) world).reportDamage(player.handle, health);
            else world.reportSurvivalDamage(player.handle, health);
            // The client already played the original environmental damage effect.
            player.hitPoints = world.hitPoints(player.handle);
            sendVitals(player);
        } else if (id == STEVE_SPAWN && packet.length == 1 && !player.dead) {
            long now = System.nanoTime();
            if (player.pose != null && now >= player.nextSteve) {
                player.nextSteve = now + 200_000_000L;
                world.spawnSteve(player.pose);
            }
        } else if (id == ATTACK && packet.length == 2) {
            long now = System.nanoTime();
            if (!player.dead && now >= player.nextAttack && player.pose != null) {
                player.nextAttack = now + 200_000_000L;
                world.attack(player.handle, player.pose, input.readUnsignedByte());
                for (ConnectedPlayer connected : players) {
                    if (connected != null && connected.room == active && connected.handle != null) sendVitals(connected);
                }
            }
        } else if (id == INTERACT_MINECART && packet.length == 1 && player.minecartRiding) {
            if (!player.dead && player.pose != null) world.interactMinecart(player.handle, player.pose);
        } else if (id == USE_ITEM && packet.length == 2) {
            long now = System.nanoTime();
            if (!player.dead && player.pose != null
                    && (!BuildProfile.CURRENT.survivalTest() || now >= player.nextItemUse)) {
                player.nextItemUse = now + Wire.TICK_NANOS;
                world.useHeldItem(player.handle, input.readUnsignedByte());
                if (BuildProfile.CURRENT.survivalTest()) sendTransient(world.entities());
                sendInventory(player);
            }
        } else if (id == USE_ITEM_ON_BLOCK && packet.length == 15) {
            int x = input.readInt(), y = input.readInt(), z = input.readInt();
            int face = input.readUnsignedByte(), slot = input.readUnsignedByte();
            long now = System.nanoTime();
            if (!player.dead && player.pose != null && (!(world instanceof ChunkWorld) || now >= player.nextBlockUse)
                    && player.pose.distanceSquared(x + .5f, y + .5f, z + .5f) <= 64) {
                player.nextBlockUse = now + Wire.TICK_NANOS;
                world.useItemOnBlock(player.handle, slot, x, y, z, face);
                sendInventory(player);
            }
        } else if (id == RESPAWN && packet.length == 1) {
            if (settings.hardcore && world.hitPoints(player.handle) == 0) {
                rememberHardcoreDeath(player);
                reject(player, "You died in hardcore mode.");
                return;
            }
            if (world.hitPoints(player.handle) <= 0) {
                if (BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether() && player.room != primary) {
                    ((ChunkWorld) primary.world).prepareOverworldRespawn(player.name);
                    switchPlayerWorld(player, primary, false);
                    return;
                }
                player.pose = world.respawn(player.name, player.handle);
                player.bounds = null;
                player.awaitingRespawnPose = true;
                if (world instanceof ChunkWorld) {
                    player.sentChunks.clear();
                    player.pendingChunks.clear();
                }
                sendVitals(player);
            }
            if (player.pose != null) {
                player.peer.send(frame(PLAYER_HEALTH, out -> out.writeByte(world.hitPoints(player.handle))));
                player.peer.send(frame(RESTORE_POSITION, player.pose::write));
            }
        } else {
            throw new IOException("Unexpected client packet " + id);
        }
    }

    private float velocity(DataInputStream input) throws IOException {
        float value = input.readFloat();
        if (!Float.isFinite(value)) throw new IOException("Invalid player velocity");
        return Math.max(-4, Math.min(4, value));
    }

    private float[] readBounds(DataInputStream input, Pose pose, boolean awaitingRespawnPose) throws IOException {
        float[] box = new float[6];
        float[] center = {pose.x, pose.y, pose.z};
        for (int i = 0; i < box.length; i++) {
            box[i] = input.readFloat();
            if (!Float.isFinite(box[i]) || Math.abs(box[i] - center[i % 3]) > 3) {
                throw new IOException("Invalid player collision box");
            }
        }
        for (int i = 0; i < 3; i++) if (box[i + 3] < box[i]) throw new IOException("Inverted collision box");
        if (awaitingRespawnPose && Math.abs(box[3] - box[0] - .2f) <= .05f
                && Math.abs(box[4] - box[1] - .2f) <= .05f && Math.abs(box[5] - box[2] - .2f) <= .05f) {
            // An older client may have queued its death pose behind the respawn request.
            return null;
        }
        float feet = box[1];
        if (Math.abs((box[0] + box[3]) / 2 - pose.x) > .05f
                || Math.abs((box[2] + box[5]) / 2 - pose.z) > .05f
                || Math.abs(box[3] - box[0] - .6f) > .05f || Math.abs(box[5] - box[2] - .6f) > .05f
                || Math.abs(box[4] - feet - 1.8f) > .05f || feet < pose.y - 1.67f || feet > pose.y - .65f) {
            throw new IOException("Invalid player collision box dimensions");
        }
        return box;
    }

    private void sendPickup(ConnectedPlayer collector, IndevWorld.Pickup pickup) throws IOException {
        sendPlayerEvent(collector, PICKUP, out -> {
            out.writeBoolean(pickup.arrow);
            out.writeInt(pickup.id);
            out.writeFloat(pickup.x);
            out.writeFloat(pickup.y);
            out.writeFloat(pickup.z);
            StackData.write(out, pickup.item);
            collector.pose.write(out);
        });
    }

    private void sendVitals(ConnectedPlayer player) throws IOException {
        int air = world.air(player.handle), fire = world.fire(player.handle);
        if (air != player.air || fire != player.fire) {
            player.air = air;
            player.fire = fire;
            player.peer.send(frame(PLAYER_EXPOSURE, out -> {
                out.writeShort(air);
                out.writeShort(fire);
            }));
        }
        int hitPoints = world.hitPoints(player.handle);
        if (player.hitPoints != hitPoints) {
            player.peer.send(frame(PLAYER_HEALTH, out -> out.writeByte(hitPoints)));
            if (player.hitPoints >= 0 && hitPoints < player.hitPoints) {
                sendPlayerEvent(player, HURT, out -> world.writeHurt(player.handle, out));
            }
            player.hitPoints = hitPoints;
        }
        if (hitPoints == 0 && !player.dead) {
            rememberHardcoreDeath(player);
            world.died(player.name, player.handle);
        }
        if ((hitPoints == 0) != player.dead) {
            sendOthers(player, frame(REMOTE_DEATH, out -> {
                out.writeInt(player.id);
                out.writeBoolean(hitPoints == 0);
            }));
        }
        player.dead = hitPoints == 0;
        byte[] armor = frame(ARMOR, out -> {
            out.writeInt(0);
            writeArmor(player, out);
        });
        if (!java.util.Arrays.equals(player.armorFrame, armor)) {
            player.armorFrame = armor;
            player.peer.send(armor);
            sendOthers(player, identify(armor, player.id));
        }
    }

    private void writeArmor(ConnectedPlayer player, DataOutputStream out) throws IOException {
        for (StackData stack : world.armor(player.handle)) StackData.write(out, stack);
    }

    private void sendPlayerEvent(ConnectedPlayer player, int type, Encode payload) throws IOException {
        byte[] local = frame(type, out -> {
            out.writeInt(0);
            payload.write(out);
        });
        player.peer.send(local);
        sendOthers(player, identify(local, player.id));
    }

    private byte[] identify(byte[] local, int id) {
        byte[] remote = local.clone();
        java.nio.ByteBuffer.wrap(remote).putInt(1, id);
        return remote;
    }

    private void sendPatchTo(ConnectedPlayer player, int index) throws IOException {
        player.peer.send(frame(PATCH, out -> {
            out.writeShort(1);
            out.writeInt(index);
            out.writeByte(world.blocks()[index]);
            out.writeByte((world.blockData()[index] & 240) >>> 4);
        }));
    }

    private void sendMenu(ConnectedPlayer player) throws IOException {
        if (player.menuToken == 0) return;
        WorldMenu menu = world.menu(player.name, player.pose);
        byte[] packet = menu == null ? frame(MENU_STATE, out -> {
            out.writeInt(player.menuToken);
            out.writeByte(MenuKind.NONE.ordinal());
        }) : menu.snapshot();
        if (!java.util.Arrays.equals(player.menuFrame, packet)) {
            player.menuFrame = packet;
            player.peer.send(packet);
        }
        if (menu == null) player.menuToken = 0;
    }

    private void playerCommand(ConnectedPlayer player, String message) throws IOException {
        String[] parts = message.substring(1).trim().split("\\s+", 2);
        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "help":
                tell(player, "Commands: /world [name], /help");
                break;
            case "world":
                if (parts.length == 1) changeWorld(player, "");
                else if (world instanceof ChunkWorld && BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether())
                    changeWorld(player, parts[1]);
                else tell(player, "Usage: /world <name>. Install IndevMP client 0.31.0 or newer to switch worlds.");
                break;
            default:
                tell(player, "Command not found. Type /help for available commands.");
        }
    }

    private java.util.Map<String, Path> worldFiles() throws IOException {
        java.util.Map<String, Path> files = new java.util.TreeMap<>();
        try (Stream<Path> listing = Files.list(Paths.get("worlds"))) {
            for (Path path : listing.filter(path -> Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    .collect(Collectors.toList())) {
                String file = path.getFileName().toString().toLowerCase(Locale.ROOT);
                int dot = file.lastIndexOf('.');
                if (dot <= 0 || !(file.endsWith(".dat") || file.endsWith(".mclevel"))) continue;
                String base = file.substring(0, dot);
                String primaryFile = save.getFileName().toString().toLowerCase(Locale.ROOT);
                String primaryStem = primaryFile.replaceFirst("\\.(mclevel|dat)$", "");
                if (!base.matches("[a-z0-9_-]{1,64}") || base.equals("world") || base.equals(primaryStem)) continue;
                String nativeExtension = BuildProfile.CURRENT.usesIndexedInventory() ? ".dat" : ".mclevel";
                if (!files.containsKey(base) || file.endsWith(nativeExtension)) files.put(base, path);
            }
        }
        int count = files.size() + 1;
        if (count > 4 && count != lastWorldCount) {
            System.err.println("Warning: " + count + " worlds detected, including the default world. Extra worlds load on demand.");
        }
        lastWorldCount = count;
        return files;
    }

    private void changeWorld(ConnectedPlayer player, String requested) throws IOException {
        changeWorld(player, requested, false);
    }

    private void travelThroughPortals() throws IOException {
        for (ConnectedPlayer player : players) {
            if (player == null || player.handle == null || player.dead || player.pose == null
                    || !(player.room.world instanceof ChunkWorld)) continue;
            ChunkWorld terrain = (ChunkWorld) player.room.world;
            if (!terrain.portalReady(player.handle)) continue;
            select(player.room);
            try {
                changeWorld(player, player.room == primary ? "nether" : "world", true);
            } catch (IOException failure) {
                if (player.handle == null) throw failure;
                terrain.portalEntered(player.handle);
                System.err.println("Nether travel failed: " + failure);
                tell(player, "Could not open the destination portal. Check the server log.");
            }
            break;
        }
    }

    private void changeWorld(ConnectedPlayer player, String requested, boolean portal) throws IOException {
        if (settings.hardcore && world.hitPoints(player.handle) == 0) {
            rememberHardcoreDeath(player);
            tell(player, "You cannot switch worlds after dying in hardcore mode.");
            return;
        }
        String name = requested.trim().toLowerCase(Locale.ROOT).replaceFirst("\\.(mclevel|dat)$", "");
        boolean dimensions = world instanceof ChunkWorld && BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether();
        if (dimensions && !name.equals("world") && !name.equals("nether")) {
            tell(player, "Usage: /world <world|nether>");
            return;
        }
        java.util.Map<String, Path> files = worldFiles();
        if (name.isEmpty()) {
            tell(player, "Usage: /world <name>. Worlds: world" + (files.isEmpty() ? "" : ", " + String.join(", ", files.keySet())));
            return;
        }
        if (!name.matches("[a-z0-9_-]{1,64}")) {
            tell(player, "Usage: /world <name>. Type /world to list worlds.");
            return;
        }
        WorldSlot target = worlds.get(name);
        if (target == null && dimensions && name.equals("nether")) {
            target = loadNether();
        } else if (target == null && files.containsKey(name)) {
            Path source = files.get(name);
            Path destination = BuildProfile.CURRENT.usesIndexedInventory()
                ? source.resolveSibling(name + ".dat")
                : source.resolveSibling(BuildProfile.mclevelName(source.getFileName().toString()));
            try {
                ServerWorld loaded = openWorld(destination, source, null);
                loaded.save();
                target = new WorldSlot(name, loaded);
                worlds.put(name, target);
            } catch (IOException failure) {
                System.err.println("Could not load world " + name + ": " + failure);
                tell(player, "Could not load world " + name + ". Check the server log.");
                return;
            }
        }
        if (target == null || target == player.room) {
            tell(player, target == null ? "Unknown world. Use /world to list worlds." : "Already in world " + name);
            return;
        }
        if (dimensions) {
            ChunkWorld destination = (ChunkWorld) target.world;
            if (portal) {
                double scale = target == primary ? 8.0 : 0.125;
                target.world.remember(player.name, destination.portalArrival(player.pose, scale));
            }
            destination.rememberTravelHealth(player.name, world.hitPoints(player.handle));
        }
        switchPlayerWorld(player, target, portal);
    }

    private void switchPlayerWorld(ConnectedPlayer player, WorldSlot target, boolean portal) throws IOException {
        byte[] snapshot = target.world.snapshot();
        world.checkpoint();
        world.leave(player.name);
        saveSharedItems(player);
        sendOthers(player, frame(PLAYER_LEFT, out -> out.writeInt(player.id)));
        if (player.room != primary) {
            String message = player.displayName + " left " + player.room.name;
            if (!dimensionTravel()) sendAll(systemChat(message));
            System.out.println(message);
        }
        player.resetForWorld(target);
        player.arrivingByPortal = portal;
        select(target);
        player.peer.clearLatest();
        player.peer.send(frame(WORLD_SWITCH, out -> out.writeUTF(target.name)));
        sendSnapshot(player, snapshot);
    }

    private boolean dimensionTravel() {
        return BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether();
    }

    private WorldSlot loadNether() throws IOException {
        WorldSlot target = worlds.get("nether");
        if (target != null) return target;
        try {
            long seed = ((ChunkWorld) primary.world).terrainSeed();
            ServerWorld dimension = (ServerWorld) Class.forName("coop.InfdevWorld")
                    .getDeclaredConstructor(Path.class, Path.class, String.class, boolean.class,
                            int.class, boolean.class, Long.class)
                    .newInstance(gameJar, save.resolve("DIM-1"), "", settings.pvp,
                            settings.difficulty, settings.spawnMonsters, seed);
            target = new WorldSlot("nether", dimension);
            worlds.put("nether", target);
            return target;
        } catch (ReflectiveOperationException failure) {
            throw new IOException("Could not open the Nether", failure.getCause() == null ? failure : failure.getCause());
        }
    }

    private Path netherPlayerMarker(String name) {
        return save.resolve(".infdevmp").resolve("nether-players").resolve(name);
    }

    private static void tell(ConnectedPlayer player, String message) throws IOException {
        player.peer.send(frame(SYSTEM_CHAT, out -> {
            out.writeUTF(message);
            out.writeInt(0xff5555);
        }));
    }

    private void login(ConnectedPlayer player, String name) throws IOException {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            reject(player, "Invalid player name.");
            return;
        }
        String display = name;
        name = name.toLowerCase(java.util.Locale.ROOT);
        if (settings.hardcore && Files.exists(hardcoreDeathFile(name))) {
            reject(player, "You died in hardcore mode on this server.");
            return;
        }
        for (ConnectedPlayer other : players) {
            if (other != null && other != player && name.equals(other.name)) {
                reject(player, "Player name already connected.");
                return;
            }
        }
        player.name = name;
        player.displayName = display;
        player.room = primary;
        if (BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether() && Files.isRegularFile(netherPlayerMarker(name))) {
            player.room = loadNether();
            player.arrivingByPortal = true;
            select(player.room);
        }
        if (world == null) {
            offerCreation(player);
        } else {
            sendSnapshot(player);
        }
    }

    private Path hardcoreDeathFile(String name) {
        return Paths.get("hardcore-deaths", name);
    }

    private void rememberHardcoreDeath(ConnectedPlayer player) throws IOException {
        if (!settings.hardcore || world.hitPoints(player.handle) > 0) return;
        Path marker = hardcoreDeathFile(player.name);
        if (Files.exists(marker)) return;
        Files.createDirectories(marker.getParent());
        Files.createFile(marker);
    }

    private void offerCreation(ConnectedPlayer player) {
        if (creator == null) creator = player;
        player.peer.send(new byte[] {CREATE_LEVEL, (byte) (player == creator ? 1 : 0)});
    }

    private void sendSnapshot(ConnectedPlayer player) throws IOException {
        sendSnapshot(player, world.snapshot());
    }

    private void sendSnapshot(ConnectedPlayer player, byte[] snapshot) {
        player.dirtyBlocks = new java.util.BitSet(world.blocks().length);
        player.snapshotDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(10);
        player.peer.send(snapshot);
    }

    private void enter(ConnectedPlayer player) throws IOException {
        if (player.room != primary) {
            world.storePlayerItems(player.name, primary.world.playerItems(player.name));
        }
        boolean switchedWorld = player.switching;
        player.handle = world.join(player.name);
        if (BuildProfile.REWRITE && BuildProfile.CURRENT.alphaNether()) {
            Path marker = netherPlayerMarker(player.name);
            if (player.room == primary) Files.deleteIfExists(marker);
            else {
                Files.createDirectories(marker.getParent());
                Files.write(marker, new byte[0]);
            }
        }
        if (player.arrivingByPortal && world instanceof ChunkWorld) {
            ((ChunkWorld) world).portalEntered(player.handle);
            player.arrivingByPortal = false;
        }
        world.setNetworkId(player.handle, player.id);
        player.switching = false;
        if (BuildProfile.CURRENT.hasDaylightCycle()) player.peer.send(world.clock());
        Pose restored = world.location(player.name);
        if (restored != null) {
            world.position(player.handle, restored);
            player.pose = restored;
            player.peer.send(frame(RESTORE_POSITION, restored::write));
        }
        player.dead = world.hitPoints(player.handle) == 0;
        List<ConnectedPlayer> others = new ArrayList<>();
        for (ConnectedPlayer other : players) {
            if (other != null && other.room == active && other != player && other.handle != null) others.add(other);
        }
        player.peer.send(roster(others));
        sendOthers(player, roster(java.util.Collections.singletonList(player)));
        sendVitals(player);
        sendInventory(player);
        if (player.minecartRiding) player.peer.send(frame(JOIN_COMPLETE, out -> {
            out.writeByte(BREAK_PROGRESS);
            out.writeInt(player.id);
        }));
        else player.peer.send(player.breakProgress ? new byte[] {JOIN_COMPLETE, BREAK_PROGRESS} : new byte[] {JOIN_COMPLETE});
        if (switchedWorld) {
            if (!dimensionTravel()) sendAll(systemChat(player.displayName + " joined " + player.room.name));
            System.out.println(player.displayName + " joined " + player.room.name);
        } else {
            sendGlobal(systemChat(player.displayName + " joined the game"));
            System.out.println(player.displayName + " joined the game");
        }
    }

    private static byte[] systemChat(String message) throws IOException {
        return frame(SYSTEM_CHAT, out -> out.writeUTF(message));
    }

    private byte[] roster(List<ConnectedPlayer> members) throws IOException {
        return frame(ROSTER, out -> {
            out.writeShort(members.size());
            for (ConnectedPlayer member : members) {
                out.writeInt(member.id);
                out.writeUTF(member.displayName);
                out.writeBoolean(member.dead);
                writeArmor(member, out);
            }
        });
    }

    private void sendPoses() throws IOException {
        List<ConnectedPlayer> moving = new ArrayList<>();
        for (ConnectedPlayer player : players) {
            if (player != null && player.room == active && player.handle != null && player.pose != null) moving.add(player);
        }
        if (moving.isEmpty()) return;
        sendAll(frame(PLAYER_POSES, out -> {
            out.writeShort(moving.size());
            for (ConnectedPlayer player : moving) {
                out.writeInt(player.id);
                player.pose.write(out);
            }
        }));
    }

    private void reject(ConnectedPlayer player, String message) throws IOException {
        player.peer.send(frame(REJECT, output -> output.writeUTF(message)));
    }

    private void sendInventory(ConnectedPlayer player) throws IOException {
        byte[] packet = world.customInventory(player.handle);
        if (packet == null) packet = world instanceof ChunkWorld ? ((ChunkWorld) world).inventoryPacket(player.handle) : frame(INVENTORY, output -> {
            for (StackData stack : world.inventory(player.handle)) {
                StackData.write(output, stack);
            }
        });
        if (!java.util.Arrays.equals(player.inventoryFrame, packet)) {
            player.inventoryFrame = packet;
            player.peer.send(packet);
        }
    }

    private void trackChanges() {
        if (world instanceof ChunkWorld) return;
        byte[] blocks = world.blocks();
        byte[] data = world.blockData();
        List<java.util.BitSet> pending = new ArrayList<>();
        for (ConnectedPlayer player : players) {
            if (player != null && player.room == active && player.dirtyBlocks != null) pending.add(player.dirtyBlocks);
        }
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] != active.baseline[i] || (data[i] & 240) != (active.metadata[i] & 240)) {
                active.baseline[i] = blocks[i];
                active.metadata[i] = data[i];
                for (java.util.BitSet dirty : pending) dirty.set(i);
            }
        }
    }

    private void publishTrackedEntities(List<ServerWorld.TrackedEntity> snapshot) throws IOException {
        for (ConnectedPlayer player : players) {
            if (player == null || player.room != active || player.handle == null || player.pose == null
                    || !player.peer.canQueueBulk()) continue;
            java.util.Set<Integer> visible = new java.util.HashSet<>();
            List<ServerWorld.TrackedEntity> states = new ArrayList<>(), added = new ArrayList<>();
            for (ServerWorld.TrackedEntity entity : snapshot) {
                long chunk = (long) ((int) Math.floor(entity.x) >> 4) << 32
                        | ((int) Math.floor(entity.z) >> 4) & 0xffffffffL;
                if (!player.sentChunks.contains(chunk)) continue;
                boolean known = player.trackedEntities.contains(entity.id);
                int radius = known ? 112 : 96;
                if (player.pose.distanceSquared(entity.x, entity.y, entity.z) > radius * radius) continue;
                visible.add(entity.id);
                states.add(entity);
                if (!known) added.add(entity);
            }
            if (!visible.equals(player.trackedEntities)) {
                List<Integer> removed = new ArrayList<>();
                for (int id : player.trackedEntities) if (!visible.contains(id)) removed.add(id);
                int generation = ++player.entityGeneration;
                player.peer.send(frame(ENTITY_ROSTER, out -> {
                    out.writeInt(generation);
                    out.writeShort(removed.size());
                    for (int id : removed) out.writeInt(id);
                    out.writeShort(added.size());
                    for (ServerWorld.TrackedEntity entity : added) out.write(entity.state);
                }));
                player.trackedEntities.clear();
                player.trackedEntities.addAll(visible);
            }
            if (!states.isEmpty()) player.peer.sendLatest(frame(ENTITIES, out -> {
                out.writeInt(player.entityGeneration);
                out.writeShort(states.size());
                for (ServerWorld.TrackedEntity entity : states) out.write(entity.state);
            }));
        }
    }

    private int streamPreviewTerrain(int cursor, long deadline) throws IOException {
        for (int offset = 0; offset < players.length && System.nanoTime() < deadline; offset++) {
            int index = (cursor + offset) % players.length;
            ConnectedPlayer player = players[index];
            if (player == null || player.handle == null || player.peer.closed) continue;
            select(player.room);
            if (world instanceof ChunkWorld && streamChunks(player, (ChunkWorld) world, deadline))
                return (index + 1) % players.length;
        }
        return cursor;
    }

    private boolean streamChunks(ConnectedPlayer player, ChunkWorld terrain, long deadline) throws IOException {
        if (player.pose == null || !player.peer.canQueueBulk() || !terrain.canStreamTerrain()) return false;
        if (player.acknowledgeChunks && player.pendingChunks.size() >= 8) return false;
        int centerX = ((int) Math.floor(player.pose.x)) >> 4;
        int centerZ = ((int) Math.floor(player.pose.z)) >> 4;
        final int radius = 8;
        player.sentChunks.removeIf(key -> Math.abs((int) (key >> 32) - centerX) > radius
            || Math.abs((int) (long) key - centerZ) > radius);
        int sent = 0;
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = centerX + dx, z = centerZ + dz;
                    long key = (long) x << 32 | (z & 0xffffffffL);
                    if (player.sentChunks.contains(key) || player.pendingChunks.contains(key)) continue;
                    boolean cached = terrain.chunkCached(x, z);
                    if (System.nanoTime() >= deadline || sent != 0 && !cached) return sent != 0;
                    player.peer.send(terrain.chunkPacket(x, z));
                    player.sentChunks.add(key);
                    if (player.acknowledgeChunks) player.pendingChunks.add(key);
                    int limit = player.acknowledgeChunks ? 4 : 1;
                    if (BuildProfile.CURRENT.infdevAlphaSave()) limit = cached ? 2 : 1;
                    if (++sent >= limit || player.pendingChunks.size() >= 8 || !player.peer.canQueueBulk()) return true;
                }
            }
        }
        return sent != 0;
    }

    private void flushChanges(ConnectedPlayer player) throws IOException {
        java.util.BitSet dirty = player.dirtyBlocks;
        if (dirty.isEmpty() || !player.peer.canQueueBulk()) return;
        int[] indices = new int[PATCH_SIZE];
        int count = 0;
        for (int index = dirty.nextSetBit(0); index >= 0 && count < PATCH_SIZE; index = dirty.nextSetBit(index + 1)) {
            indices[count++] = index;
            dirty.clear(index);
        }
        final int length = count;
        player.peer.send(frame(PATCH, output -> {
            output.writeShort(length);
            for (int i = 0; i < length; i++) {
                output.writeInt(indices[i]);
                output.writeByte(active.baseline[indices[i]]);
                output.writeByte((active.metadata[indices[i]] & 240) >>> 4);
            }
        }));
    }

    private void sendGlobal(byte[] packet) {
        for (ConnectedPlayer player : players) {
            if (player != null && player.handle != null) player.peer.send(packet);
        }
    }

    private void sendTransient(byte[] packet) {
        for (ConnectedPlayer player : players) {
            if (player != null && player.room == active && player.handle != null && player.peer.canQueueBulk()) player.peer.send(packet);
        }
    }

    private void sendChunkUpdate(byte[] packet) {
        if (!BuildProfile.REWRITE) {
            sendAll(packet);
            return;
        }
        java.nio.ByteBuffer block = java.nio.ByteBuffer.wrap(packet, 1, packet.length - 1);
        int x = block.getInt(), y = block.getInt(), z = block.getInt();
        long chunk = (long) (x >> 4) << 32 | ((z >> 4) & 0xffffffffL);
        int cell = ((x & 15) << 12) | ((z & 15) << 8) | y;
        for (ConnectedPlayer player : players) {
            if (player == null || player.room != active || player.handle == null || !player.sentChunks.contains(chunk)) continue;
            java.util.Map<Integer, byte[]> changes = player.chunkUpdates.computeIfAbsent(chunk, ignored -> new java.util.LinkedHashMap<>());
            changes.put(cell, packet);
            if (changes.size() >= 128) {
                // Re-stream the full column if a large simulation update changes many of its blocks.
                player.chunkUpdates.remove(chunk);
                player.sentChunks.remove(chunk);
            }
        }
    }

    private void flushChunkUpdates(ConnectedPlayer player) {
        java.util.Iterator<java.util.Map.Entry<Long, java.util.Map<Integer, byte[]>>> it =
                player.chunkUpdates.entrySet().iterator();
        while (it.hasNext() && player.peer.canQueueBulk()) {
            java.util.Map.Entry<Long, java.util.Map<Integer, byte[]>> chunk = it.next();
            if (player.sentChunks.contains(chunk.getKey())) {
                java.util.Iterator<byte[]> updates = chunk.getValue().values().iterator();
                while (updates.hasNext() && player.peer.canQueueBulk()) {
                    player.peer.send(updates.next());
                    updates.remove();
                }
            }
            if (!player.sentChunks.contains(chunk.getKey()) || chunk.getValue().isEmpty()) it.remove();
        }
    }

    private void sendAll(byte[] packet) {
        for (ConnectedPlayer player : players) {
            if (player != null && player.room == active && player.handle != null) {
                if (packet[0] == STEVE_MOBS || packet[0] == ENTITIES || packet[0] == WORLD_TIME || packet[0] == PLAYER_POSES) player.peer.sendLatest(packet);
                else player.peer.send(packet);
            }
        }
    }

    private void sendOthers(ConnectedPlayer source, byte[] packet) {
        for (ConnectedPlayer other : players) {
            if (other != null && other.room == source.room && other != source && other.handle != null) other.peer.send(packet);
        }
    }

    static byte[] frame(int id, Encode payload) throws IOException {
        return Wire.frame(id, payload);
    }


    private static final class ConnectedPlayer {
        final Peer peer;
        final int id;
        long nextSteve;
        String authName, authChallenge;
        java.util.concurrent.CompletableFuture<String> authResult;
        final long loginDeadline = System.nanoTime() + 15_000_000_000L;
        Object handle;
        java.util.BitSet dirtyBlocks;
        final java.util.Set<Long> sentChunks = new java.util.HashSet<>();
        final java.util.Map<Long, java.util.Map<Integer, byte[]>> chunkUpdates = new java.util.LinkedHashMap<>();
        final java.util.Set<Long> pendingChunks = new java.util.HashSet<>();
        final java.util.Set<Integer> trackedEntities = new java.util.HashSet<>();
        int entityGeneration;
        boolean acknowledgeChunks;
        boolean snapshotReady, switching, arrivingByPortal;
        boolean breakProgress;
        boolean minecartRiding;
        long nextBreakUpdate;
        WorldSlot room;
        long snapshotDeadline;
        String name, displayName;
        byte[] inventoryFrame;
        byte[] menuFrame;
        byte[] armorFrame;
        int hitPoints = -1;
        boolean dead;
        boolean awaitingRespawnPose;
        long nextAttack, nextBlockUse, nextItemUse;
        int air = Integer.MIN_VALUE, fire = Integer.MIN_VALUE;
        int menuToken;
        Pose pose;
        float[] bounds;

        void resetForWorld(WorldSlot destination) {
            sentChunks.clear();
            chunkUpdates.clear();
            pendingChunks.clear();
            trackedEntities.clear();
            entityGeneration = 0;
            acknowledgeChunks = false;
            room = destination;
            handle = null;
            pose = null;
            bounds = null;
            inventoryFrame = armorFrame = menuFrame = null;
            menuToken = 0;
            hitPoints = -1;
            air = fire = Integer.MIN_VALUE;
            nextAttack = nextBlockUse = 0;
            dead = awaitingRespawnPose = snapshotReady = false;
            switching = true;
        }

        ConnectedPlayer(Peer peer, int id) {
            this.peer = peer;
            this.id = id;
        }
    }
}

