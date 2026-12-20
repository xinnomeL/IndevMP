package coop;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Invokes the original world simulation and maps it onto the shared wire format. */
final class IndevWorld implements ServerWorld {
    private static final int SAVE_MAGIC = BuildProfile.CURRENT.saveMagic;
    private static final Class<?>[] NONE = {};
    private static final Class<?>[] EDIT_SIGNATURE = {int.class, int.class, int.class, int.class};
    private static final String[] NATIVE_ENTITIES = {
        "net.minecraft.a.c.c.b", "net.minecraft.a.c.b.c", "net.minecraft.a.c.b.b", "net.minecraft.a.c.a.f",
        "net.minecraft.a.c.a.c", "net.minecraft.a.c.a.b", "net.minecraft.a.c.a.d", "net.minecraft.a.c.a.a",
        "net.minecraft.a.c.c.a", "net.minecraft.a.c.d.a", "net.minecraft.a.c.a"
    };

    private final NativeIndev game;
    private final Path save;
    private final Object world, idlePlayer;
    private final boolean pvp, spawnMonsters;
    private final Map<String, Object> players = new HashMap<>();
    private final Map<String, StackData[]> storedPlayers = new HashMap<>();
    private final Map<String, Pose> locations = new HashMap<>();
    private final Map<String, StackData[]> worn = new HashMap<>();
    private final Map<String, Integer> health = new HashMap<>();
    private final Map<Object, FallState> falls = new IdentityHashMap<>();
    private final Map<String, SavedExposure> savedExposure = new HashMap<>();
    private final Object spawner;
    private final java.util.Set<Object> playerBodies = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final java.util.List<Object> livingPlayers = new java.util.ArrayList<>();
    private final Map<String, IndevMenu> menus = new HashMap<>();
    private final Map<String, java.util.List<StackData>> recovery = new HashMap<>();
    private final Map<String, Integer> kinds = new HashMap<>();
    private final IdentityHashMap<Object, Integer> entityIds = new IdentityHashMap<>();
    private int nextEntityId = 1;
    private final java.util.List<byte[]> sounds = new java.util.ArrayList<>();
    private final java.util.List<Object[]> explosionParticles = new java.util.ArrayList<>();

    IndevWorld(NativeIndev game, Path save) throws IOException {
        this(game, save, null);
    }

    IndevWorld(NativeIndev game, Path save, Object initialWorld) throws IOException {
        this(game, save, initialWorld, 2, true, true);
    }

    IndevWorld(NativeIndev game, Path save, Object initialWorld, int difficulty, boolean pvp, boolean spawnMonsters)
            throws IOException {
        this(game, save, Files.exists(save) ? save : null, initialWorld, difficulty, pvp, spawnMonsters);
    }

    IndevWorld(NativeIndev game, Path save, Path source, Object initialWorld, int difficulty, boolean pvp,
               boolean spawnMonsters) throws IOException {
        this.game = game;
        this.save = save.toAbsolutePath();
        this.pvp = pvp;
        this.spawnMonsters = spawnMonsters;
        for (int kind = 0; kind < NATIVE_ENTITIES.length; kind++) {
            kinds.put(NATIVE_ENTITIES[kind], kind);
        }
        if (BuildProfile.CURRENT.usesFebruary01Engine()) {
            kinds.put("net.minecraft.a.c.e", EntityKind.HUMANOID.ordinal());
        }
        world = source == null ? (initialWorld == null ? game.generate() : initialWorld) : load(source);
        if (world == null || blocks().length > Wire.MAX_VOLUME) throw new IOException("Unsupported native level");
        idlePlayer = game.newPlayer(world);
        if (source == null && BuildProfile.CURRENT.hasControllerStarterHouse()) game.buildStarterHouse(world, idlePlayer);
        spawner = game.create("net.minecraft.a.a.b", new Class<?>[] {game.worldType}, world);
        if (!BuildProfile.CURRENT.usesFebruary02Engine()) game.put(world, "E", difficulty);
        if (!spawnMonsters) {
            java.util.List<Object> entities = game.entities(world);
            for (int i = entities.size() - 1; i >= 0; i--) {
                Object entity = entities.get(i);
                if (hostile(entity)) game.call(world, "b", new Class<?>[] {game.entityType}, entity);
            }
        }
        game.put(world, "y", idlePlayer);
        if (BuildProfile.CURRENT.hasCreativePicker()) game.put(world, "z", false);
        if (BuildProfile.CURRENT.hasAppletGenerator()) return;
        Class<?> listenerType = game.type("net.minecraft.a.a.d");
        Object listener = java.lang.reflect.Proxy.newProxyInstance(listenerType.getClassLoader(),
            new Class<?>[] {listenerType}, (proxy, method, arguments) -> {
                // The original world listener's five-value overload is sound, not particles.
                if (arguments != null && arguments.length == 6 && arguments[0] instanceof String
                        && !"random.pop".equals(arguments[0])
                        && sounds.size() < 128) {
                    sounds.add(DedicatedServer.frame(Wire.SOUND, out -> {
                        out.writeUTF((String) arguments[0]);
                        for (int i = 1; i < arguments.length; i++) out.writeFloat((Float) arguments[i]);
                    }));
                } else if (arguments != null && arguments.length == 7 && "explode".equals(arguments[0])
                        && explosionParticles.size() < 256) {
                    explosionParticles.add(arguments);
                }
                return null;
            });
        game.call(world, "a", new Class<?>[] {listenerType}, listener);
    }

    public java.util.List<byte[]> drainSounds() {
        java.util.List<byte[]> ready = new java.util.ArrayList<>(sounds);
        sounds.clear();
        return ready;
    }

    public byte[] drainExplosionParticles() throws IOException {
        if (explosionParticles.isEmpty()) return null;
        byte[] frame = DedicatedServer.frame(Wire.EXPLOSION_PARTICLE, out -> {
            out.writeShort(explosionParticles.size());
            for (Object[] particle : explosionParticles) {
                for (int i = 1; i < particle.length; i++) out.writeFloat((Float) particle[i]);
            }
        });
        explosionParticles.clear();
        return frame;
    }

    public void playerVelocity(Object player, float x, float y, float z) {
        game.put(player, "k", x);
        game.put(player, "l", y);
        game.put(player, "m", z);
    }

    public void writeHurt(Object player, DataOutputStream out) throws IOException {
        out.writeByte(Math.max(0, game.integer(player, "Y")));
        out.writeFloat(game.decimal(player, "aa"));
        out.writeFloat(game.decimal(player, "k"));
        out.writeFloat(game.decimal(player, "l"));
        out.writeFloat(game.decimal(player, "m"));
    }

