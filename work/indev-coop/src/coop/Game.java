package coop;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/** Calamus generation 2 selectors, verified against Feather for in-20100223. */
final class Game {
    static final String WORLD = "f_26407825";
    static final String PLAYER = "f_28396371";
    static final String X = "f_96925371";
    static final String Y = "f_54376589";
    static final String Z = "f_23838195";
    static final String BLOCKS = "f_48015809";
    static final String DATA = "f_34011373";
    static final String[] ENVIRONMENT = {
        "f_95410628", "f_27306493", "f_94265275", // Spawn x, y, z
        "f_22626506", "f_98975061", "f_43681274", // Surrounding liquid and terrain
        "f_23785489", "f_34181192", "f_69777014", "f_44224162", // Sky and clouds
        "f_49392765", "f_12503429", "f_93425566" // Light and time of day
    };
    private static final Map<Class<?>, Map<String, Field>> FIELDS = new HashMap<>();
    private static final Map<Class<?>, Map<String, Method>> METHODS = new HashMap<>();

    private Game() {}

    static Class<?> type(Object client, String name) {
        try {
            return Class.forName("net.minecraft.unmapped." + name, true, client.getClass().getClassLoader());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    static Object get(Object target, String name) {
        try {
            return field(target, name).get(target);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    static int integer(Object target, String name) {
        return (Integer) get(target, name);
    }

    static float decimal(Object target, String name) {
        return (Float) get(target, name);
    }

    static void put(Object target, String name, Object value) {
        try {
            field(target, name).set(target, value);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    private static Field field(Object target, String name) {
        Class<?> owner = target.getClass();
        Map<String, Field> cache = FIELDS.computeIfAbsent(owner, ignored -> new HashMap<>());
        Field cached = cache.get(name);
        if (cached != null) {
            return cached;
        }
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                cache.put(name, field);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Player position lives in a superclass.
            }
        }
        throw new IllegalStateException(owner.getName() + "." + name);
    }

    static Object call(Object target, String name, Object... args) {
        Class<?> owner = target.getClass();
        Map<String, Method> cache = METHODS.computeIfAbsent(owner, ignored -> new HashMap<>());
        Method method = cache.get(name);
        if (method == null) {
            for (Method candidate : owner.getMethods()) {
                if (candidate.getName().equals(name) && candidate.getParameterCount() == args.length) {
                    method = candidate;
                    cache.put(name, method);
                    break;
                }
            }
        }
        if (method == null) {
            for (Class<?> type = owner; type != null && method == null; type = type.getSuperclass()) {
                for (Method candidate : type.getDeclaredMethods()) {
                    if (candidate.getName().equals(name) && candidate.getParameterCount() == args.length) {
                        method = candidate;
                        method.setAccessible(true);
                        cache.put(name, method);
                        break;
                    }
                }
            }
        }
        if (method == null) throw new IllegalStateException(owner.getName() + "." + name);
        try {
            return method.invoke(target, args);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    static Object getStatic(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    static boolean validBlock(Object world, int id) {
        if (id == 0) {
            return true;
        }
        Object[] blocks = (Object[]) getStatic(type(world, "C_81592558"), "f_44428008");
        return id < 128 && id < blocks.length && blocks[id] != null;
    }

    static Object newPlayerModel(Object world) {
        Object localPlayer = get(world, "f_09723424");
        try {
            Class<?> player = type(world, "C_40996800");
            return player.getConstructor(world.getClass()).newInstance(BuildProfile.CURRENT.hasCreativePicker() ? null : world);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating the remote player model", exception);
        } finally {
            put(world, "f_09723424", localPlayer);
        }
    }

    static Object dispatcher(Object world, Object worldRenderer) {
        return BuildProfile.CURRENT.usesFebruary01Engine() ? get(worldRenderer, "f_27876988")
            : getStatic(type(world, "C_32232284"), "f_14776289");
    }

    static void breakParticles(Object client, int x, int y, int z) {
        Object particles;
        try {
            particles = get(client, "f_49464910");
        } catch (IllegalStateException unsupported) {
            return;
        }
        if (particles == null) return;
        try {
            Method effect = particles.getClass().getMethod("m_80935546", int.class, int.class, int.class);
            effect.invoke(particles, x, y, z);
        } catch (NoSuchMethodException olderEngine) {
            if (BuildProfile.CURRENT.id.startsWith("in-200912")) {
                decemberBreakParticles(client, particles, x, y, z);
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot create native block particles", failure);
        }
    }

    private static void decemberBreakParticles(Object client, Object particles, int x, int y, int z) {
        Object world = get(client, WORLD);
        int id = (Integer) call(world, "m_33234383", x, y, z);
        if (id == 0) return;
        Class<?> tileType = type(client, "C_81592558");
        Object tile = ((Object[]) getStatic(tileType, "f_44428008"))[id];
        try {
            java.lang.reflect.Constructor<?> particle = type(client, "C_13986175").getConstructor(
                world.getClass(), float.class, float.class, float.class, float.class, float.class, float.class, tileType);
            for (int i = 0; i < 4; i++) {
                for (int j = 0; j < 4; j++) {
                    for (int k = 0; k < 4; k++) {
                        float dx = (i + .5f) / 4, dy = (j + .5f) / 4, dz = (k + .5f) / 4;
                        call(particles, "m_20116138", particle.newInstance(world, x + dx, y + dy, z + dz,
                            dx - .5f, dy - .5f, dz - .5f, tile));
                    }
                }
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot create December Indev particles", failure);
        }
    }

    static final class Breaking {
        private static final long UPDATE_INTERVAL = 100_000_000L;
        private static final long LIFETIME = 300_000_000L;
        private final Map<java.util.List<Integer>, Crack> cracks = new HashMap<>();
        private long nextUpdate;
        private boolean drawing;
        private boolean supported = true;

        void clear() { cracks.clear(); }

        void receive(java.io.DataInputStream input) throws java.io.IOException {
            int x = input.readInt(), y = input.readInt(), z = input.readInt();
            int stage = input.readUnsignedByte();
            if (stage < 1 || stage > 10) throw new java.io.IOException("Invalid block crack stage");
            if (cracks.size() >= 256) cracks.values().removeIf(c -> c.expires < System.nanoTime());
            if (cracks.size() < 256) {
                cracks.put(java.util.Arrays.asList(x, y, z), new Crack(x, y, z, stage));
            }
        }

        void capture(Object renderer, Object hit, java.util.function.Consumer<byte[]> send) {
            long now = System.nanoTime();
            if (!supported || drawing || hit == null || now < nextUpdate) return;
            try {
                if (integer(hit, "f_92820457") != 0) return;
                float progress = decimal(renderer, "f_97567165");
                if (progress <= 0) return;
                int stage = Math.min(10, 1 + (int)(progress * 10));
                nextUpdate = now + UPDATE_INTERVAL;
                send.accept(Wire.frame(Wire.BREAK_PROGRESS, out -> {
                    out.writeInt(integer(hit, "f_79497105"));
                    out.writeInt(integer(hit, "f_09533029"));
                    out.writeInt(integer(hit, "f_04223298"));
                    out.writeByte(stage);
                }));
            } catch (java.io.IOException | IllegalStateException unsupportedEngine) {
                supported = false;
            }
        }

        void render(Object renderer, Object client, float delta) {
            if (!supported || cracks.isEmpty()) return;
            long now = System.nanoTime();
            cracks.values().removeIf(c -> c.expires < now);
            if (cracks.isEmpty()) return;
            Object player = get(client, PLAYER);
            Object world = get(client, WORLD);
            if (player == null || world == null) return;
            if (BuildProfile.CURRENT == BuildProfile.DECEMBER_31_2255) {
                renderDecember(renderer, world);
                return;
            }
            try {
                Class<?> vector = type(client, "C_94584382");
                java.lang.reflect.Constructor<?> hit = type(client, "C_24654288")
                    .getConstructor(int.class, int.class, int.class, int.class, vector);
                boolean early = java.util.Arrays.stream(renderer.getClass().getMethods())
                    .anyMatch(method -> method.getName().equals("m_55621942") && method.getParameterCount() == 3);
                java.lang.reflect.Constructor<?> vectorConstructor;
                Object[] coordinates;
                try {
                    vectorConstructor = vector.getDeclaredConstructor(double.class, double.class, double.class);
                    coordinates = new Object[] {0.0, 0.0, 0.0};
                } catch (NoSuchMethodException floatVector) {
                    vectorConstructor = vector.getDeclaredConstructor(float.class, float.class, float.class);
                    coordinates = new Object[] {0f, 0f, 0f};
                }
                vectorConstructor.setAccessible(true);
                Object hitPosition = vectorConstructor.newInstance(coordinates);
                float previous = decimal(renderer, "f_97567165");
                drawing = true;
                org.lwjgl.opengl.GL11.glPushAttrib(org.lwjgl.opengl.GL11.GL_ENABLE_BIT
                    | org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT | org.lwjgl.opengl.GL11.GL_CURRENT_BIT
                    | org.lwjgl.opengl.GL11.GL_POLYGON_BIT | org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT
                    | org.lwjgl.opengl.GL11.GL_TEXTURE_BIT);
                try {
                    if (BuildProfile.CURRENT.infdev()) {
                        // Remote cracks run in the entity pass, where fixed-function lighting
                        // would darken even the neutral grey pixels of the native crack texture.
                        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_LIGHTING);
                    }
                    org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FILL);
                    org.lwjgl.opengl.GL11.glPolygonOffset(-1f, -1f);
                    for (Crack crack : cracks.values()) {
                        if ((Integer) call(world, "m_33234383", crack.x, crack.y, crack.z) == 0) continue;
                        put(renderer, "f_97567165", (crack.stage - .5f) / 10);
                        Object target = hit.newInstance(crack.x, crack.y, crack.z, 0, hitPosition);
                        if (BuildProfile.CURRENT.infdev()) org.lwjgl.opengl.GL11.glDepthMask(false);
                        if (early) call(renderer, "m_55621942", target, 0, null);
                        else call(renderer, "m_55621942", player, target, 0, null, delta);
                    }
                } finally {
                    org.lwjgl.opengl.GL11.glPopAttrib();
                    put(renderer, "f_97567165", previous);
                    drawing = false;
                }
            } catch (ReflectiveOperationException | IllegalStateException unsupportedEngine) {
                supported = false;
            }
        }

        private void renderDecember(Object renderer, Object world) {
            Object mesher = get(renderer, "f_00804101");
            Object tessellator = getStatic(type(world, "C_96603444"), "f_99414865");
            Object[] tiles = (Object[]) getStatic(type(world, "C_81592558"), "f_44428008");
            int terrain = (Integer) call(get(renderer, "f_38343582"), "m_33729172", "/terrain.png");
            int previous = integer(mesher, "f_56539485");
            org.lwjgl.opengl.GL11.glPushAttrib(org.lwjgl.opengl.GL11.GL_ENABLE_BIT
                | org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT | org.lwjgl.opengl.GL11.GL_CURRENT_BIT
                | org.lwjgl.opengl.GL11.GL_TEXTURE_BIT);
            try {
                org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_BLEND);
                org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
                org.lwjgl.opengl.GL11.glBlendFunc(org.lwjgl.opengl.GL11.GL_DST_COLOR, org.lwjgl.opengl.GL11.GL_SRC_COLOR);
                org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, terrain);
                org.lwjgl.opengl.GL11.glColor4f(1f, 1f, 1f, .5f);
                call(tessellator, "m_35940071");
                call(tessellator, "m_22111316");
                for (Crack crack : cracks.values()) {
                    int id = (Integer) call(world, "m_33234383", crack.x, crack.y, crack.z);
                    if (id == 0) continue;
                    put(mesher, "f_56539485", 239 + crack.stage);
                    call(mesher, "m_99270071", tiles[id], crack.x, crack.y, crack.z);
                }
                call(tessellator, "m_70070273");
            } finally {
                put(mesher, "f_56539485", previous);
                org.lwjgl.opengl.GL11.glPopAttrib();
            }
        }

        private static final class Crack {
            final int x, y, z, stage;
            final long expires = System.nanoTime() + LIFETIME;

            Crack(int x, int y, int z, int stage) {
                this.x = x;
                this.y = y;
                this.z = z;
                this.stage = stage;
            }
        }
    }

    static String limbPhaseField() {
        return BuildProfile.CURRENT.usesFebruary02Engine() ? "f_64377427" : "f_00715684";
    }

    static Pose readPlayer(Object player) {
        if (player == null) {
            return null;
        }
        return new Pose(Game.decimal(player, "f_78826675"), Game.decimal(player, "f_31030949"),
            Game.decimal(player, "f_97691941"), Game.decimal(player, "f_80130373"),
            Game.decimal(player, "f_03549461"), BuildProfile.CURRENT.hasLimbSwing() ? decimal(player, "f_18020014") : 0f,
            BuildProfile.CURRENT.hasLimbSwing() ? decimal(player, limbPhaseField()) : 0f, Game.decimal(player, "f_21972499"));
    }

    static Object newWorld(Object client) {
        try {
            return type(client, "C_64041439").getConstructor().newInstance();
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating guest world", exception);
        }
    }

    static int itemId(Object item) {
        int id = integer(item, "f_59294634");
        if (!BuildProfile.CURRENT.usesPrototypeStacks()) return id;
        int block = integer(item, "f_91353135");
        return block > 0 ? block : id + 256;
    }

    static int itemDamage(Object item) {
        return BuildProfile.CURRENT.hasItemDamage() ? integer(item, "f_28304574") : 0;
    }

    static Object itemStack(Object world, StackData item) {
        try {
            if (BuildProfile.CURRENT.usesPrototypeStacks()) {
                Class<?> stackType = type(world, "C_88708284");
                int icon = item.id < 256 ? -1 : item.id - 256;
                Object stack = BuildProfile.CURRENT.hasAppletGenerator()
                    ? stackType.getConstructor(int.class).newInstance(icon)
                    : stackType.getConstructor(int.class, int.class).newInstance(icon, 1);
                put(stack, "f_91353135", item.id < 256 ? item.id : -1);
                put(stack, "f_60602012", item.count);
                return stack;
            }
            if (!BuildProfile.CURRENT.hasItemDamage()) {
                return type(world, "C_88708284").getConstructor(int.class, int.class).newInstance(item.id, item.count);
            }
            return type(world, "C_88708284").getConstructor(int.class, int.class, int.class)
                .newInstance(item.id, item.count, item.metadata);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating an item stack", exception);
        }
    }

    static void setArmor(Object world, Object player, StackData[] armor) {
        if (BuildProfile.CURRENT.hasCreativePicker()) return;
        Object inventory = get(player, "f_29439708");
        boolean separate = BuildProfile.CURRENT.separateArmor;
        Object[] worn = (Object[]) get(inventory, separate ? "f_52412003" : "f_35249023");
        int offset = separate ? 0 : BuildProfile.CURRENT.usesIndexedInventory() ? 60 : StackData.SLOTS;
        for (int i = 0; i < armor.length; i++) {
            worn[offset + i] = armor[i] == null ? null : itemStack(world, armor[i]);
        }
    }
}
