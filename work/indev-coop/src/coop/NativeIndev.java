package coop;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Calls the user's original Indev client classes without starting Minecraft or LWJGL. */
final class NativeIndev implements AutoCloseable {
    static final String[] ENVIRONMENT = {"i", "j", "k", "m", "s", "t", "u", "v", "w", "x", "A", "B", "D"};
    private final URLClassLoader loader;
    final Class<?> worldType, entityType, playerType, itemType, stackType, progressType, blockType;
    private final Map<Class<?>, Map<String, Field>> fields = new ConcurrentHashMap<>();
    private final Map<Class<?>, Map<String, Method>> methods = new ConcurrentHashMap<>();
    private final Object worldCodec;
    private final Method fall, readByteArray;
    private static final String PLAYER_TAG = "IndevMP";

    NativeIndev(Path jar) throws Exception {
        BuildProfile build = BuildProfile.CURRENT;
        if (!Files.isRegularFile(jar)) {
            throw new IOException("Game JAR not found at " + jar.toAbsolutePath()
                + ". Set game-jar in server.properties to the original " + build.id + ".jar.");
        }
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        try (InputStream input = Files.newInputStream(jar)) {
            byte[] buffer = new byte[8192];
            for (int read; (read = input.read(buffer)) != -1;) {
                digest.update(buffer, 0, read);
            }
        }
        StringBuilder hash = new StringBuilder();
        for (byte value : digest.digest()) {
            hash.append(String.format("%02x", value & 255));
        }
        if (!build.checksum.contentEquals(hash)) {
            throw new IOException("Expected the unmodified " + build.id + " JAR, SHA-1 " + build.checksum);
        }
        loader = new NativeTickBridge.Loader(jar.toUri().toURL(), build);
        worldType = type("net.minecraft.a.a.g");
        entityType = type("net.minecraft.a.c.b");
        playerType = type("net.minecraft.a.c.e.a");
        fall = BuildProfile.CURRENT.usesIndexedInventory()
            ? null : type("net.minecraft.a.c.e").getDeclaredMethod("b", float.class);
        if (fall != null) fall.setAccessible(true);
        itemType = build.hasCreativePicker() ? null : type("net.minecraft.a.c.c.b");
        stackType = build.hasCreativePicker() ? null : type("net.minecraft.a.b.k");
        progressType = build.hasAppletGenerator() ? null : type("a.b");
        blockType = type("net.minecraft.a.a.b.x");
        if (build.usesIndexedInventory()) {
            readByteArray = null;
            worldCodec = null;
            return;
        }
        readByteArray = java.util.Arrays.stream(type("com.a.a.c").getMethods())
            .filter(method -> method.getReturnType() == byte[].class
                && java.util.Arrays.equals(method.getParameterTypes(), new Class<?>[] {String.class}))
            .findFirst().orElseThrow(() -> new IllegalStateException("Native byte array tag reader missing"));
        worldCodec = create("net.minecraft.client.f", new Class<?>[] {type("net.minecraft.client.d"), progressType}, null, null);
    }

    Object generate() {
        String terrain = Wire.setting("terrain", "island");
        if (!terrain.equals("island") && !terrain.equals("inland")) throw new IllegalArgumentException("Terrain must be island or inland");
        return generate("IndevMP", 0, 0, terrain.equals("island") ? 1 : 0, 0);
    }

    Object generate(String author, int size, int shape, int type, int theme) {
        if (BuildProfile.CURRENT.hasAppletGenerator()) {
            Object generator = create("net.minecraft.client.d", new Class<?>[0]);
            return call(generator, "indevmp$generate", new Class<?>[] {int.class}, size);
        }
        Object progress = Proxy.newProxyInstance(loader, new Class<?>[] {progressType}, (proxy, method, args) -> {
            if (args != null && args[0] instanceof String) {
                System.out.println(args[0]);
            }
            return null;
        });
        Object generator = create("net.minecraft.a.a.c.a", new Class<?>[] {progressType}, progress);
        if (BuildProfile.CURRENT.usesPrototypeStacks()) {
            int width = 128 << size;
            return call(generator, "a", new Class<?>[] {String.class, int.class, int.class, int.class},
                author, width, width, 64);
        }
        put(generator, "a", type == 1);
        put(generator, "b", type == 2);
        put(generator, "c", type == 3);
        put(generator, "d", theme);
        int width = 128 << size, depth = width, height = 64;
        if (shape == 1) {
            width /= 2;
            depth *= 2;
        } else if (shape == 2) {
            width /= 2;
            depth = width;
            height = 256;
        }
        return call(generator, "a", new Class<?>[] {String.class, int.class, int.class, int.class},
            author, width, depth, height);
    }