    public synchronized Object join(String name) {
        Object player = game.newPlayer(world);
        if (BuildProfile.CURRENT.hasControllerStarterHouse() && !locations.containsKey(name)) {
            game.call(player, "j", NONE);
            locations.put(name, playerPose(player));
        }
        StackData[] saved = storedPlayers.remove(name);
        if (saved != null && !BuildProfile.CURRENT.hasCreativePicker()) {
            Object[] inventory = game.slots(player);
            for (int slot = 0; slot < saved.length; slot++) {
                StackData item = saved[slot];
                if (item != null) {
                    inventory[slot] = game.stack(item.id, item.count, item.metadata);
                }
            }
        } else if (BuildProfile.CURRENT.usesIndexedInventory() && !BuildProfile.CURRENT.hasCreativePicker()) {
            Object[] slots = game.slots(player);
            // The original survival controller stocks tools, blocks and food on a fresh start.
            if (BuildProfile.CURRENT.usesPrototypeStacks()) {
                if (!BuildProfile.CURRENT.hasAppletGenerator()) slots[6] = game.stack(50, 99, 0);
                slots[7] = game.stack(46, 99, 0);
                slots[8] = game.stack(47, 99, 0);
                for (int i = 0; i < 20; i++) slots[i + 9] = game.stack(256 + i % 5 + i / 5 * 16, 1, 0);
            } else {
                stockJanuary10Inventory(slots);
            }
        } else if (BuildProfile.CURRENT == BuildProfile.JANUARY_30) {
            game.slots(player)[8] = game.stack(259, 1, 0);
        }
        players.put(name, player);
        StackData[] armor = worn.remove(name);
        if (armor != null && !BuildProfile.CURRENT.hasCreativePicker()) {
            Object[] gear = game.gearInventory(player);
            for (int slot = 0; slot < armor.length; slot++) gear[game.gearIndex(slot)] = game.nativeStack(armor[slot]);
        }
        game.put(player, "W", health.getOrDefault(name, 20));
        SavedExposure exposure = savedExposure.remove(name);
        if (exposure != null) {
            if (BuildProfile.CURRENT.hasAppletGenerator()) game.put(player, "indevmp$f_13777307", exposure.air);
            else if (!BuildProfile.CURRENT.usesPrototypeStacks()) game.put(player, "M", exposure.air);
            if (!BuildProfile.CURRENT.usesPrototypeStacks()) game.put(player, "J", exposure.fire);
            FallState fall = new FallState(Float.NaN);
            fall.distance = exposure.fallDistance;
            falls.put(player, fall);
        }
        returnItems(player, recovery.remove(name));
        game.put(world, "y", player);
        return player;
    }

    private void stockJanuary10Inventory(Object[] slots) {
        int[] tools = {256, 257, 258, 259};
        int[] supplies = {36, 20, 50, 46, 47, 260};
        for (int i = 0; i < tools.length; i++) slots[i] = game.stack(tools[i], 1, 0);
        for (int i = 0; i < supplies.length; i++) slots[tools.length + i] = game.stack(supplies[i], 99, 0);
    }

    public synchronized void leave(String name) {
        closeMenu(name);
        Object player = players.remove(name);
        if (player != null) {
            savedExposure.put(name, exposure(player));
            falls.remove(player);
            storedPlayers.put(name, inventory(player));
            worn.put(name, armor(player));
            health.put(name, hitPoints(player));
            removePlayerBody(player);
            game.put(player, "W", 0);
        }
        game.put(world, "y", players.values().stream().findFirst().orElse(idlePlayer));
    }

    static final class PlayerItems {
        final StackData[] inventory, armor;
        final java.util.List<StackData> pending;
        final int health;
        final int arrows, score;

        PlayerItems(StackData[] inventory, StackData[] armor, java.util.List<StackData> pending, int health) {
            this(inventory, armor, pending, health, -1, 0);
        }

        PlayerItems(StackData[] inventory, StackData[] armor, java.util.List<StackData> pending, int health,
                    int arrows, int score) {
            this.inventory = inventory;
            this.armor = armor;
            this.pending = pending;
            this.health = health;
            this.arrows = arrows;
            this.score = score;
        }
    }

    public synchronized PlayerItems playerItems(String name) {
        Object player = players.get(name);
        IndevMenu menu = menus.get(name);
        return player == null
            ? new PlayerItems(storedPlayers.get(name), worn.get(name), recovery.get(name), health.getOrDefault(name, 20))
            : new PlayerItems(inventory(player), armor(player), menu == null ? null : menu.held(), hitPoints(player));
    }

    public synchronized void storePlayerItems(String name, PlayerItems items) {
        if (items.inventory == null) {
            storedPlayers.remove(name);
            worn.remove(name);
            health.remove(name);
        } else {
            storedPlayers.put(name, items.inventory);
            worn.put(name, items.armor == null ? new StackData[4] : items.armor);
            health.put(name, items.health);
        }
        if (items.pending == null || items.pending.isEmpty()) recovery.remove(name);
        else recovery.put(name, items.pending);
    }

    public synchronized IndevMenu openMenu(String name, int token, boolean personal, int x, int y, int z, Pose pose) {
        closeMenu(name);
        if (!personal && (editableIndex(x, y, z) < 0 || pose == null
                || pose.distanceSquared(x + .5f, y + .5f, z + .5f) > 64)) return null;
        IndevMenu menu = IndevMenu.open(game, world, players.get(name), token, personal, x, y, z);
        if (menu != null) menus.put(name, menu);
        return menu;
    }

    public synchronized IndevMenu menu(String name, Pose pose) {
        IndevMenu current = menus.get(name);
        if (current != null && !current.usable(pose)) {
            closeMenu(name);
            return null;
        }
        return current;
    }

    public synchronized void closeMenu(String name) {
        IndevMenu menu = menus.remove(name);
        if (menu != null) returnItems(players.get(name), menu.held());
    }

    private void returnItems(Object player, java.util.List<StackData> items) {
        if (items == null) return;
        for (StackData value : items) {
            Object stack = game.nativeStack(value);
            Object inventory = game.inventory(player);
            boolean added = (Boolean) game.call(inventory, "a", new Class<?>[] {game.stackType}, stack);
            if (!added && game.integer(stack, "a") > 0) {
                game.drop(player, stack);
            }
        }
    }

    public byte[] snapshot() throws IOException {
        return DedicatedServer.frame(Wire.SNAPSHOT, data -> {
            writeTerrain(data);
        });
    }

    private void writeTerrain(DataOutputStream data) throws IOException {
        data.writeInt(game.integer(world, "a"));
        data.writeInt(game.integer(world, "c"));
        data.writeInt(game.integer(world, "b"));
        for (String field : NativeIndev.ENVIRONMENT) {
            if (!BuildProfile.CURRENT.hasDaylightCycle()) {
                if (BuildProfile.CURRENT.usesPrototypeStacks()
                        && (field.equals("m") || field.equals("t") || field.equals("u") || field.equals("A"))) {
                    data.writeInt(0);
                    continue;
                }
                if (field.equals("A")) {
                    data.writeInt(Float.floatToIntBits(game.decimal(world, "indevmp$f_49392765")));
                    continue;
                }
                if (field.equals("B") || field.equals("D")) {
                    data.writeInt(0);
                    continue;
                }
            }
            data.writeInt(game.integer(world, field));
        }
        data.writeFloat(game.decimal(world, "l"));
        data.write(blocks());
        data.write((byte[]) game.get(world, "e"));
    }

    private Object loadEarlyTerrain(DataInputStream input, BuildProfile source) throws IOException {
        int x = input.readInt(), y = input.readInt(), z = input.readInt();
        long volume = (long) x * y * z;
        if (x <= 0 || y <= 0 || z <= 0 || volume > Wire.MAX_VOLUME) throw new IOException("Invalid world size");
        int[] settings = new int[NativeIndev.ENVIRONMENT.length];
        for (int i = 0; i < settings.length; i++) settings[i] = input.readInt();
        float yaw = input.readFloat();
        byte[] blocks = new byte[(int) volume];
        input.readFully(blocks);
        byte[] metadata = new byte[blocks.length];
        input.readFully(metadata);
        return loadTerrain(x, y, z, settings, yaw, blocks, metadata, source);
    }

