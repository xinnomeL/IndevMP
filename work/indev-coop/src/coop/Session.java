package coop;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.InetAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static coop.Wire.*;

public final class Session {
    private static Object creationScreen;
    private static final int PORT = 25565;
    private static final AtomicReference<Peer> READY = new AtomicReference<>();
    private static final String[] BOUNDS = {
        "f_87518512", "f_80314167", "f_85940458", "f_89130367", "f_98553650", "f_24562106"
    };
    private static final EntityReplicas entities = new EntityReplicas();
    private static final Map<Integer, RemotePlayer> remotes = new HashMap<>();
    private static Peer peer;
    private static boolean joined;
    private static boolean respawnPending;
    private static long lastRespawnRequest;
    private static Object world;
    private static Object offlineWorld, offlineController;
    private static boolean switchingWorld;
    private static Object localClient;
    private static StackData[] serverInventory;
    private static int air = 300, fire;
    private static final ContainerUi containers = new ContainerUi();
    private static volatile InetSocketAddress directAddress;
    private static volatile String status;

    static String directConnect(String address) {
        InetSocketAddress requested;
        try {
            requested = parseAddress(address);
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage();
        }
        cancelDirectConnect();
        status = "Connecting...";
        directAddress = requested;
        Thread connector = new Thread(() -> connect(requested), "indevmp-connect");
        connector.setDaemon(true);
        connector.start();
        return null;
    }

    static InetSocketAddress parseAddress(String address) {
        String hostname = address.trim(), portText = null;
        if (hostname.startsWith("[")) {
            int end = hostname.indexOf(']');
            if (end < 0 || !hostname.substring(1, end).contains(":")) {
                throw new IllegalArgumentException("Enter IPv6 as [address]:port.");
            }
            if (end + 1 < hostname.length()) {
                if (hostname.charAt(end + 1) != ':') throw new IllegalArgumentException("Enter IPv6 as [address]:port.");
                portText = hostname.substring(end + 2);
            }
            hostname = hostname.substring(1, end);
        } else {
            int separator = hostname.indexOf(':');
            if (separator >= 0 && separator == hostname.lastIndexOf(':')) {
                portText = hostname.substring(separator + 1);
                hostname = hostname.substring(0, separator);
            }
        }
        if (hostname.isEmpty() || hostname.matches(".*[\\s/\\[\\]].*")) {
            throw new IllegalArgumentException("Enter an IP address or hostname.");
        }
        int port = PORT;
        if (portText != null) {
            try {
                if (!portText.matches("[0-9]{1,5}")) throw new NumberFormatException();
                port = Integer.parseInt(portText);
                if (port < 1 || port > 65535) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                throw new IllegalArgumentException("Enter a port from 1 to 65535.");
            }
        }
        return InetSocketAddress.createUnresolved(hostname, port);
    }

    static String connectionStatus() {
        return status;
    }

    static void cancelDirectConnect() {
        disconnect(null);
    }

    static void leaveWorld(Object client) {
        if (!isGuestWorld(Game.get(client, Game.WORLD))) {
            return;
        }
        returnToTitle(client, null);
    }

    private static void returnToTitle(Object client, String message) {
        boolean inWorld = switchingWorld || isGuestWorld(Game.get(client, Game.WORLD));
        world = null;
        disconnect(message);
        if (!inWorld) return;
        if (!BuildProfile.CURRENT.hasTitleScreen() && offlineWorld != null) {
            Game.put(client, "f_17639899", offlineController);
            Game.put(client, Game.WORLD, offlineWorld);
            Game.call(client, "m_75727284", offlineWorld);
            offlineWorld = null;
            offlineController = null;
            ConnectMenu.openFromStart(client);
            return;
        }
        Game.call(client, "m_75727284", (Object) null);
        Game.put(client, Game.WORLD, null);
        Game.put(client, Game.PLAYER, null);
        Game.call(client, "m_52715402", (Object) null);
    }

    private Session() {}

    public static void beforeTick(Object client) {
        if (creationScreen != null && Game.get(client, "f_70816363") != creationScreen) {
            disconnect(null);
            return;
        }
        if (peer == null && directAddress == null) {
            return;
        }
        localClient = client;
        if (peer == null) {
            peer = READY.getAndSet(null);
            if (peer == null) {
                return;
            }
            String name = Wire.setting("player", null);
            if (name == null) {
                Object session = Game.get(client, "f_69329575");
                name = session == null ? "Player" : (String) Game.get(session, "f_18340302");
            }
            final String playerName = name;
            send(LOGIN, out -> {
                out.writeUTF(playerName);
                out.writeByte(BREAK_PROGRESS);
            });
        }
        try {
            for (int processed = 0; processed < 64 && peer != null; processed++) {
                byte[] frame = peer.incoming.poll();
                if (frame == null) {
                    break;
                }
                receive(client, frame);
            }
            if (peer != null && peer.closed) {
                returnToTitle(client, "Connection to server lost.");
            }
        } catch (IOException exception) {
            returnToTitle(client, exception.getMessage());
        }
    }