    Object load(InputStream input) {
        return call(worldCodec, "a", new Class<?>[] {InputStream.class}, input);
    }

    void save(Object world, OutputStream output) {
        call(worldCodec, "a", new Class<?>[] {worldType, OutputStream.class}, world, output);
    }

    Object load(InputStream input, java.util.function.Consumer<byte[]> profiles) {
        return NativeTickBridge.withLevelTag(tag -> {
            try {
                profiles.accept((byte[]) readByteArray.invoke(tag, PLAYER_TAG));
            } catch (ReflectiveOperationException exception) {
                throw failure(PLAYER_TAG, exception);
            }
        }, () -> load(input));
    }

    void save(Object world, OutputStream output, byte[] profiles) {
        NativeTickBridge.withLevelTag(tag -> call(tag, "a", new Class<?>[] {String.class, byte[].class},
            PLAYER_TAG, profiles), () -> {
                save(world, output);
                return null;
            });
    }

    Class<?> type(String name) {
        try {
            return Class.forName(name, false, loader);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    Object create(String name, Class<?>[] signature, Object... args) {
        try {
            return type(name).getConstructor(signature).newInstance(args);
        } catch (ReflectiveOperationException exception) {
            throw failure(name, exception);
        }
    }

    Object call(Object target, String name, Class<?>[] signature, Object... args) {
        Class<?> type = target.getClass();
        Map<String, Method> cache = methods.computeIfAbsent(type, ignored -> new ConcurrentHashMap<>());
        String selector = name + java.util.Arrays.toString(signature);
        try {
            Method method = cache.get(selector);
            if (method == null) {
                method = nativeMethod(type, name, signature);
                method.setAccessible(true);
                cache.put(selector, method);
            }
            return method.invoke(target, args);
        } catch (ReflectiveOperationException exception) {
            throw failure(type.getName() + "." + name, exception);
        }
    }

    Object get(Object target, String name) {
        try {
            return field(target.getClass(), name).get(target);
        } catch (ReflectiveOperationException exception) {
            throw failure(name, exception);
        }
    }

    private static Method nativeMethod(Class<?> type, String name, Class<?>[] signature) throws NoSuchMethodException {
        try {
            return type.getMethod(name, signature);
        } catch (NoSuchMethodException missingPublicMethod) {
            for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
                try {
                    return owner.getDeclaredMethod(name, signature);
                } catch (NoSuchMethodException missingOnThisClass) {
                    // Native mobs can inherit their protected AI method.
                }
            }
            throw missingPublicMethod;
        }
    }

    Object callStatic(Class<?> type, String name, Class<?>[] signature, Object... args) {
        try {
            return type.getMethod(name, signature).invoke(null, args);
        } catch (ReflectiveOperationException exception) {
            throw failure(name, exception);
        }
    }

    Object getStatic(Class<?> type, String name) {
        try {
            return field(type, name).get(null);
        } catch (ReflectiveOperationException exception) {
            throw failure(name, exception);
        }
    }

    int integer(Object target, String name) {
        return (Integer) getNumber(target, name, int.class);
    }

    float decimal(Object target, String name) {
        return (Float) getNumber(target, name, float.class);
    }

    private Object getNumber(Object target, String name, Class<?> type) {
        try {
            return numberField(target.getClass(), name, type).get(target);
        } catch (ReflectiveOperationException exception) {
            throw failure(name, exception);
        }
    }

    void put(Object target, String name, Object value) {
        try {
            Field field = value instanceof Float ? numberField(target.getClass(), name, float.class)
                : field(target.getClass(), name);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) {
            throw failure(name, exception);
        }
    }

    private Field numberField(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
        Field field = field(owner, name);
        if (field.getType() == type) return field;
        Map<String, Field> cache = fields.get(owner);
        String key = name + ":" + type.getName();
        Field matching = cache.get(key);
        if (matching != null) return matching;
        for (Class<?> parent = field.getDeclaringClass().getSuperclass(); parent != null; parent = parent.getSuperclass()) {
            try {
                matching = parent.getDeclaredField(name);
                if (matching.getType() != type) continue;
                matching.setAccessible(true);
                cache.put(key, matching);
                return matching;
            } catch (NoSuchFieldException ignored) {
                // A projected field can share an older subclass field's name with a different type.
            }
        }
        throw new NoSuchFieldException(owner.getName() + "." + name + ":" + type.getName());
    }

    private Field field(Class<?> type, String name) throws NoSuchFieldException {
        Map<String, Field> cache = fields.computeIfAbsent(type, ignored -> new ConcurrentHashMap<>());
        Field field = cache.get(name);
        if (field == null) {
            try {
                field = type.getField(name);
            } catch (NoSuchFieldException unavailable) {
                for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
                    try {
                        field = owner.getDeclaredField(name);
                        field.setAccessible(true);
                        break;
                    } catch (NoSuchFieldException ignored) {
                        // Older builds keep collision dimensions private in the base entity.
                    }
                }
                if (field == null) throw unavailable;
            }
            cache.put(name, field);
        }
        return field;
    }