    private Object loadTerrain(int x, int y, int z, int[] settings, float yaw, byte[] blocks, byte[] metadata,
                               BuildProfile source) {
        Object[] registry = (Object[]) game.getStatic(game.blockType, "c");
        for (byte block : blocks) {
            int id = block & 255;
            if (id != 0 && (id >= registry.length || registry[id] == null)) {
                throw new IllegalArgumentException("Block ID " + id + " is unavailable in " + BuildProfile.CURRENT.id);
            }
        }
        Object level = game.create(game.worldType.getName(), NONE);
        BuildProfile target = BuildProfile.CURRENT;
        if (!target.usesIndexedInventory()) {
            game.put(level, "f", "world");
            game.put(level, "g", "IndevMP");
            game.put(level, "h", System.currentTimeMillis());
        }
        if (source.usesPrototypeStacks() && !target.usesPrototypeStacks()) {
            settings[3] = 9;
            settings[5] = settings[4];
            settings[6] = settings[7];
            settings[10] = Float.floatToIntBits(1f);
        }
        applyEarlyTerrainSettings(level, settings);
        if (target.usesFebruary02Engine()) {
            game.call(level, "a", new Class<?>[] {int.class, int.class, int.class, byte[].class}, x, y, z, blocks.clone());
        } else {
            game.call(level, "a", new Class<?>[] {int.class, int.class, int.class, byte[].class, byte[].class},
                x, y, z, blocks.clone(), metadata.clone());
        }
        System.arraycopy(blocks, 0, game.get(level, "d"), 0, blocks.length);
        System.arraycopy(metadata, 0, game.get(level, "e"), 0, metadata.length);
        applyEarlyTerrainSettings(level, settings);
        game.put(level, "l", yaw);
        return level;
    }

    private void applyEarlyTerrainSettings(Object level, int[] settings) {
        BuildProfile target = BuildProfile.CURRENT;
        for (int i = 0; i < 10; i++) {
            if (target.usesPrototypeStacks() && (i == 3 || i == 5 || i == 6)) continue;
            game.put(level, NativeIndev.ENVIRONMENT[i], settings[i]);
        }
        if (target.hasDaylightCycle()) {
            game.put(level, "A", 15);
            game.put(level, "B", 15);
        } else if (!target.usesPrototypeStacks()) {
            game.put(level, "indevmp$f_49392765", Float.intBitsToFloat(settings[10]));
        }
    }

    public byte[] blocks() {
        return (byte[]) game.get(world, "d");
    }

    public byte[] blockData() {
        return (byte[]) game.get(world, "e");
    }

    private StackData stack(Object item) {
        return item == null || game.integer(item, "a") <= 0 ? null
            : game.stackData(item);
    }

    public StackData[] inventory(Object player) {
        if (BuildProfile.CURRENT.hasCreativePicker()) return new StackData[StackData.SLOTS];
        Object[] slots = game.slots(player);
        StackData[] result = new StackData[StackData.SLOTS];
        for (int slot = 0; slot < result.length; slot++) {
            result[slot] = stack(slots[slot]);
        }
        return result;
    }

    public void position(Object player, Pose pose) {
        position(player, pose, null);
    }

    public synchronized void position(Object player, Pose pose, float[] bounds) {
        removePlayerBody(player);
        float feet = pose.y - game.decimal(player, "v");
        float nativeY = BuildProfile.CURRENT.usesFebruary02Engine() ? pose.y : feet;
        if (BuildProfile.CURRENT.hasAppletGenerator()) {
            game.call(player, "b", new Class<?>[] {float.class, float.class, float.class}, pose.x, nativeY, pose.z);
            game.put(player, "n", pose.yaw);
            game.put(player, "o", pose.pitch);
        } else {
            game.call(player, "b", new Class<?>[] {float.class, float.class, float.class, float.class, float.class},
                pose.x, nativeY, pose.z, pose.yaw, pose.pitch);
        }
        if (bounds == null) {
            float half = game.decimal(player, "w") / 2;
            bounds = new float[] {pose.x - half, feet, pose.z - half,
                pose.x + half, feet + game.decimal(player, "x"), pose.z + half};
        }
        Object box = box(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        game.put(player, "r", box);
        if (hitPoints(player) > 0) {
            game.call(world, "a", new Class<?>[] {game.entityType}, player);
            playerBodies.add(player);
        }
    }

    private void removePlayerBody(Object player) {
        if (playerBodies.remove(player)) game.call(world, "b", new Class<?>[] {game.entityType}, player);
    }

    public synchronized void remember(String name, Pose pose) {
        locations.put(name, pose);
    }

    public synchronized Pose location(String name) {
        return locations.get(name);
    }

    public synchronized void tick() {
        if (players.isEmpty()) {
            return;
        }
        livingPlayers.clear();
        for (Object player : players.values()) {
            if (hitPoints(player) > 0 && playerBodies.contains(player)) livingPlayers.add(player);
        }
        game.put(world, "y", livingPlayers.isEmpty() ? idlePlayer : livingPlayers.get(0));
        spawnNativeMobs();
        NativeTickBridge.run(this, () -> game.call(world, "c", NONE));
        game.call(world, "f", NONE);
        if (BuildProfile.CURRENT.hasDaylightCycle()) game.call(world, "d", NONE);
    }

    private boolean hostile(Object entity) {
        if (!BuildProfile.CURRENT.usesFebruary02Engine()) return game.type("net.minecraft.a.c.a.e").isInstance(entity);
        String name = entity.getClass().getName();
        return name.equals("net.minecraft.a.c.a.b") || name.equals("net.minecraft.a.c.a.c")
            || name.equals("net.minecraft.a.c.a.d") || name.equals("net.minecraft.a.c.a.f");
    }

    private void spawnNativeMobs() {
        if (livingPlayers.isEmpty()) return;
        java.util.List<Object> entities = game.entities(world);
        int before = entities.size();
        boolean nativeDifficulty = !BuildProfile.CURRENT.usesFebruary02Engine();
        int difficulty = nativeDifficulty ? game.integer(world, "E") : 0;
        if (!spawnMonsters && nativeDifficulty) game.put(world, "E", 0);
        try {
            game.call(spawner, "a", NONE);
        } finally {
            if (!spawnMonsters && nativeDifficulty) game.put(world, "E", difficulty);
        }
        for (int i = entities.size() - 1; i >= before; i--) {
            Object mob = entities.get(i);
            if (!spawnMonsters && !nativeDifficulty && hostile(mob)) {
                game.call(world, "b", new Class<?>[] {game.entityType}, mob);
                continue;
            }
            int exclusion = nativeDifficulty ? 32 : 16;
            for (Object player : livingPlayers) {
                if (distanceSquared(mob, player) >= exclusion * exclusion) continue;
                game.call(world, "b", new Class<?>[] {game.entityType}, mob);
                break;
            }
        }
    }

    void tickNativeEntity(Object entity) {
        if (BuildProfile.CURRENT.hasCreativePicker() && game.playerType.isInstance(entity) && !playerBodies.contains(entity)) return;
        if (playerBodies.contains(entity)) {
            if (hitPoints(entity) > 0) {
                game.put(world, "y", entity);
                game.call(entity, "b_", NONE);
            }
            return;
        }
        Object nearest = idlePlayer;
        float best = Float.POSITIVE_INFINITY;
        for (Object player : livingPlayers) {
            if (hitPoints(player) == 0) continue;
            float distance = distanceSquared(entity, player);
            if (distance < best) {
                nearest = player;
                best = distance;
            }
        }
        game.put(world, "y", nearest);
        game.call(entity, "b_", NONE);
    }

    void finishLivingTick(Object entity) {
        if (!playerBodies.contains(entity)) {
            game.call(entity, "f", NONE);
            return;
        }
        // The native tick up to this point has handled breath, lava, burning and hurt immunity.
        if (hitPoints(entity) == 0) return;
        if (!BuildProfile.CURRENT.usesFebruary02Engine() && game.integer(world, "E") == 0 && hitPoints(entity) < 20 && game.integer(entity, "H") % 20 == 0) {
            game.call(entity, "b", new Class<?>[] {int.class}, 1);
        }
        Object bounds = game.get(entity, "r");
        float eye = game.decimal(entity, "i");
        float feet = game.decimal(bounds, "b");
        FallState fall = falls.computeIfAbsent(entity, ignored -> new FallState(feet));
        float descent = Float.isNaN(fall.feet) ? 0f : fall.feet - feet;
        fall.feet = feet;
        if ((Boolean) game.call(entity, "l", NONE)) {
            fall.distance = 0;
        } else if (descent > 0 || fall.distance > 0) {
            if (supported(bounds)) {
                game.land(entity, fall.distance);
                fall.distance = 0;
            } else if (descent > 0) {
                fall.distance += descent;
            }
        }
        if (hitPoints(entity) == 0) return;
        // The zero-motion collision step handles contact fire, lava contact and water extinguishing.
        game.call(entity, "d", new Class<?>[] {float.class, float.class, float.class}, 0f, 0f, 0f);
        if (hitPoints(entity) == 0) return;
        game.put(entity, "i", eye);
        // 20100223 has no native inside-block damage. Use its collision boxes and damage immunity.
        float x = game.decimal(entity, "h"), z = game.decimal(entity, "j");
        Object head = box(x - .1f, eye, z - .1f, x + .1f, eye + .12f, z + .1f);
        if (!collisions(head).isEmpty()) {
            game.call(entity, "a", new Class<?>[] {game.entityType, int.class}, null, 1);
        }
    }

    private boolean supported(Object bounds) {
        float probe = -.0625f;
        Class<?>[] delta = {float.class, float.class, float.class};
        Object swept = game.call(bounds, "a", delta, 0f, probe, 0f);
        Class<?>[] vertical = {bounds.getClass(), float.class};
        for (Object collision : collisions(swept)) {
            if ((Float) game.call(collision, "b", vertical, bounds, probe) > probe) return true;
        }
        return false;
    }

    private java.util.List<?> collisions(Object box) {
        return (java.util.List<?>) game.call(world, "a", new Class<?>[] {box.getClass()}, box);
    }

    private Object box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        Class<?> f = float.class;
        return game.create("net.minecraft.a.d.b", new Class<?>[] {f, f, f, f, f, f},
            minX, minY, minZ, maxX, maxY, maxZ);
    }