    public static void afterTick(Object client) {
        if (peer == null || !joined || !isGuestWorld(Game.get(client, Game.WORLD))) {
            return;
        }
        Object player = Game.get(client, Game.PLAYER);
        Pose local = Game.readPlayer(player);
        if (local != null) {
            if (BuildProfile.CURRENT.hasDaylightCycle()) {
                Game.put(world, "f_93425566", (Game.integer(world, "f_93425566") + 1) % 24000);
            }
            applyExposure(player);
            refreshInventory(player);
            sendPosition(player);
            if (!BuildProfile.CURRENT.hasCreativePicker()) containers.tick(client);
            ChatOverlay.tick(client);
        }
    }

    private static void connect(InetSocketAddress requested) {
        try {
            for (InetAddress address : InetAddress.getAllByName(requested.getHostString())) {
                if (requested != directAddress) return;
                Socket socket = new Socket();
                try {
                    socket.connect(new InetSocketAddress(address, requested.getPort()), 2500);
                    synchronized (READY) {
                        if (requested == directAddress) {
                            READY.set(new Peer(socket, Peer.MAX_FRAME, BUILD));
                            return;
                        }
                    }
                } catch (IOException ignored) {
                    // A hostname can resolve to both reachable and unreachable addresses.
                }
                socket.close();
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // Report failure after resolving or trying all addresses.
        }
        synchronized (READY) {
            if (requested == directAddress) {
                status = "Could not connect. Check the address and port.";
                directAddress = null;
            }
        }
    }

    private static void disconnect(String message) {
        synchronized (READY) {
            directAddress = null;
            Peer pending = READY.getAndSet(null);
            if (pending != null) {
                pending.close();
            }
        }
        if (peer != null) {
            peer.close();
        }
        peer = null;
        joined = false;
        switchingWorld = false;
        respawnPending = false;
        creationScreen = null;
        for (RemotePlayer remote : remotes.values()) remote.releaseAvatar();
        remotes.clear();
        breaking.clear();
        serverInventory = null;
        pickupItems.clear();
        air = 300;
        fire = 0;
        ConnectMenu.clearDeathConfirmation();
        containers.clear();
        entities.clear();
        ChatOverlay.clear();
        status = message;
        if (message != null) {
            System.out.println("[IndevMP] " + message);
        }
    }

    private static void applyEnvironment(Object replica, int index, int value) {
        if (BuildProfile.CURRENT.usesPrototypeStacks() && (index == 3 || index == 5 || index == 6 || index == 10)) return;
        String field = Game.ENVIRONMENT[index];
        if (!BuildProfile.CURRENT.hasDaylightCycle()) {
            if (field.equals("f_49392765")) {
                Game.put(replica, field, Float.intBitsToFloat(value));
                return;
            }
            if (field.equals("f_12503429") || field.equals("f_93425566")) return;
        }
        Game.put(replica, field, value);
    }

    private static void loadSnapshot(Object client, DataInputStream input) throws IOException {
        if (world != null) {
            throw new IOException("Duplicate world snapshot");
        }
        int width = input.readInt(), height = input.readInt(), depth = input.readInt();
        if (width < 8 || width > 1024 || height < 8 || height > 256 || depth < 8 || depth > 1024
                || (long) width * height * depth > MAX_VOLUME) {
            throw new IOException("Unsupported snapshot dimensions");
        }
        Object replica = Game.newWorld(client);
        int[] settings = new int[Game.ENVIRONMENT.length];
        for (int i = 0; i < settings.length; i++) {
            settings[i] = input.readInt();
            applyEnvironment(replica, i, settings[i]);
        }
        float spawnYaw = input.readFloat();
        int volume = width * height * depth;
        if (input.available() != volume * 2) {
            throw new IOException("Incorrect snapshot size");
        }
        byte[] blocks = new byte[volume];
        byte[] data = new byte[volume];
        input.readFully(blocks);
        input.readFully(data);
        byte[] assembledBlocks = blocks.clone();
        if (BuildProfile.CURRENT.usesFebruary02Engine()) {
            Game.call(replica, BuildProfile.CURRENT.worldDataMethod(), width, height, depth, assembledBlocks);
            System.arraycopy(data, 0, Game.get(replica, Game.DATA), 0, data.length);
        } else {
            Game.call(replica, BuildProfile.CURRENT.worldDataMethod(), width, height, depth, assembledBlocks, data);
        }
        // Indev's initializer rebuilds the border. Keep the server's exact terrain there too.
        System.arraycopy(blocks, 0, assembledBlocks, 0, blocks.length);
        for (int i = 0; i < settings.length; i++) {
            applyEnvironment(replica, i, settings[i]);
        }
        Game.put(replica, "f_55828718", spawnYaw);
        Game.put(replica, "f_17104772", false);
        if (!BuildProfile.CURRENT.hasTitleScreen() && !switchingWorld) {
            offlineWorld = Game.get(client, Game.WORLD);
            offlineController = Game.get(client, "f_17639899");
        }
        world = replica;
        if (BuildProfile.CURRENT.usesFebruary02Engine()) {
            // These applet builds may skip assigning the world in their native loader.
            Game.put(client, Game.WORLD, replica);
        }
        Game.call(client, "m_75727284", replica);
        Game.put(client, Game.WORLD, replica);
        if (switchingWorld && BuildProfile.CURRENT == BuildProfile.FEBRUARY_01_0025) {
            Object textures = Game.get(client, "f_45465196");
            int terrain = (Integer) Game.call(textures, "m_33729172", "/terrain.png");
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, terrain);
            Game.call(textures, "m_49327126");
        }
        Game.call(client, "m_52715402", (Object) null);
        ConnectMenu.clearConnectScreen();
        send(JOIN_READY, out -> {});
    }