    @SuppressWarnings("unchecked")
    List<Object> entities(Object world) {
        return (List<Object>) get(get(world, "r"), "e");
    }

    Object newPlayer(Object world) {
        Object player = create(playerType.getName(), new Class<?>[] {worldType}, world);
        put(world, "y", null);
        return player;
    }

    void buildStarterHouse(Object world, Object player) {
        call(player, "j", new Class<?>[0]);
        Class<?> client = type("net.minecraft.client.d");
        Object controller = create("net.minecraft.client.d.b", new Class<?>[]{client}, (Object) null);
        NativeTickBridge.buildStarterHouse(world, () -> call(controller, "indevmp$m_46440196",
                new Class<?>[]{playerType}, player));
    }

    Object inventory(Object player) {
        return get(player, "b");
    }

    void land(Object player, float distance) {
        if (fall == null) return;
        try {
            fall.invoke(player, distance);
        } catch (ReflectiveOperationException exception) {
            throw failure("fall damage", exception);
        }
    }

    Object[] slots(Object player) {
        return (Object[]) get(inventory(player), "a");
    }

    Object[] gearInventory(Object player) {
        return BuildProfile.CURRENT.separateArmor ? (Object[]) get(inventory(player), "b") : slots(player);
    }

    int gearIndex(int slot) {
        return BuildProfile.CURRENT.separateArmor ? slot : (BuildProfile.CURRENT.usesIndexedInventory() ? 60 : StackData.SLOTS) + slot;
    }

    void drop(Object player, Object stack) {
        if (BuildProfile.CURRENT.usesIndexedInventory()) {
            Object[] inventory = slots(player);
            int scratch = 59;
            Object original = inventory[scratch];
            StackData item = stackData(stack);
            if (item == null) return;
            try {
                for (int i = 0; i < item.count; i++) {
                    inventory[scratch] = stack(item.id, 1, item.metadata);
                    call(player, "a", new Class<?>[] {int.class}, scratch);
                }
            } finally {
                inventory[scratch] = original;
            }
        } else if (BuildProfile.CURRENT.usesEarlyFebruaryEngine()) {
            call(player, "a", new Class<?>[] {stackType}, stack);
        } else {
            call(player, "a", new Class<?>[] {stackType, boolean.class}, stack, false);
        }
    }

    Object stack(int id, int count, int meta) {
        if (BuildProfile.CURRENT.usesPrototypeStacks()) {
            Object stack = BuildProfile.CURRENT.hasAppletGenerator()
                ? create(stackType.getName(), new Class<?>[] {int.class}, id < 256 ? -1 : id - 256)
                : create(stackType.getName(), new Class<?>[] {int.class, int.class}, id < 256 ? -1 : id - 256, 1);
            put(stack, "indevmp$f_91353135", id < 256 ? id : -1);
            put(stack, "a", count);
            return stack;
        }
        if (!BuildProfile.CURRENT.hasItemDamage()) {
            return create(stackType.getName(), new Class<?>[] {int.class, int.class}, id, count);
        }
        return create(stackType.getName(), new Class<?>[] {int.class, int.class, int.class}, id, count, meta);
    }

    StackData stackData(Object item) {
        if (item == null || integer(item, "a") <= 0) return null;
        return new StackData(stackId(item), integer(item, "a"), BuildProfile.CURRENT.hasItemDamage() ? integer(item, "d") : 0);
    }

    int stackId(Object item) {
        int id = integer(item, "c");
        if (!BuildProfile.CURRENT.usesPrototypeStacks()) return id;
        int block = integer(item, "indevmp$f_91353135");
        return block > 0 ? block : id + 256;
    }

    Object nativeStack(StackData item) {
        return item == null ? null : stack(item.id, item.count, item.metadata);
    }

    private static IllegalStateException failure(String member, ReflectiveOperationException exception) {
        return new IllegalStateException(member, exception instanceof InvocationTargetException
            ? ((InvocationTargetException) exception).getTargetException() : exception);
    }

    @Override
    public void close() throws IOException {
        loader.close();
    }
}