    private float distanceSquared(Object first, Object second) {
        if (!BuildProfile.CURRENT.usesFebruary02Engine()) {
            return (Float) game.call(first, "b", new Class<?>[] {game.entityType}, second);
        }
        float dx = game.decimal(first, "h") - game.decimal(second, "h");
        float dy = game.decimal(first, "i") - game.decimal(second, "i");
        float dz = game.decimal(first, "j") - game.decimal(second, "j");
        return dx * dx + dy * dy + dz * dz;
    }

    public byte[] clock() throws IOException {
        return DedicatedServer.frame(Wire.WORLD_TIME, out -> {
            out.writeShort(game.integer(world, "D"));
            out.writeByte(game.integer(world, "B"));
        });
    }

    public synchronized void useHeldItem(Object player, int slot) {
        if (slot < 0 || slot >= 9 || hitPoints(player) == 0) return;
        Object[] slots = game.slots(player);
        Object stack = slots[slot];
        if (stack == null) return;
        game.put(world, "y", player);
        Object item = game.call(stack, "a", NONE);
        Object result = BuildProfile.CURRENT.usesIndexedInventory()
            ? game.call(item, "a", new Class<?>[] {game.stackType, game.playerType}, stack, player)
            : game.call(item, "a", new Class<?>[] {game.stackType, game.worldType, game.playerType}, stack, world, player);
        if (BuildProfile.CURRENT.usesBooleanItemUse()) result = stack;
        slots[slot] = game.stackData(result) == null ? null : result;
    }

    public synchronized void useItemOnBlock(Object player, int slot, int x, int y, int z, int face) {
        if (slot < 0 || slot >= 9 || face < 0 || face > 5 || editableIndex(x, y, z) < 0 || hitPoints(player) == 0) return;
        Object[] slots = game.slots(player);
        Object stack = slots[slot];
        if (stack == null) return;
        game.put(world, "y", player);
        Object item = game.call(stack, "a", NONE);
        game.call(item, "a", new Class<?>[] {game.stackType, game.worldType, int.class, int.class, int.class, int.class},
            stack, world, x, y, z, face);
        if (game.stackData(stack) == null) slots[slot] = null;
    }

    public synchronized int give(Object player, int id, int count, int metadata) {
        if (BuildProfile.CURRENT.hasCreativePicker()) throw new IllegalArgumentException("Use the creative block picker");
        if (BuildProfile.CURRENT.usesIndexedInventory()) return giveEarly(player, id, count);
        Object[] items = (Object[]) game.getStatic(game.type("net.minecraft.a.b.i"), "b");
        if (id <= 0 || id >= items.length || items[id] == null) throw new IllegalArgumentException("Unknown Indev item ID " + id);
        int stackLimit = (Integer) game.call(items[id], "c", NONE);
        int remaining = count;
        Object stack = game.stack(id, 1, metadata);
        while (remaining > 0) {
            int amount = Math.min(remaining, stackLimit);
            game.put(stack, "a", amount);
            boolean accepted = (Boolean) game.call(game.inventory(player), "a", new Class<?>[] {game.stackType}, stack);
            if (!accepted) return count - remaining + amount - game.integer(stack, "a");
            remaining -= amount;
            stack = game.stack(id, 1, metadata);
        }
        return count;
    }

    private int giveEarly(Object player, int id, int count) {
        Object[] registry = BuildProfile.CURRENT.usesPrototypeStacks()
            ? (Object[]) game.getStatic(game.blockType, "c")
            : (Object[]) game.getStatic(game.type("net.minecraft.a.b.i"), "b");
        boolean placeholder = BuildProfile.CURRENT.usesPrototypeStacks()
            && id >= 256 && id < 309 && (id - 256) % 16 < 5;
        if (!placeholder && (id <= 0 || id >= registry.length || registry[id] == null)) {
            throw new IllegalArgumentException("Unknown Indev item ID " + id);
        }
        Object[] slots = game.slots(player);
        int limit = id < 256 || !BuildProfile.CURRENT.usesPrototypeStacks() && id == 260 ? 99 : 1;
        int left = count;
        for (int slot = 0; slot < StackData.SLOTS && left > 0; slot++) {
            StackData current = game.stackData(slots[slot]);
            if (current != null && current.id != id) continue;
            int existing = current == null ? 0 : current.count;
            int added = Math.min(left, limit - existing);
            if (added <= 0) continue;
            slots[slot] = game.stack(id, existing + added, 0);
            left -= added;
        }
        return count - left;
    }