    private static void applyPatch(Object client, DataInputStream input) throws IOException {
        int count = input.readUnsignedShort();
        if (count > PATCH_SIZE || input.available() != count * 6) {
            throw new IOException("Invalid block update");
        }
        int width = Game.integer(world, Game.X);
        int depth = Game.integer(world, Game.Z);
        int height = Game.integer(world, Game.Y);
        byte[] blocks = (byte[]) Game.get(world, Game.BLOCKS);
        for (int i = 0; i < count; i++) {
            int index = input.readInt(), block = input.readUnsignedByte(), metadata = input.readUnsignedByte();
            if (index < 0 || index >= blocks.length || block > 127 || metadata > 15) {
                throw new IOException("Invalid block update");
            }
            int x = index % width, y = index / width / depth, z = index / width % depth;
            int old = blocks[index] & 255;
            if (old != 0 && old != 51 && block == 0) Game.breakParticles(client, x, y, z);
            boolean border = x == 0 || x == width - 1 || y == 0 || y == height - 1 || z == 0 || z == depth - 1;
            if (border || liquid(block) || block == 0 && liquid(old)) {
                Game.call(world, "m_37343810", x, y, z, block);
                if (BuildProfile.CURRENT.hasAppletGenerator()) {
                    Game.call(world, "m_59001298", x, y, z, x, y, z);
                } else {
                    for (Object listener : (java.util.List<?>) Game.get(world, "f_92573900")) {
                        Game.call(listener, "m_90986344", x, y, z);
                    }
                }
            } else {
                Game.call(world, "m_09487374", x, y, z, block);
            }
            if (BuildProfile.CURRENT.usesFebruary02Engine()) {
                byte[] data = (byte[]) Game.get(world, Game.DATA);
                data[index] = (byte) ((data[index] & 15) | (metadata << 4));
            } else {
                Game.call(world, "m_38188749", x, y, z, metadata);
            }
        }
    }

    private static boolean liquid(int block) {
        return block >= 8 && block <= 11;
    }

    private static boolean sharedBreaking;
    private static final Game.Breaking breaking = new Game.Breaking();

    public static void captureBreaking(Object renderer, Object hit) {
        if (world != null && joined && peer != null && sharedBreaking) breaking.capture(renderer, hit, peer::send);
    }

    public static void renderBreaking(Object renderer, float delta) {
        if (world == null || localClient == null) return;
        if (BuildProfile.CURRENT == BuildProfile.DECEMBER_31_2255) {
            captureBreaking(renderer, Game.get(localClient, "f_81460813"));
        }
        breaking.render(renderer, localClient, delta);
    }

