package coop;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Renders the server's entities through Indev's renderers without spawning client simulations. */
final class EntityReplicas {
    private static final String[] CLASSES = {
        "C_06774341", "C_87105418", "C_99730074", "C_95265987", "C_04428890",
        "C_83194342", "C_43112843", "C_21332866", "C_09140510", "C_29057998", "C_57523413", "C_74425583"
    };
    private static final EntityKind[] KINDS = EntityKind.values();
    private final Map<Integer, Object> models = new HashMap<>();
    private final Map<Integer, Motion> motion = new HashMap<>();
    private final Set<Integer> recentlyPicked = new java.util.LinkedHashSet<>();

    void read(Object world, Object player, DataInputStream input) throws IOException {
        int count = input.readUnsignedShort();
        if (count > Wire.MAX_ENTITIES) {
            throw new IOException("Too many entities");
        }
        Set<Integer> seen = new HashSet<>();
        long now = System.nanoTime();
        for (int i = 0; i < count; i++) {
            int id = input.readInt();
            int kind = input.readUnsignedByte();
            float x = input.readFloat(), y = input.readFloat(), z = input.readFloat();
            float yaw = input.readFloat(), pitch = input.readFloat();
            int age = input.readInt();
            if (kind >= CLASSES.length || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch) || !seen.add(id)) {
                throw new IOException("Invalid entity state");
            }
            EntityKind type = KINDS[kind];
            if (type == EntityKind.PAINTING && !BuildProfile.CURRENT.paintings) {
                throw new IOException("Paintings are unavailable in " + BuildProfile.CURRENT.id);
            }
            float bob = type == EntityKind.ITEM ? input.readFloat() : 0;
            StackData item = type == EntityKind.ITEM ? StackData.read(input) : null;
            float body = type.isMob() ? input.readFloat() : yaw;
            float stride = type.isMob() ? input.readFloat() : 0;
            float phase = type.isMob() ? input.readFloat() : 0;
            int hurt = type.isMob() ? input.readUnsignedByte() : 0;
            int death = type.isMob() ? input.readUnsignedByte() : 0;
            boolean sheared = type == EntityKind.SHEEP && input.readBoolean();
            int previousSwell = type == EntityKind.CREEPER ? input.readUnsignedByte() : 0;
            int swell = type == EntityKind.CREEPER ? input.readUnsignedByte() : 0;
            int fuse = type == EntityKind.TNT ? input.readInt() : 0;
            int shake = type == EntityKind.ARROW ? input.readUnsignedByte() : 0;
            int facing = type == EntityKind.PAINTING ? input.readUnsignedByte() : 0;
            int motive = type == EntityKind.PAINTING ? input.readUnsignedByte() : 0;
            if (!Float.isFinite(body) || !Float.isFinite(stride) || !Float.isFinite(phase) || !Float.isFinite(bob)) {
                throw new IOException("Invalid entity animation");
            }
            if (type == EntityKind.ITEM && item == null || recentlyPicked.contains(id)) {
                seen.remove(id);
                continue;
            }
            Object model = models.get(id);
            if (model == null) {
                model = create(world, player, kind, item, x, y, z);
                models.put(id, model);
                motion.put(id, new Motion(type));
            }
            Motion state = motion.get(id);
            if (type.isMob() && BuildProfile.CURRENT.hasEntityFire()) {
                Game.put(model, "f_56993461", (age & Wire.ENTITY_BURNING) != 0 ? 1 : 0);
                age &= Wire.ENTITY_AGE_MASK;
            }
            state.update(new float[] {x, y, z, yaw, pitch, age, body, stride, phase}, now);
            if (type.isMob()) {
                Game.put(model, "f_51635995", hurt);
                Game.put(model, "f_74213954", death);
            }
            if (item != null) {
                Object current = Game.get(model, "f_15367317");
                if (!item.matches(Game.itemId(current), Game.integer(current, "f_60602012"),
                        Game.itemDamage(current))) {
                    Game.put(model, "f_15367317", Game.itemStack(world, item));
                }
                if (!BuildProfile.CURRENT.usesIndexedInventory()) Game.put(model, "f_66400805", bob);
            } else if (type == EntityKind.SHEEP) {
                if (BuildProfile.CURRENT.hasShearing()) Game.put(model, "f_10651710", sheared);
            } else if (type == EntityKind.CREEPER && !BuildProfile.CURRENT.usesFebruary02Engine()) {
                Game.put(model, "f_87264087", previousSwell);
                Game.put(model, "f_17233341", swell);
            } else if (type == EntityKind.TNT) {
                Game.put(model, "f_25392235", fuse);
            } else if (type == EntityKind.ARROW) {
                Game.put(model, "f_66242390", shake);
            } else if (type == EntityKind.PAINTING) {
                Object[] motives = Game.type(world, "C_96621941").getEnumConstants();
                if (facing > 3 || motive >= motives.length) throw new IOException("Invalid painting");
                Game.put(model, "f_70748969", facing);
                Game.put(model, "f_70943761", motives[motive]);
            }
        }
        if (input.available() != 0) {
            throw new IOException("Unexpected entity data");
        }
        models.keySet().retainAll(seen);
        motion.keySet().retainAll(seen);
    }

    void render(Object world, Object camera, Object worldRenderer) {
        if (models.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        float cx = Game.decimal(camera, "f_96140729");
        float cy = Game.decimal(camera, "f_95060918");
        float cz = Game.decimal(camera, "f_88390642");
        Object dispatcher = Game.dispatcher(world, worldRenderer);
        for (Map.Entry<Integer, Object> entry : models.entrySet()) {
            Motion state = motion.get(entry.getKey());
            float progress = state.progress(now);
            float x = state.value(0, progress), y = state.value(1, progress), z = state.value(2, progress);
            float dx = x - cx, dy = y - cy, dz = z - cz;
            if (dx * dx + dy * dy + dz * dz > 64 * 64) {
                continue;
            }
            Object model = entry.getValue();
            float yaw = state.value(3, progress), pitch = state.value(4, progress);
            float age = state.value(5, progress);
            int ticks = (int) age;
            float partial = age - ticks;
            // The native dispatcher also interpolates. Give it identical position endpoints
            // and reserve its partial tick for the original renderer's animation clock.
            Game.put(model, "f_09368719", x);
            Game.put(model, "f_93723721", y);
            Game.put(model, "f_84066837", z);
            Game.put(model, "f_78826675", x);
            Game.put(model, "f_31030949", y);
            Game.put(model, "f_97691941", z);
            Game.put(model, "f_74900774", yaw);
            Game.put(model, "f_80130373", yaw);
            Game.put(model, "f_45219594", pitch);
            Game.put(model, "f_03549461", pitch);
            Game.put(model, "f_41909716", ticks);
            if (state.kind == EntityKind.ITEM) {
                Game.put(model, "f_48081161", ticks);
            } else if (state.kind.isMob()) {
                float body = state.value(6, progress), stride = state.value(7, progress);
                Game.put(model, "f_21972499", body);
                Game.put(model, "f_14416847", body);
                if (BuildProfile.CURRENT.hasLimbSwing()) {
                    Game.put(model, "f_47083104", stride);
                    Game.put(model, "f_18020014", stride);
                    Game.put(model, Game.limbPhaseField(), state.value(8, progress) + stride * (1 - partial));
                }
            }
            if (BuildProfile.CURRENT.hasCreativePicker()) {
                float light = (Float) Game.call(world, "m_80119644", (int) x, (int) y, (int) z);
                Avatar.renderPrototypeModel(worldRenderer, dispatcher, x, y, z, state.value(6, progress), light);
            } else if (BuildProfile.CURRENT.hasAppletGenerator()) {
                float light = (Float) Game.call(world, "m_80119644", (int) x, (int) y, (int) z);
                Game.call(dispatcher, "m_58971924", model, Game.get(worldRenderer, "f_38343582"), x, y, z, light, partial);
            } else if (BuildProfile.CURRENT.usesIndexedInventory()) {
                Game.call(dispatcher, "m_58971924", model, Game.get(worldRenderer, "f_38343582"), partial);
            } else if (BuildProfile.CURRENT.usesFebruary01Engine()) {
                float light = (Float) Game.call(world, "m_80119644", (int) x, (int) y, (int) z);
                org.lwjgl.opengl.GL11.glColor3f(light, light, light);
                Game.call(dispatcher, "m_81887182", model, x, y, z, yaw, partial);
            } else {
                Game.call(dispatcher, "m_71570940", model, partial);
            }
        }
    }

    void clear() {
        models.clear();
        motion.clear();
        recentlyPicked.clear();
    }

    Object pickedUp(Object world, Object player, boolean arrow, int id, StackData item, float x, float y, float z) {
        Object model = models.remove(id);
        motion.remove(id);
        recentlyPicked.add(id);
        if (recentlyPicked.size() > 256) {
            java.util.Iterator<Integer> oldest = recentlyPicked.iterator();
            oldest.next();
            oldest.remove();
        }
        if (model == null) model = create(world, player, (arrow ? EntityKind.ARROW : EntityKind.ITEM).ordinal(), item, x, y, z);
        Game.put(model, "f_78826675", x);
        Game.put(model, "f_31030949", y);
        Game.put(model, "f_97691941", z);
        return model;
    }

    static final class Motion extends PoseInterpolation {
        final EntityKind kind;

        Motion(EntityKind kind) {
            this.kind = kind;
        }

    }

    private Object create(Object world, Object player, int kind, StackData item, float x, float y, float z) {
        Class<?> type = Game.type(world, CLASSES[kind]);
        Class<?> worldType = world.getClass();
        try {
            if (kind == EntityKind.ITEM.ordinal()) {
                Object stack = Game.itemStack(world, item);
                return type.getConstructor(worldType, float.class, float.class, float.class, stack.getClass())
                    .newInstance(world, x, y, z, stack);
            }
            if (kind == EntityKind.TNT.ordinal()) {
                return type.getConstructor(worldType, float.class, float.class, float.class).newInstance(world, x, y, z);
            }
            if (kind == EntityKind.ARROW.ordinal()) {
                return type.getConstructor(worldType, Game.type(world, "C_74425583")).newInstance(world, player);
            }
            return type.getConstructor(worldType).newInstance(world);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating entity renderer " + type.getName(), exception);
        }
    }
}