    public int hitPoints(Object player) {
        return Math.max(0, game.integer(player, "W"));
    }

    private static final class FallState {
        float feet;
        float distance;

        FallState(float feet) {
            this.feet = feet;
        }
    }

    public int air(Object player) {
        if (BuildProfile.CURRENT.hasAppletGenerator()) return game.integer(player, "indevmp$f_13777307");
        return BuildProfile.CURRENT.usesPrototypeStacks() ? 300 : game.integer(player, "M");
    }

    public int fire(Object player) {
        return BuildProfile.CURRENT.usesPrototypeStacks() ? 0 : game.integer(player, "J");
    }

    private SavedExposure exposure(Object player) {
        FallState fall = falls.get(player);
        return new SavedExposure(air(player), fire(player), fall == null ? 0f : fall.distance);
    }

    private static final class SavedExposure {
        static final SavedExposure FRESH = new SavedExposure(300, 0, 0);
        final int air, fire;
        final float fallDistance;

        SavedExposure(int air, int fire, float fallDistance) {
            this.air = air;
            this.fire = fire;
            this.fallDistance = fallDistance;
        }
    }

    public StackData[] armor(Object player) {
        if (BuildProfile.CURRENT.hasCreativePicker()) return new StackData[4];
        Object[] slots = game.gearInventory(player);
        StackData[] result = new StackData[4];
        for (int i = 0; i < result.length; i++) result[i] = game.stackData(slots[game.gearIndex(i)]);
        return result;
    }

    public synchronized void died(String name, Object player) {
        falls.remove(player);
        removePlayerBody(player);
        closeMenu(name);
        if (BuildProfile.CURRENT.hasCreativePicker()) return;
        dropInventory(player, game.slots(player));
        if (BuildProfile.CURRENT.separateArmor) dropInventory(player, game.gearInventory(player));
    }