    private static void receive(Object client, byte[] frame) throws IOException {
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(frame));
        int type = input.readUnsignedByte();
        if (type == PLAYER_POSES) {
            int count = input.readUnsignedShort();
            if (count > MAX_PLAYERS || input.available() != count * (Integer.BYTES + POSITION_SIZE - 1)) {
                throw new IOException("Invalid player poses");
            }
            long now = System.nanoTime();
            for (int i = 0; i < count; i++) {
                RemotePlayer remote = remotes.get(input.readInt());
                Pose pose = Pose.read(input);
                if (remote != null) remote.update(pose, now);
            }
        } else if (type == PLAYER_LEFT && frame.length == 5) {
            RemotePlayer remote = remotes.remove(input.readInt());
            if (remote != null) remote.releaseAvatar();
        } else if (type == AUTH_CHALLENGE && peer != null && !joined) {
            Wire.proveSession(peer, input.readUTF());
        } else if (type == REJECT) {
            disconnect(input.readUTF());
        } else if (type == WORLD_SWITCH && joined && world != null) {
            status = "Joining world " + input.readUTF() + "...";
            joined = false;
            switchingWorld = true;
            respawnPending = false;
            for (RemotePlayer remote : remotes.values()) remote.releaseAvatar();
            remotes.clear();
            breaking.clear();
            entities.clear();
            containers.clear();
            serverInventory = null;
            ConnectMenu.clearDeathConfirmation();
            ChatOverlay.clear();
            world = null;
        } else if (type == SNAPSHOT) {
            creationScreen = null;
            loadSnapshot(client, input);
        } else if (type == JOIN_COMPLETE && world != null && !joined && frame.length <= 2) {
            sharedBreaking = frame.length == 2 && input.readUnsignedByte() == BREAK_PROGRESS;
            joined = true;
            switchingWorld = false;
            status = null;
            System.out.println("[IndevMP] Joined server world");
        } else if (type == CREATE_LEVEL && frame.length == 2 && world == null) {
            if (!input.readBoolean()) {
                status = "Waiting for the first player to create the world...";
                return;
            }
            try {
                Class<?> screenType = Game.type(client, "C_48207600");
                creationScreen = screenType.getConstructors()[0].newInstance(Game.get(client, "f_70816363"));
                Game.call(client, "m_52715402", creationScreen);
            } catch (ReflectiveOperationException exception) {
                throw new IOException("Cannot open the original Indev world menu", exception);
            }
        } else if (type == RESTORE_POSITION && world != null && frame.length == POSITION_SIZE) {
            Pose restore = Pose.read(input);
            Object player = Game.get(client, Game.PLAYER);
            if (respawnPending) Game.call(player, "m_44455199");
            float feet = restore.y - Game.decimal(player, "f_85480687");
            boolean centeredBox = BuildProfile.CURRENT.usesFebruary02Engine();
            if (BuildProfile.CURRENT.hasAppletGenerator()) {
                Game.call(player, "m_70517412", restore.x, restore.y, restore.z);
                Game.put(player, "f_80130373", restore.yaw);
                Game.put(player, "f_03549461", restore.pitch);
            } else {
                Game.call(player, "m_12877971", restore.x, centeredBox ? restore.y : feet,
                    restore.z, restore.yaw, restore.pitch);
            }
            if (centeredBox) {
                Object box = Game.get(player, "f_00583773");
                float height = Game.decimal(box, BOUNDS[4]) - Game.decimal(box, BOUNDS[1]);
                Game.put(box, BOUNDS[1], feet);
                Game.put(box, BOUNDS[4], feet + height);
            }
            if (respawnPending) {
                Game.put(player, "f_24826402", 0f);
                Game.put(player, "f_35148123", 0f);
                Game.put(player, "f_21201587", 0f);
                Game.call(client, "m_52715402", (Object) null);
            }
            respawnPending = false;
        } else if (type == ROSTER && world != null) {
            int count = input.readUnsignedShort();
            if (count > MAX_PLAYERS) throw new IOException("Invalid player roster");
            for (int i = 0; i < count; i++) {
                int id = input.readInt();
                if (id <= 0 || remotes.containsKey(id) || remotes.size() >= MAX_PLAYERS - 1) {
                    throw new IOException("Invalid player ID");
                }
                RemotePlayer remote = new RemotePlayer(input.readUTF());
                if (input.readBoolean()) remote.deathAt = System.nanoTime();
                remote.armor = readArmor(input);
                remotes.put(id, remote);
            }
            if (input.available() != 0) throw new IOException("Unexpected roster data");
        } else if (type == CHAT) {
            ChatOverlay.receive(input.readUTF());
        } else if (type == SYSTEM_CHAT) {
            String message = input.readUTF();
            int color = input.available() == Integer.BYTES ? input.readInt() : 0xffff55;
            ChatOverlay.receive(message, color);
        } else if (type == ARMOR && world != null) {
            int id = input.readInt();
            StackData[] gear = readArmor(input);
            RemotePlayer remote = remotes.get(id);
            if (id == 0) {
                Game.setArmor(world, Game.get(client, Game.PLAYER), gear);
            } else if (remote != null) {
                remote.armor = gear;
                if (remote.avatar != null) remote.avatar.armor(gear);
            }
        } else if (type == PLAYER_HEALTH && world != null && frame.length == 2) {
            Object player = Game.get(client, Game.PLAYER);
            int old = Game.integer(player, "f_05442563"), hp = input.readUnsignedByte();
            if (hp > 20) throw new IOException("Invalid health");
            if (old <= 0 && hp > 0 && !respawnPending) {
                Game.call(player, "m_44455199");
                Game.call(client, "m_52715402", (Object) null);
            }
            if (hp < old) {
                Game.put(player, "f_08026980", old);
                Game.put(player, "f_51635995", 10);
                if (hp == 0) Game.call(player, "m_21437816", (Object) null);
            }
            Game.put(player, "f_05442563", hp);
        } else if (type == PLAYER_EXPOSURE && world != null && frame.length == 5) {
            air = input.readShort();
            fire = input.readShort();
            if (air < -19 || air > 300 || fire < -20 || fire > 601) throw new IOException("Invalid player exposure");
            applyExposure(Game.get(client, Game.PLAYER));
        } else if (type == REMOTE_DEATH && frame.length == 6) {
            RemotePlayer remote = remotes.get(input.readInt());
            boolean dead = input.readBoolean();
            if (remote != null) remote.deathAt = dead ? System.nanoTime() : 0;
        } else if (type == PICKUP && world != null) {
            int collectorId = input.readInt();
            boolean arrow = input.readBoolean();
            int id = input.readInt();
            float x = input.readFloat(), y = input.readFloat(), z = input.readFloat();
            StackData stack = StackData.read(input);
            Pose collector = Pose.read(input);
            if (stack == null || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                throw new IOException("Invalid pickup effect");
            }
            if (collectorId == 0) pickupItems.add(stack.id);
            if (!BuildProfile.CURRENT.hasAppletGenerator()) {
                java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
                float pitch = ((random.nextFloat() - random.nextFloat()) * .7f + 1f) * 2f;
                if (BuildProfile.CURRENT.usesFebruary01Engine()) {
                    Game.call(Game.get(client, "f_52467463"), "m_03593803", "random.pop", x, y, z, .2f, pitch);
                } else {
                    Game.call(world, "m_14911682", x, y, z, "random.pop", .2f, pitch);
                }
            }
            Object player = Game.get(client, Game.PLAYER);
            Object model = entities.pickedUp(world, player, arrow, id, stack, x, y, z);
            if (BuildProfile.CURRENT.usesFebruary01Engine()) return;
            if (collectorId == 0) {
                Game.call(player, "m_44124769", model);
            } else {
                RemotePlayer remote = remotes.get(collectorId);
                if (remote != null) remote.avatar(world).pickup(client, model, remote.pose == null ? collector : remote.pose);
            }
        } else if (type == WORLD_TIME && world != null && frame.length == 4) {
            int time = input.readUnsignedShort(), sunLight = input.readUnsignedByte();
            if (time >= 24000 || sunLight > 15) throw new IOException("Invalid world clock");
            if (!BuildProfile.CURRENT.hasDaylightCycle()) return;
            Game.put(world, "f_93425566", time);
            if (Game.integer(world, "f_12503429") != sunLight) {
                Object light = Game.get(world, "f_77779732");
                Game.call(light, "m_73748000", sunLight);
            }
        } else if (type == SOUND && world != null) {
            String sound = input.readUTF();
            float x = input.readFloat(), y = input.readFloat(), z = input.readFloat();
            float volume = input.readFloat(), pitch = input.readFloat();
            if (BuildProfile.CURRENT.usesPrototypeStacks()) {
                Game.call(Game.get(client, "f_52467463"), "m_03593803", sound, x, y, z, volume, pitch);
            } else {
                Game.call(world, "m_14911682", x, y, z, sound, volume, pitch);
            }
        } else if (type == EXPLOSION_PARTICLE && world != null) {
            int count = input.readUnsignedShort();
            if (BuildProfile.CURRENT.usesIndexedInventory()) return;
            if (count > 256 || input.available() != count * 6 * Float.BYTES) {
                throw new IOException("Invalid explosion particles");
            }
            for (int i = 0; i < count; i++) {
                Game.call(world, "m_35448615", "explode", input.readFloat(), input.readFloat(), input.readFloat(),
                    input.readFloat(), input.readFloat(), input.readFloat());
            }
        } else if (type == HURT && world != null) {
            int id = input.readInt();
            int ticks = input.readUnsignedByte();
            float direction = input.readFloat();
            float x = input.readFloat(), y = input.readFloat(), z = input.readFloat();
            if (id == 0) {
                Object player = Game.get(client, Game.PLAYER);
                Game.put(player, "f_51635995", ticks);
                Game.put(player, "f_08273840", ticks);
                Game.put(player, "f_13392142", Float.isFinite(direction) ? direction : 0f);
                Game.put(player, "f_24826402", Float.isFinite(x) ? x : 0f);
                Game.put(player, "f_35148123", Float.isFinite(y) ? y : 0f);
                Game.put(player, "f_21201587", Float.isFinite(z) ? z : 0f);
            } else {
                RemotePlayer remote = remotes.get(id);
                if (remote != null) remote.avatar(world).hurt(ticks);
            }
        } else if (type == PATCH && world != null) {
            applyPatch(client, input);
        } else if (type == BREAK_PROGRESS) {
            breaking.receive(input);
        } else if (type == INVENTORY && world != null) {
            serverInventory = StackData.readInventory(input);
            refreshInventory(Game.get(client, Game.PLAYER));
            pickupItems.clear();
        } else if (type == MENU_STATE && world != null) {
            containers.receive(client, world, input);
        } else if (type == ENTITIES && world != null) {
            entities.read(world, Game.get(client, Game.PLAYER), input);
        } else {
            throw new IOException("Unexpected packet " + type);
        }
    }

    private static void applyExposure(Object player) {
        if (BuildProfile.CURRENT.hasAppletGenerator()) Game.put(player, "f_13777307", air);
        else if (!BuildProfile.CURRENT.usesIndexedInventory()) Game.put(player, "f_30890759", air);
        if (!BuildProfile.CURRENT.usesPrototypeStacks()) Game.put(player, "f_56993461", fire);
    }

    private static StackData[] readArmor(DataInputStream input) throws IOException {
        StackData[] gear = new StackData[4];
        for (int i = 0; i < gear.length; i++) gear[i] = StackData.read(input);
        return gear;
    }

    private static final java.util.Set<Integer> pickupItems = new java.util.HashSet<>();

    private static void refreshInventory(Object player) {
        if (BuildProfile.CURRENT.hasCreativePicker() || serverInventory == null || player == null) {
            return;
        }
        Object inventory = Game.get(player, "f_29439708");
        Object[] slots = (Object[]) Game.get(inventory, "f_35249023");
        for (int slot = 0; slot < serverInventory.length; slot++) {
            StackData canonical = serverInventory[slot];
            Object current = slots[slot];
            if (canonical == null) {
                slots[slot] = null;
            } else if (current == null || !canonical.matches(Game.itemId(current),
                    Game.integer(current, "f_60602012"), Game.itemDamage(current))) {
                Object replacement = Game.itemStack(world, canonical);
                if (pickupItems.contains(canonical.id)
                        && (current == null || Game.itemId(current) != canonical.id
                            || canonical.count > Game.integer(current, "f_60602012"))) {
                    Game.put(replacement, "f_40714509", 5);
                }
                slots[slot] = replacement;
            }
        }
    }

    public static boolean isGuestWorld(Object candidate) {
        return world != null && candidate == world;
    }

    public static boolean hasServerHealth(Object player) {
        return world != null && localClient != null && player == Game.get(localClient, Game.PLAYER);
    }

    public static void initializeWorldPlayer(Object client, Object controller, Object player) {
        if (BuildProfile.CURRENT.usesFebruary02Engine() && isGuestWorld(Game.get(client, Game.WORLD))) {
            // The singleplayer controller builds a starter house at the new player's position.
            return;
        }
        Game.call(controller, "m_46440196", player);
    }

    public static boolean shouldPause(Object client, Object screen) {
        return !isGuestWorld(Game.get(client, Game.WORLD)) && (Boolean) Game.call(screen, "m_47190451");
    }

    public static void attack(Object client, int button) {
        if (button != 0 || peer == null || !isGuestWorld(Game.get(client, Game.WORLD))) return;
        Object player = Game.get(client, Game.PLAYER);
        if (Game.integer(player, "f_05442563") <= 0) return;
        int slot = Game.integer(Game.get(player, "f_29439708"), "f_13682807");
        sendPosition(player);
        send(ATTACK, out -> out.writeByte(slot));
    }

    public static void dropIndexed(Object player, int slot) {
        if (isGuestWorld(Game.get(player, "f_94306729"))) {
            sendPosition(player);
            send(DROP, out -> out.writeByte(slot));
        } else {
            Game.call(player, "m_90783905", slot);
        }
    }

    public static void requestRespawn() {
        long now = System.nanoTime();
        if (peer != null && joined && (!respawnPending || now - lastRespawnRequest >= 1_000_000_000L)) {
            respawnPending = true;
            lastRespawnRequest = now;
            send(RESPAWN, out -> {});
        }
    }

    public static boolean isLocalOnlyEntity(Object candidate, Object entity) {
        String playerType = BuildProfile.CURRENT.hasCreativePicker() ? "C_40996800" : "C_57778754";
        return isGuestWorld(candidate) && !Game.type(candidate, playerType).isInstance(entity);
    }

    public static boolean changeBlock(Object candidate, int x, int y, int z, int block) {
        if (!isGuestWorld(candidate)) {
            return (Boolean) Game.call(candidate, "m_09487374", x, y, z, block);
        }
        if (peer != null && !peer.closed && localClient != null) {
            Object player = Game.get(localClient, Game.PLAYER);
            Object hit = Game.get(localClient, "f_81460813");
            if (player != null && hit != null && Game.integer(hit, "f_92820457") == 0) {
                int expected = (Integer) Game.call(candidate, "m_33234383", x, y, z);
                int face = Game.integer(hit, "f_72698539");
                int selected = Game.integer(Game.get(player, "f_29439708"), "f_13682807");
                sendPosition(player);
                send(EDIT, out -> {
                    out.writeInt(x);
                    out.writeInt(y);
                    out.writeInt(z);
                    out.writeByte(expected);
                    out.writeByte(block);
                    out.writeByte(selected);
                    out.writeByte(face);
                });
            }
        }
        // The server applies the edit and issues any drop or inventory changes.
        return false;
    }

    public static void drop(Object player, Object stack, boolean random) {
        if (localClient == null || !isGuestWorld(Game.get(localClient, Game.WORLD))) {
            if (BuildProfile.CURRENT.usesEarlyFebruaryEngine()) {
                Game.call(player, "m_90783905", stack);
            } else {
                Game.call(player, "m_90783905", stack, random);
            }
        } else {
            refreshInventory(player);
            if (peer != null && stack != null) {
                int selected = Game.integer(Game.get(player, "f_29439708"), "f_13682807");
                sendPosition(player);
                send(DROP, out -> out.writeByte(selected));
            }
        }
    }

    public static boolean inventoryClick(Object screen, int x, int y, int button) {
        if (BuildProfile.CURRENT.hasCreativePicker()) return false;
        Object client = Game.get(screen, "f_78495264");
        return isGuestWorld(Game.get(client, Game.WORLD)) && containers.click(screen, x, y, button);
    }

    public static boolean useBlock(Object block, Object targetWorld, int x, int y, int z, Object player) {
        if (!isGuestWorld(targetWorld)) {
            return (Boolean) Game.call(block, "m_39069644", targetWorld, x, y, z, player);
        }
        int id = (Integer) Game.call(targetWorld, "m_33234383", x, y, z);
        if (id == 54 || id == 58 || BuildProfile.CURRENT.isFurnace(id)) {
            if (peer != null) {
                sendPosition(player);
                containers.request(false, x, y, z);
            }
            return true;
        }
        return (Boolean) Game.call(block, "m_39069644", targetWorld, x, y, z, player);
    }

    public static Object useHeldItem(Object item, Object stack, Object targetWorld, Object player) {
        if (isGuestWorld(BuildProfile.CURRENT.usesIndexedInventory() ? Game.get(player, "f_94306729") : targetWorld)) {
            if (peer != null) {
                int slot = Game.integer(Game.get(player, "f_29439708"), "f_13682807");
                sendPosition(player);
                send(USE_ITEM, out -> out.writeByte(slot));
            }
            return stack;
        }
        return BuildProfile.CURRENT.usesIndexedInventory()
            ? Game.call(item, "m_94551825", stack, player)
            : Game.call(item, "m_94551825", stack, targetWorld, player);
    }

    public static boolean useItemOnBlock(Object item, Object stack, Object targetWorld, int x, int y, int z, int face) {
        if (!isGuestWorld(targetWorld)) {
            return Boolean.TRUE.equals(Game.call(item, "m_93921076", stack, targetWorld, x, y, z, face));
        }
        if (peer != null) {
            Object player = Game.get(localClient, Game.PLAYER);
            int slot = Game.integer(Game.get(player, "f_29439708"), "f_13682807");
            sendPosition(player);
            send(USE_ITEM_ON_BLOCK, out -> {
                out.writeInt(x);
                out.writeInt(y);
                out.writeInt(z);
                out.writeByte(face);
                out.writeByte(slot);
            });
        }
        return false;
    }

    public static boolean createLevel(int size, int shape, int type, int theme) {
        if (creationScreen == null || peer == null) return false;
        creationScreen = null;
        status = "Generating the server world...";
        send(CREATE_LEVEL, out -> {
            out.writeByte(size);
            out.writeByte(shape);
            out.writeByte(type);
            out.writeByte(theme);
        });
        return true;
    }

    public static void renderNames(Object scene, float delta) {
        if (world == null || localClient == null || remotes.isEmpty()) return;
        Object camera = Game.call(scene, "m_25838459", delta);
        long now = System.nanoTime();
        for (RemotePlayer remote : remotes.values()) {
            if (remote.pose == null) continue;
            float fraction = remote.motion.progress(now);
            Avatar.renderName(localClient, camera, remote.name, remote.motion.value(0, fraction),
                remote.motion.value(1, fraction), remote.motion.value(2, fraction));
        }
    }

    public static void renderCreativeScene(Object scene, float delta) {
        if (world != null) render(Game.call(scene, "m_25838459", delta), delta);
    }

    public static void render(Object camera, float delta) {
        if (world == null) {
            return;
        }
        long now = System.nanoTime();
        for (RemotePlayer remote : remotes.values()) {
            if (remote.pose == null) continue;
            float fraction = remote.motion.progress(now);
            Pose visible = new Pose(remote.motion.value(0, fraction), remote.motion.value(1, fraction),
                remote.motion.value(2, fraction), remote.motion.value(3, fraction), remote.motion.value(4, fraction),
                remote.motion.value(7, fraction), remote.motion.value(8, fraction), remote.motion.value(6, fraction));
            remote.avatar(world).render(visible, visible, 1, remote.name, localClient, camera, remote.deathAt);
        }
        entities.render(world, camera, Game.get(localClient, "f_48619021"));
    }

    private static final class RemotePlayer {
        final String name;
        final EntityReplicas.Motion motion = new EntityReplicas.Motion(EntityKind.PIG);
        Pose pose;
        long deathAt;
        StackData[] armor;
        Avatar avatar;

        RemotePlayer(String name) {
            this.name = name;
        }

        void update(Pose next, long now) {
            pose = next;
            motion.update(new float[] {next.x, next.y, next.z, next.yaw, next.pitch, 0,
                next.bodyYaw, next.stride, next.phase}, now);
        }

        Avatar avatar(Object world) {
            if (avatar == null) {
                avatar = new Avatar(world, localClient, name);
                avatar.armor(armor);
            }
            return avatar;
        }

        void releaseAvatar() {
            if (avatar != null) avatar.releaseSkin();
        }
    }

    private static void sendPosition(Object player) {
        if (respawnPending || Game.integer(player, "f_05442563") <= 0) return;
        Pose pose = Game.readPlayer(player);
        if (!pose.isFinite()) return;
        Object box = Game.get(player, "f_00583773");
        float[] bounds = new float[BOUNDS.length];
        for (int i = 0; i < bounds.length; i++) {
            bounds[i] = Game.decimal(box, BOUNDS[i]);
            if (!Float.isFinite(bounds[i])) return;
        }
        float x = Game.decimal(player, "f_24826402");
        float y = Game.decimal(player, "f_35148123");
        float z = Game.decimal(player, "f_21201587");
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) return;
        send(POSITION, out -> {
            pose.write(out);
            for (float bound : bounds) out.writeFloat(bound);
            out.writeFloat(x);
            out.writeFloat(y);
            out.writeFloat(z);
        });
    }

    static void send(int type, Packet packet) {
        if (world != null && !joined && type != JOIN_READY) return;
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buffer);
            out.writeByte(type);
            packet.write(out);
            peer.send(buffer.toByteArray());
        } catch (IOException exception) {
            throw new IllegalStateException("Encoding packet", exception);
        }
    }

    interface Packet {
        void write(DataOutputStream out) throws IOException;
    }
}