    private void dropInventory(Object player, Object[] slots) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                game.drop(player, slots[i]);
                slots[i] = null;
            }
        }
    }

    public synchronized Pose respawn(String name, Object player) {
        falls.remove(player);
        game.call(player, "j", NONE);
        if (BuildProfile.CURRENT.hasAppletGenerator()) {
            game.put(player, "indevmp$f_13777307", 300);
        } else if (!BuildProfile.CURRENT.usesPrototypeStacks()) {
            game.put(player, "M", 300);
            game.put(player, "J", 0);
        }
        if (!BuildProfile.CURRENT.usesIndexedInventory()) game.put(player, "L", 20);
        Pose fresh = playerPose(player);
        locations.put(name, fresh);
        return fresh;
    }

    private Pose playerPose(Object player) {
        float eyeY = game.decimal(player, "i");
        if (BuildProfile.CURRENT.usesFebruary02Engine()) {
            eyeY = game.decimal(game.get(player, "r"), "b") + game.decimal(player, "v");
        }
        return new Pose(game.decimal(player, "h"), eyeY, game.decimal(player, "j"),
            game.decimal(player, "n"), game.decimal(player, "o"), 0, 0, 0);
    }

    public synchronized void attack(Object player, Pose eye, int slot) {
        if (slot < 0 || slot >= 9 || hitPoints(player) == 0) return;
        Object target = attackTarget(player, eye);
        if (target == null || !pvp && game.playerType.isInstance(target)) return;
        Object[] slots = BuildProfile.CURRENT.hasCreativePicker() ? null : game.slots(player);
        Object held = slots == null ? null : slots[slot];
        Object item = held == null ? null : game.call(held, "a", NONE);
        int damage = !BuildProfile.CURRENT.hasItemDamage() ? 4
            : item == null ? 1 : (Integer) game.call(item, "a", NONE);
        if (damage <= 0) return;
        game.call(target, "a", new Class<?>[] {game.entityType, int.class}, player, damage);
        if (BuildProfile.CURRENT.hasItemDamage() && item != null && game.type("net.minecraft.a.c.e").isInstance(target)) {
            game.call(item, "a", new Class<?>[] {game.stackType}, held);
            if (game.integer(held, "a") <= 0) slots[slot] = null;
        }
    }

    boolean arrowHit(Object target, Object arrow, int damage) {
        if (!pvp && game.playerType.isInstance(target)) {
            Object shooter = game.get(arrow, "S");
            if (shooter != target && game.playerType.isInstance(shooter)) return false;
        }
        return (Boolean) game.call(target, "a", new Class<?>[] {game.entityType, int.class}, arrow, damage);
    }

    public boolean aimedAtEntity(Object player, Pose eye) {
        return attackTarget(player, eye) != null;
    }

    private Object attackTarget(Object player, Pose eye) {
        if (eye == null) return null;
        double yaw = Math.toRadians(eye.yaw), pitch = Math.toRadians(eye.pitch);
        double horizontal = Math.cos(pitch) * BuildProfile.CURRENT.horizontalLookSign();
        float dx = (float) (-Math.sin(yaw) * horizontal);
        float dy = (float) -Math.sin(pitch);
        float dz = (float) (Math.cos(yaw) * horizontal);
        Class<?> vector = game.type("net.minecraft.a.d.a");
        Class<?>[] floats = {float.class, float.class, float.class};
        float nearest = 4;
        Object start = game.create(vector.getName(), floats, eye.x, eye.y, eye.z);
        Object end = game.create(vector.getName(), floats, eye.x + dx * nearest, eye.y + dy * nearest, eye.z + dz * nearest);
        Object blockHit = game.call(world, "a", new Class<?>[] {vector, vector}, start, end);
        if (blockHit != null) {
            Object hit = game.get(blockHit, "f");
            if (hit != null) {
                nearest = (float) Math.sqrt(eye.distanceSquared(game.decimal(hit, "a"),
                    game.decimal(hit, "b"), game.decimal(hit, "c")));
            }
        }
        java.util.List<Object> candidates = new java.util.ArrayList<>(game.entities(world));
        Class<?> living = game.type("net.minecraft.a.c.e");
        Class<?> painting = BuildProfile.CURRENT.paintings ? game.type("net.minecraft.a.c.a") : null;
        Object found = null;
        for (Object candidate : candidates) {
            if (candidate == player || (Boolean) game.get(candidate, "u")
                    || !(painting != null && painting.isInstance(candidate)
                    || living.isInstance(candidate) && hitPoints(candidate) > 0)) continue;
            Object box = game.get(candidate, "r");
            float distance = rayBox(new float[] {eye.x, eye.y, eye.z}, new float[] {dx, dy, dz},
                new float[] {game.decimal(box, "a") - .1f, game.decimal(box, "b") - .1f, game.decimal(box, "c") - .1f},
                new float[] {game.decimal(box, "d") + .1f, game.decimal(box, "e") + .1f, game.decimal(box, "f") + .1f}, nearest);
            if (distance >= 0 && distance < nearest) {
                nearest = distance;
                found = candidate;
            }
        }
        return found;
    }

    static float rayBox(float[] origin, float[] direction, float[] min, float[] max, float range) {
        float enter = 0, exit = range;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(direction[i]) < .00001f) {
                if (origin[i] < min[i] || origin[i] > max[i]) return -1;
            } else {
                float a = (min[i] - origin[i]) / direction[i], b = (max[i] - origin[i]) / direction[i];
                enter = Math.max(enter, Math.min(a, b));
                exit = Math.min(exit, Math.max(a, b));
                if (exit < enter) return -1;
            }
        }
        return enter;
    }

    static final class Pickup {
        final int id;
        final float x, y, z;
        final StackData item;
        final boolean arrow;

        Pickup(int id, float x, float y, float z, StackData item, boolean arrow) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.z = z;
            this.item = item;
            this.arrow = arrow;
        }
    }

    public synchronized java.util.List<Pickup> collect(Object player, float[] bounds) {
        java.util.List<Pickup> picked = new java.util.ArrayList<>();
        if (bounds == null || BuildProfile.CURRENT.hasCreativePicker()) return picked;
        Class<?> type = game.type("net.minecraft.a.d.b");
        Class<?> f = float.class;
        Object box = game.create(type.getName(), new Class<?>[] {f, f, f, f, f, f},
            bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        Object expanded = game.call(box, "b", new Class<?>[] {f, f, f}, 1f, 0f, 1f);
        java.util.List<?> collisions = (java.util.List<?>) game.call(world, "a",
            new Class<?>[] {game.entityType, type}, player, expanded);
        for (Object entity : collisions) {
            boolean arrow = entity.getClass().getName().equals("net.minecraft.a.c.d.a");
            if ((!arrow && !game.itemType.isInstance(entity)) || (Boolean) game.get(entity, "u")) continue;
            StackData item = arrow ? new StackData(262, 1, 0) : game.stackData(game.get(entity, "a"));
            if (item == null) continue;
            if (BuildProfile.CURRENT.usesIndexedInventory()) {
                Object nativeStack = game.get(entity, "a");
                if (game.integer(entity, "O") != 0
                        || !addEarlyPickup(player, nativeStack)) continue;
                game.put(entity, "u", true);
            } else {
                game.call(entity, "a", new Class<?>[] {game.playerType}, player);
            }
            if ((Boolean) game.get(entity, "u")) {
                int id = entityIds.computeIfAbsent(entity, ignored -> nextEntityId++);
                picked.add(new Pickup(id, game.decimal(entity, "h"), game.decimal(entity, "i"),
                    game.decimal(entity, "j"), item, arrow));
            }
        }
        return picked;
    }

    public int editableIndex(int x, int y, int z) {
        int width = game.integer(world, "a"), height = game.integer(world, "c"), depth = game.integer(world, "b");
        return x > 0 && x < width - 1 && y > 0 && y < height - 1 && z > 0 && z < depth - 1
            ? (y * depth + z) * width + x : -1;
    }

    private boolean addEarlyPickup(Object player, Object stack) {
        Object inventory = game.inventory(player);
        if (!BuildProfile.CURRENT.hasAppletGenerator()) {
            return (Boolean) game.call(inventory, "a", new Class<?>[] {game.stackType}, stack);
        }
        int id = game.stackId(stack);
        int slot = id < 256 ? (Integer) game.call(inventory, "d", new Class<?>[] {int.class}, id) : -1;
        if (slot < 0) slot = (Integer) game.call(inventory, "f", NONE);
        if (slot < 0) return false;
        Object[] slots = game.slots(player);
        if (id >= 256) {
            slots[slot] = stack;
            return true;
        }
        if (slots[slot] == null) slots[slot] = game.stack(id, 0, 0);
        int count = game.integer(slots[slot], "a");
        if (count >= 99) return false;
        game.put(slots[slot], "a", count + 1);
        game.put(slots[slot], "b", 5);
        return true;
    }

    public synchronized void edit(Object player, int x, int y, int z, int index, int expected, int block, int slot, int face) throws IOException {
        game.put(world, "y", player);
        int current = blocks()[index] & 255;
        if (current != expected || current == block || current == 7 || slot < 0 || slot >= 9
                || block < 0 || block > 127 || face < -1 || face > 5) {
            return;
        }
        Object[] registry = (Object[]) game.getStatic(game.blockType, "c");
        if (BuildProfile.CURRENT.hasCreativePicker()) {
            Object target = registry[block];
            java.util.List<?> choices = (java.util.List<?>) game.getStatic(game.type("net.minecraft.client.l"), "a");
            if (block == 0 || face >= 0 && choices.contains(target)) {
                if ((Boolean) game.call(world, "b", EDIT_SIGNATURE, x, y, z, block) && block != 0) {
                    game.call(target, "a", new Class<?>[] {game.worldType, int.class, int.class, int.class}, world, x, y, z);
                }
            }
            return;
        }
        Object[] slots = game.slots(player);
        Object selected = slots[slot];
        game.put(game.inventory(player), "c", slot);
        if (block == 0) {
            Object broken = registry[current];
            if (broken == null || current >= 8 && current <= 11) {
                return;
            }
            int metadata = BuildProfile.CURRENT.usesFebruary02Engine() ? 0
                : (Byte) game.call(world, "e", new Class<?>[] {int.class, int.class, int.class}, x, y, z);
            if ((Boolean) game.call(world, "b", EDIT_SIGNATURE, x, y, z, 0)) {
                playBlockSound(broken, x, y, z);
                if (BuildProfile.CURRENT.usesFebruary02Engine()) {
                    Class<?>[] point = {game.worldType, int.class, int.class, int.class};
                    game.call(broken, "indevmp$m_70317915", point, world, x, y, z);
                    game.call(broken, BuildProfile.CURRENT.hasAppletGenerator() ? "g" : "e", point, world, x, y, z);
                } else {
                    game.call(broken, "c", new Class<?>[] {game.worldType, int.class, int.class, int.class, int.class},
                        world, x, y, z, metadata);
                    if (!BuildProfile.CURRENT.toolGatedDrops
                            || (Boolean) game.call(player, "a", new Class<?>[] {game.blockType}, broken)) {
                        game.call(broken, "f", new Class<?>[] {game.worldType, int.class, int.class, int.class, int.class},
                            world, x, y, z, metadata);
                    }
                }
                if (BuildProfile.CURRENT.hasItemDamage() && selected != null) {
                    Object heldItem = game.call(selected, "a", NONE);
                    game.call(heldItem, "b", new Class<?>[] {game.stackType}, selected);
                    if (game.integer(selected, "a") == 0) {
                        slots[slot] = null;
                    }
                }
            }
        } else if (face >= 0 && selected != null && registry[block] != null
                && game.stackId(selected) == block) {
            if (BuildProfile.CURRENT.usesPrototypeStacks()) {
                if (!((Boolean) game.call(world, "b", EDIT_SIGNATURE, x, y, z, block))) return;
                String placed = BuildProfile.CURRENT.hasAppletGenerator() ? "a" : "indevmp$m_54926959";
                game.call(registry[block], placed, new Class<?>[] {game.worldType, int.class, int.class, int.class}, world, x, y, z);
                playBlockSound(registry[block], x, y, z);
                int count = game.integer(selected, "a") - 1;
                game.put(selected, "a", count);
                if (count == 0) slots[slot] = null;
                return;
            }
            int[] dx = {0, 0, 0, 0, -1, 1}, dy = {-1, 1, 0, 0, 0, 0}, dz = {0, 0, -1, 1, 0, 0};
            Object item = game.call(selected, "a", NONE);
            game.call(item, "a", new Class<?>[] {game.stackType, game.worldType, int.class, int.class, int.class, int.class},
                selected, world, x - dx[face], y - dy[face], z - dz[face], face);
            if (game.integer(selected, "a") == 0) {
                slots[slot] = null;
            }
        }
    }

    private void playBlockSound(Object block, int x, int y, int z) throws IOException {
        if (BuildProfile.CURRENT.hasAppletGenerator()) return;
        Object step = game.get(block, "aA");
        String sound = BuildProfile.CURRENT.usesEarlyFebruaryEngine()
            ? "step." + game.get(step, "c") : (String) game.call(step, "a", NONE);
        float volume = (game.decimal(step, "a") + 1) / 2;
        float pitch = game.decimal(step, "b") * .8f;
        if (BuildProfile.CURRENT.usesPrototypeStacks()) {
            if (sounds.size() < 128) {
                sounds.add(DedicatedServer.frame(Wire.SOUND, out -> {
                    out.writeUTF(sound);
                    out.writeFloat(x + .5f);
                    out.writeFloat(y + .5f);
                    out.writeFloat(z + .5f);
                    out.writeFloat(volume);
                    out.writeFloat(pitch);
                }));
            }
        } else {
            game.call(world, "a", new Class<?>[] {float.class, float.class, float.class, String.class, float.class, float.class},
                x + .5f, y + .5f, z + .5f, sound, volume, pitch);
        }
    }

    public synchronized void drop(Object player, int slot) {
        if (BuildProfile.CURRENT.hasCreativePicker() || slot < 0 || slot >= 9) {
            return;
        }
        Object[] slots = game.slots(player);
        Object item = slots[slot];
        if (item != null) {
            Object one;
            if (!BuildProfile.CURRENT.hasItemDamage()) {
                one = game.stack(game.stackId(item), 1, 0);
                game.put(item, "a", game.integer(item, "a") - 1);
            } else {
                one = game.call(item, "a", new Class<?>[] {int.class}, 1);
            }
            if (game.integer(item, "a") == 0) {
                slots[slot] = null;
            }
            game.drop(player, one);
        }
    }



    public synchronized void swap(Object player, int from, int to) {
        Object[] slots = game.slots(player);
        if (from >= slots.length || to >= slots.length || from == to) {
            return;
        }
        Object moving = slots[from];
        slots[from] = slots[to];
        slots[to] = moving;
    }

    public byte[] entities() throws IOException {
        return DedicatedServer.frame(Wire.ENTITIES, output -> {
            int count = 0;
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            DataOutputStream entities = new DataOutputStream(buffer);
            java.util.Set<Object> live = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            for (Object entity : game.entities(world)) {
                Integer kind = kinds.get(entity.getClass().getName());
                if (kind == null || (Boolean) game.get(entity, "u") || count == Wire.MAX_ENTITIES) {
                    continue;
                }
                live.add(entity);
                entities.writeInt(entityIds.computeIfAbsent(entity, ignored -> nextEntityId++));
                entities.writeByte(kind);
                entities.writeFloat(game.decimal(entity, "h"));
                entities.writeFloat(game.decimal(entity, "i"));
                entities.writeFloat(game.decimal(entity, "j"));
                entities.writeFloat(game.decimal(entity, "n"));
                entities.writeFloat(game.decimal(entity, "o"));
                EntityKind type = EntityKind.values()[kind];
                int age = game.integer(entity, type == EntityKind.ITEM ? "b" : "H");
                if (type.isMob() && BuildProfile.CURRENT.hasEntityFire()) {
                    age = Math.min(age, Wire.ENTITY_AGE_MASK);
                    if (game.integer(entity, "J") > 0) age |= Wire.ENTITY_BURNING;
                }
                entities.writeInt(age);
                if (type == EntityKind.ITEM) {
                    entities.writeFloat(BuildProfile.CURRENT.usesIndexedInventory() ? 0f : game.decimal(entity, "P"));
                    StackData.write(entities, stack(game.get(entity, "a")));
                } else if (type.isMob()) {
                    entities.writeFloat(game.decimal(entity, "T"));
                    boolean limbSwing = BuildProfile.CURRENT.hasLimbSwing();
                    entities.writeFloat(limbSwing ? game.decimal(entity, "ag") : 0f);
                    entities.writeFloat(limbSwing ? game.decimal(entity, BuildProfile.CURRENT.usesFebruary02Engine() ? "am" : "ah") : 0f);
                    entities.writeByte(game.integer(entity, "Y"));
                    entities.writeByte(game.integer(entity, "ab"));
                    if (type == EntityKind.SHEEP) {
                        entities.writeBoolean(BuildProfile.CURRENT.hasShearing() && (Boolean) game.get(entity, "a"));
                    } else if (type == EntityKind.CREEPER) {
                        boolean swell = !BuildProfile.CURRENT.usesFebruary02Engine();
                        entities.writeByte(swell ? game.integer(entity, "Q") : 0);
                        entities.writeByte(swell ? game.integer(entity, "P") : 0);
                    }
                } else if (type == EntityKind.TNT) {
                    entities.writeInt(game.integer(entity, "a"));
                } else if (type == EntityKind.ARROW) {
                    entities.writeByte(game.integer(entity, "a"));
                } else if (type == EntityKind.PAINTING) {
                    entities.writeByte(game.integer(entity, "a"));
                    entities.writeByte(((Enum<?>) game.get(entity, "b")).ordinal());
                }
                count++;
            }
            entityIds.keySet().retainAll(live);
            output.writeShort(count);
            buffer.writeTo(output);
        });
    }

    private Object load(Path source) throws IOException {
        try (BufferedInputStream input = new BufferedInputStream(Files.newInputStream(source))) {
            input.mark(2);
            int first = input.read(), second = input.read();
            input.reset();
            DataInputStream data = new DataInputStream(input);
            boolean gzip = first == 0x1f && second == 0x8b;
            boolean ruby = gzip && FiniteTerrain.isRubyDung(source);
            boolean classic = gzip && (FiniteTerrain.isClassicVersionOne(source) || FiniteTerrain.isClassicVersionTwo(source));
            if (ruby || classic || (BuildProfile.CURRENT.usesIndexedInventory() && gzip)) {
                FiniteTerrain terrain = FiniteTerrain.read(source);
                if (Files.exists(save) && Files.isSameFile(source, save)) {
                    Path backup = save.resolveSibling(save.getFileName() + ".original");
                    if (!Files.exists(backup)) Files.copy(source, backup);
                }
                int spawnX = terrain.width / 2, spawnZ = terrain.length / 2, spawnY = terrain.height - 1;
                while (spawnY > 0 && terrain.blocks[(spawnY * terrain.length + spawnZ) * terrain.width + spawnX] == 0) spawnY--;
                int[] environment = {spawnX, spawnY + 2, spawnZ, 9, 32, 30, 66,
                    0x99ccff, 0xffffff, 0xffffff, Float.floatToIntBits(1f), 0, 0};
                System.out.println("Importing " + (ruby ? "RubyDung" : classic ? "Classic" : "Indev") + " terrain from " + source);
                byte[] metadata = terrain.metadata == null ? new byte[terrain.blocks.length] : terrain.metadata;
                return loadTerrain(terrain.width, terrain.height, terrain.length, environment, 0, terrain.blocks,
                    metadata, BuildProfile.CURRENT);
            }
            if (BuildProfile.CURRENT.usesIndexedInventory()) {
                BuildProfile format = BuildProfile.earlySaveProfile(data.readInt());
                if (format == null) throw new IOException("Unrecognized Indev DAT world");
                Object level = loadEarlyTerrain(data, format);
                if (format == BuildProfile.CURRENT) {
                    checkSaveVersion(data);
                    readProfiles(data);
                } else if (Files.exists(save) && Files.isSameFile(source, save)) {
                    Path backup = save.resolveSibling(save.getFileName() + ".original");
                    if (!Files.exists(backup)) Files.copy(source, backup);
                }
                return level;
            }
            if (first == 0x1f && second == 0x8b) {
                FiniteTerrain terrain = FiniteTerrain.read(source);
                byte[][] profiles = {null};
                Object level = game.load(data, bytes -> profiles[0] = bytes);
                // Native loading reconstructs the bottom and outer edge even for imported maps.
                // Restore the saved arrays after initialization so converted builds survive intact.
                byte[] nativeBlocks = (byte[]) game.get(level, "d");
                if (nativeBlocks.length != terrain.blocks.length) throw new IOException("Native level dimensions differ");
                System.arraycopy(terrain.blocks, 0, nativeBlocks, 0, nativeBlocks.length);
                if (terrain.metadata != null) {
                    byte[] nativeMetadata = (byte[]) game.get(level, "e");
                    System.arraycopy(terrain.metadata, 0, nativeMetadata, 0, nativeMetadata.length);
                }
                if (profiles[0] != null && profiles[0].length != 0) {
                    try (DataInputStream saved = new DataInputStream(new ByteArrayInputStream(profiles[0]))) {
                        int magic = saved.readInt();
                        if (magic == SAVE_MAGIC) {
                            readProfiles(saved);
                        } else if (BuildProfile.isWrappedIndevSave(magic)) {
                            if (Files.exists(save) && Files.isSameFile(source, save)) {
                                Path backup = save.resolveSibling(save.getFileName() + ".original");
                                if (!Files.exists(backup)) Files.copy(source, backup);
                            }
                            System.out.println("Imported world terrain from another Indev build. Player records remain in the original save.");
                        } else {
                            throw new IOException("Unrecognized multiplayer player data in " + source);
                        }
                    }
                }
                return level;
            }
            data.mark(4);
            BuildProfile early = BuildProfile.earlySaveProfile(data.readInt());
            data.reset();
            if (early != null) {
                data.readInt();
                Object converted = loadEarlyTerrain(data, early);
                // Early item IDs and 99-count stacks do not have a lossless current inventory representation.
                System.out.println("Converted terrain from " + early.id + " to " + BuildProfile.CURRENT.id
                    + ". Early player records remain in " + source);
                return converted;
            }
            checkSaveVersion(data);
            int size = data.readInt();
            if (size <= 0 || size > Wire.MAX_VOLUME * 2) throw new IOException("Invalid native level length");
            byte[] bytes = new byte[size];
            data.readFully(bytes);
            Object level = game.load(new ByteArrayInputStream(bytes));
            readProfiles(data);
            return level;
        } catch (RuntimeException exception) {
            throw new IOException("Cannot load " + source + ": " + exception.getMessage(), exception);
        }
    }

    private static void checkSaveVersion(DataInputStream data) throws IOException {
        if (data.readInt() != SAVE_MAGIC) {
            throw new IOException("World file belongs to another release. Use a new save filename.");
        }
    }

    private void readProfiles(DataInputStream data) throws IOException {
        int count = data.readUnsignedShort();
        for (int i = 0; i < count; i++) {
            storedPlayers.put(data.readUTF(), StackData.readInventory(data));
        }
        if (data.available() != 0) {
            int pendingPlayers = data.readUnsignedShort();
            for (int i = 0; i < pendingPlayers; i++) {
                String name = data.readUTF();
                java.util.List<StackData> items = new java.util.ArrayList<>();
                int sizeOfList = data.readUnsignedByte();
                for (int slot = 0; slot < sizeOfList; slot++) {
                    StackData item = StackData.read(data);
                    if (item != null) items.add(item);
                }
                recovery.put(name, items);
            }
        }
        if (data.available() != 0) {
            int locatedPlayers = data.readUnsignedShort();
            for (int i = 0; i < locatedPlayers; i++) {
                locations.put(data.readUTF(), Pose.read(data));
            }
        }
        if (data.available() != 0) {
            int profiles = data.readUnsignedShort();
            for (int i = 0; i < profiles; i++) {
                String name = data.readUTF();
                health.put(name, data.readUnsignedByte());
                StackData[] armor = new StackData[4];
                for (int slot = 0; slot < armor.length; slot++) armor[slot] = StackData.read(data);
                worn.put(name, armor);
            }
        }
        if (data.available() != 0) {
            int countWithExposure = data.readUnsignedShort();
            for (int i = 0; i < countWithExposure; i++) {
                String name = data.readUTF();
                savedExposure.put(name, new SavedExposure(data.readShort(), data.readShort(), data.readFloat()));
            }
        }
    }

    private void writeProfiles(DataOutputStream output) throws IOException {
        Map<String, StackData[]> allPlayers = new HashMap<>(storedPlayers);
        players.forEach((name, player) -> allPlayers.put(name, inventory(player)));
        if (allPlayers.size() > 65535) throw new IOException("Too many saved player profiles");
        output.writeInt(SAVE_MAGIC);
        output.writeShort(allPlayers.size());
        for (Map.Entry<String, StackData[]> player : allPlayers.entrySet()) {
            output.writeUTF(player.getKey());
            for (StackData item : player.getValue()) {
                StackData.write(output, item);
            }
        }
        Map<String, java.util.List<StackData>> pending = new HashMap<>(recovery);
        menus.forEach((name, menu) -> pending.put(name, menu.held()));
        output.writeShort(pending.size());
        for (Map.Entry<String, java.util.List<StackData>> entry : pending.entrySet()) {
            output.writeUTF(entry.getKey());
            output.writeByte(entry.getValue().size());
            for (StackData item : entry.getValue()) StackData.write(output, item);
        }
        output.writeShort(locations.size());
        for (Map.Entry<String, Pose> entry : locations.entrySet()) {
            output.writeUTF(entry.getKey());
            entry.getValue().write(output);
        }
        output.writeShort(allPlayers.size());
        for (String name : allPlayers.keySet()) {
            Object player = players.get(name);
            output.writeUTF(name);
            output.writeByte(player == null ? health.getOrDefault(name, 20) : hitPoints(player));
            StackData[] gear = player == null ? worn.getOrDefault(name, new StackData[4]) : armor(player);
            for (StackData stack : gear) StackData.write(output, stack);
        }
        output.writeShort(allPlayers.size());
        for (String name : allPlayers.keySet()) {
            Object player = players.get(name);
            SavedExposure exposure = player == null ? savedExposure.getOrDefault(name, SavedExposure.FRESH) : exposure(player);
            output.writeUTF(name);
            output.writeShort(exposure.air);
            output.writeShort(exposure.fire);
            output.writeFloat(exposure.fallDistance);
        }
    }

    public synchronized void save() throws IOException {
        ByteArrayOutputStream profiles = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(profiles)) {
            writeProfiles(output);
        }
        Path directory = save.getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "indev-world-", ".tmp");
        try {
            try (java.io.OutputStream output = Files.newOutputStream(temporary)) {
                if (BuildProfile.CURRENT.usesIndexedInventory()) {
                    DataOutputStream data = new DataOutputStream(output);
                    data.writeInt(SAVE_MAGIC);
                    writeTerrain(data);
                    profiles.writeTo(data);
                    data.flush();
                } else {
                    game.save(world, output, profiles.toByteArray());
                }
            }
            try {
                Files.move(temporary, save, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, save, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
