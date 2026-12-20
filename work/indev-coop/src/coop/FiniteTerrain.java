package coop;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Terrain-only view of an archived level, indexed by (y * length + z) * width + x. */
public final class FiniteTerrain {
    public final int width, height, length;
    public final byte[] blocks;
    final byte[] metadata;

    private FiniteTerrain(int width, int height, int length, byte[] blocks) throws IOException {
        this(width, height, length, blocks, null);
    }

    private FiniteTerrain(int width, int height, int length, byte[] blocks, byte[] metadata) throws IOException {
        if (blocks.length != volume(width, height, length)) throw new IOException("Wrong number of level blocks");
        if (metadata != null && metadata.length != blocks.length) throw new IOException("Wrong number of metadata bytes");
        this.width = width;
        this.height = height;
        this.length = length;
        this.blocks = blocks;
        this.metadata = metadata;
    }

    public static FiniteTerrain read(Path source) throws IOException {
        try (BufferedInputStream raw = new BufferedInputStream(Files.newInputStream(source))) {
            raw.mark(2);
            boolean gzip = raw.read() == 0x1f && raw.read() == 0x8b;
            raw.reset();
            String name = source.getFileName().toString().toLowerCase(Locale.ROOT);
            if (gzip && name.endsWith(".dat") && LegacyTerrain.isRubyDung(source)) {
                return new FiniteTerrain(LegacyTerrain.WIDTH, LegacyTerrain.HEIGHT, LegacyTerrain.LENGTH,
                    LegacyTerrain.readRubyDung(source));
            }
            try (DataInputStream input = new DataInputStream(gzip
                    ? new BufferedInputStream(new GZIPInputStream(raw)) : raw)) {
                if (gzip) {
                    input.mark(4);
                    if (input.readInt() == 0x271bb788) return readClassic(input);
                    input.reset();
                    return readMcLevel(input);
                }
                int magic = input.readInt();
                if (BuildProfile.earlySaveProfile(magic) != null) {
                    int width = input.readInt(), height = input.readInt(), length = input.readInt();
                    byte[] blocks = new byte[volume(width, height, length)];
                    skip(input, (Wire.TERRAIN_ENVIRONMENT_FIELDS + 1) * Integer.BYTES);
                    input.readFully(blocks);
                    byte[] metadata = new byte[blocks.length];
                    input.readFully(metadata);
                    return new FiniteTerrain(width, height, length, blocks, metadata);
                }
                // Older IndevMP servers wrapped an otherwise native mclevel in a DAT header.
                if (!BuildProfile.isWrappedIndevSave(magic)) throw new IOException("Unknown level header");
                int compressedLength = boundedLength(input.readInt(), Wire.MAX_VOLUME * 2);
                byte[] bytes = new byte[compressedLength];
                input.readFully(bytes);
                try (DataInputStream nativeLevel = new DataInputStream(new GZIPInputStream(new java.io.ByteArrayInputStream(bytes)))) {
                    return readMcLevel(nativeLevel);
                }
            }
        } catch (IOException invalid) {
            throw new IOException("Cannot read finite terrain from " + source + ": " + invalid.getMessage(), invalid);
        }
    }

    public static boolean isMcLevel(Path source) throws IOException {
        try (DataInputStream input = new DataInputStream(new GZIPInputStream(Files.newInputStream(source)))) {
            return input.readUnsignedByte() == 10 && input.readUTF().equals("MinecraftLevel");
        } catch (java.util.zip.ZipException | java.io.EOFException notMcLevel) {
            return false;
        }
    }

    private static FiniteTerrain readClassic(DataInputStream input) throws IOException {
        int version = input.readUnsignedByte();
        if (version == 2) return new ClassicSerialization(input).terrain();
        if (version != 1) throw new IOException("Unsupported Classic save version " + version);
        input.readUTF();
        input.readUTF();
        input.readLong();
        int width = input.readUnsignedShort(), length = input.readUnsignedShort(), height = input.readUnsignedShort();
        byte[] blocks = new byte[volume(width, height, length)];
        input.readFully(blocks);
        return new FiniteTerrain(width, height, length, blocks);
    }

    // Read the terrain fields from Classic's Java serialization stream without instantiating saved objects.
    private static final class ClassicSerialization {
        private static final int NULL = 0x70, REFERENCE = 0x71, DESCRIPTOR = 0x72, OBJECT = 0x73;
        private static final int STRING = 0x74, ARRAY = 0x75, CLASS = 0x76, BLOCK = 0x77;
        private static final int END = 0x78, LONG_BLOCK = 0x7a, LONG_STRING = 0x7c, ENUM = 0x7e;
        private final DataInputStream input;
        private final java.util.ArrayList<Object> handles = new java.util.ArrayList<>();
        private int width, height, length;
        private byte[] blocks;

        ClassicSerialization(DataInputStream input) { this.input = input; }

        private static final class Field {
            final char type;
            final String name;
            Field(char type, String name) { this.type = type; this.name = name; }
        }
        private static final class Descriptor {
            final String name;
            int flags;
            Field[] fields;
            Descriptor parent;
            Descriptor(String name) { this.name = name; }
        }

        FiniteTerrain terrain() throws IOException {
            if (input.readInt() != 0xaced0005 || input.readUnsignedByte() != OBJECT) {
                throw new IOException("Invalid Classic serialization header");
            }
            Descriptor level = descriptor(0);
            if (level == null || !level.name.equals("com.mojang.minecraft.level.Level")) {
                throw new IOException("Expected a serialized Classic Level");
            }
            remember(null);
            fields(level, 0, true);
            if (blocks == null) throw new IOException("Classic Level is missing its blocks");
            return new FiniteTerrain(width, height, length, blocks);
        }

        private void remember(Object value) throws IOException {
            if (handles.size() >= 1_000_000) throw new IOException("Too many serialized Classic objects");
            handles.add(value);
        }

        private Object reference() throws IOException {
            int handle = input.readInt() - 0x7e0000;
            if (handle < 0 || handle >= handles.size()) throw new IOException("Invalid Classic object reference");
            return handles.get(handle);
        }

        private void limit(int depth) throws IOException {
            if (depth > 64) throw new IOException("Classic object graph is too deep");
        }

        private Descriptor descriptor(int depth) throws IOException {
            limit(depth);
            int kind = input.readUnsignedByte();
            if (kind == NULL) return null;
            if (kind == REFERENCE) {
                Object referenced = reference();
                if (referenced instanceof Descriptor) return (Descriptor) referenced;
                throw new IOException("Invalid Classic class reference");
            }
            if (kind != DESCRIPTOR) throw new IOException("Unsupported Classic class descriptor");
            Descriptor result = new Descriptor(input.readUTF());
            input.readLong();
            remember(result);
            result.flags = input.readUnsignedByte();
            result.fields = new Field[boundedLength(input.readUnsignedShort(), 512)];
            for (int i = 0; i < result.fields.length; i++) {
                char type = (char) input.readUnsignedByte();
                result.fields[i] = new Field(type, input.readUTF());
                if (type == '[' || type == 'L') value(input.readUnsignedByte(), depth + 1, false);
            }
            annotations(depth + 1);
            result.parent = descriptor(depth + 1);
            return result;
        }

        private void fields(Descriptor type, int depth, boolean root) throws IOException {
            limit(depth);
            if (type == null) return;
            if ((type.flags & 2) == 0 || (type.flags & 4) != 0) {
                throw new IOException("Unsupported Classic serialized class " + type.name);
            }
            fields(type.parent, depth + 1, false);
            for (Field field : type.fields) {
                if (root && field.type == 'I') {
                    int number = input.readInt();
                    switch (field.name) {
                        case "width": width = number; break;
                        case "depth": height = number; break;
                        case "height": length = number; break;
                    }
                } else if (field.type == '[' || field.type == 'L') {
                    boolean terrain = root && field.name.equals("blocks");
                    Object value = value(input.readUnsignedByte(), depth + 1, terrain);
                    if (terrain) {
                        if (!(value instanceof byte[])) throw new IOException("Invalid Classic block array");
                        blocks = (byte[]) value;
                        return;
                    }
                } else skip(input, primitiveBytes(field.type));
            }
            if ((type.flags & 1) != 0) annotations(depth + 1);
        }

        private void annotations(int depth) throws IOException {
            limit(depth);
            for (int kind; (kind = input.readUnsignedByte()) != END;) {
                if (kind == BLOCK) skip(input, input.readUnsignedByte());
                else if (kind == LONG_BLOCK) skip(input, boundedLength(input.readInt(), Wire.MAX_VOLUME * 2));
                else value(kind, depth + 1, false);
            }
        }

        private Object value(int kind, int depth, boolean terrain) throws IOException {
            limit(depth);
            switch (kind) {
                case NULL: return null;
                case REFERENCE: return reference();
                case STRING:
                    skip(input, input.readUnsignedShort());
                    remember(null);
                    return null;
                case LONG_STRING:
                    long length = input.readLong();
                    if (length < 0 || length > Wire.MAX_VOLUME) throw new IOException("Classic string is too long");
                    skip(input, (int) length);
                    remember(null);
                    return null;
                case OBJECT:
                    Descriptor type = descriptor(depth + 1);
                    remember(null);
                    fields(type, depth + 1, false);
                    return null;
                case ARRAY:
                    Descriptor array = descriptor(depth + 1);
                    if (array == null || array.name.length() < 2 || array.name.charAt(0) != '[') {
                        throw new IOException("Invalid Classic array descriptor");
                    }
                    remember(null);
                    int count = boundedLength(input.readInt(), Wire.MAX_VOLUME);
                    char item = array.name.charAt(1);
                    if (terrain && item == 'B') {
                        if (count != volume(width, height, this.length)) throw new IOException("Invalid Classic block count");
                        byte[] data = new byte[count];
                        input.readFully(data);
                        return data;
                    }
                    if (item == 'L' || item == '[') {
                        if (count > 1_000_000) throw new IOException("Classic object array is too large");
                        for (int i = 0; i < count; i++) value(input.readUnsignedByte(), depth + 1, false);
                    } else skip(input, Math.multiplyExact(count, primitiveBytes(item)));
                    return null;
                case CLASS:
                case ENUM:
                    descriptor(depth + 1);
                    remember(null);
                    if (kind == ENUM) value(input.readUnsignedByte(), depth + 1, false);
                    return null;
                default:
                    throw new IOException("Unsupported Classic serialization token " + kind);
            }
        }

        private static int primitiveBytes(char type) throws IOException {
            switch (type) {
                case 'B': case 'Z': return 1;
                case 'C': case 'S': return 2;
                case 'I': case 'F': return 4;
                case 'J': case 'D': return 8;
                default: throw new IOException("Invalid Classic field type");
            }
        }
    }

    private static FiniteTerrain readMcLevel(DataInputStream input) throws IOException {
        if (input.readUnsignedByte() != 10 || !input.readUTF().equals("MinecraftLevel")) {
            throw new IOException("Expected an Indev MinecraftLevel compound");
        }
        for (int kind; (kind = input.readUnsignedByte()) != 0;) {
            String name = input.readUTF();
            if (kind == 10 && name.equals("Map")) return readMap(input);
            skipTag(input, kind, 0);
        }
        throw new IOException("Missing Indev Map compound");
    }

    static byte[] readIndevPlayerRecords(Path source) throws IOException {
        if (!isMcLevel(source)) return new byte[0];
        try (InputStream raw = Files.newInputStream(source);
             DataInputStream input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            if (input.readUnsignedByte() != 10 || !input.readUTF().equals("MinecraftLevel")) return new byte[0];
            for (int kind; (kind = input.readUnsignedByte()) != 0;) {
                String name = input.readUTF();
                if (kind == 7 && name.equals("IndevMP")) {
                    byte[] records = new byte[boundedLength(input.readInt(), Wire.MAX_VOLUME)];
                    input.readFully(records);
                    return records;
                }
                skipTag(input, kind, 0);
            }
        }
        return new byte[0];
    }

    static final class Container {
        final int x, y, z;
        final String id;
        private final byte[] tags;

        Container(int x, int y, int z, String id, byte[] tags) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.id = id;
            this.tags = tags;
        }

        Container at(int x, int y, int z) { return new Container(x, y, z, id, tags); }

        boolean matches(int block) {
            return id.equals("Chest") ? block == 54 : block == 61 || block == 62;
        }

        StackData[] items(int size) throws IOException {
            StackData[] slots = new StackData[size];
            try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(tags))) {
                while (in.available() > 0) {
                    int kind = in.readUnsignedByte();
                    String key = in.readUTF();
                    if (kind != 9 || !key.equals("Items")) {
                        skipTag(in, kind, 0);
                        continue;
                    }
                    int element = in.readUnsignedByte(), count = boundedLength(in.readInt(), 65535);
                    if (element != 10 && count > 0) throw new IOException("Invalid container item list");
                    for (int i = 0; i < count; i++) {
                        int slot = -1, id = -1, amount = 0, damage = 0;
                        for (int member; (member = in.readUnsignedByte()) != 0;) {
                            String field = in.readUTF();
                            if (member == 1 && field.equals("Slot")) slot = in.readUnsignedByte();
                            else if (member == 1 && field.equals("Count")) amount = in.readUnsignedByte();
                            else if (member == 2 && field.equals("id")) id = in.readUnsignedShort();
                            else if (member == 2 && field.equals("Damage")) damage = in.readUnsignedShort();
                            else skipTag(in, member, 0);
                        }
                        if (slot >= 0 && slot < size && id > 0 && amount > 0)
                            slots[slot] = new StackData(id, amount, damage);
                    }
                    return slots;
                }
            }
            return slots;
        }

        Container withItems(StackData[] slots) throws IOException {
            return withItemsAndTimers(slots, null);
        }

        int timer(String name) throws IOException {
            try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(tags))) {
                while (in.available() > 0) {
                    int kind = in.readUnsignedByte();
                    if (in.readUTF().equals(name) && kind == 2) return in.readUnsignedShort();
                    skipTag(in, kind, 0);
                }
            }
            return 0;
        }

        Container withItemsAndTimers(StackData[] slots, int[] timers) throws IOException {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes);
                 DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(tags))) {
                while (in.available() > 0) {
                    int start = tags.length - in.available();
                    int kind = in.readUnsignedByte();
                    String key = in.readUTF();
                    skipTag(in, kind, 0);
                    if (!key.equals("Items") && !key.equals("id") &&
                            (timers == null || !key.equals("BurnTime") && !key.equals("CookTime") && !key.equals("FuelTime")))
                        out.write(tags, start, tags.length - in.available() - start);
                }
                tag(out, 8, "id");
                out.writeUTF(id);
                if (timers != null) {
                    tag(out, 2, "BurnTime"); out.writeShort(timers[0]);
                    tag(out, 2, "CookTime"); out.writeShort(timers[1]);
                    tag(out, 2, "FuelTime"); out.writeShort(timers[2]);
                }
                tag(out, 9, "Items"); out.writeByte(10);
                int occupied = 0;
                for (StackData slot : slots) if (slot != null) occupied++;
                out.writeInt(occupied);
                for (int i = 0; i < slots.length; i++) {
                    StackData slot = slots[i];
                    if (slot == null) continue;
                    tag(out, 1, "Slot"); out.writeByte(i);
                    tag(out, 2, "id"); out.writeShort(slot.id);
                    tag(out, 1, "Count"); out.writeByte(slot.count);
                    tag(out, 2, "Damage"); out.writeShort(slot.metadata);
                    out.writeByte(0);
                }
            }
            return new Container(x, y, z, id, bytes.toByteArray());
        }

        void write(DataOutputStream out, boolean indev) throws IOException {
            if (indev) {
                tag(out, 3, "Pos"); out.writeInt(x | y << 10 | z << 20);
            } else {
                tag(out, 3, "x"); out.writeInt(x);
                tag(out, 3, "y"); out.writeInt(y);
                tag(out, 3, "z"); out.writeInt(z);
            }
            out.write(tags);
            out.writeByte(0);
        }
    }

    static java.util.List<Container> readContainers(Path source) throws IOException {
        if (!isMcLevel(source)) return java.util.Collections.emptyList();
        return readContainers(source, true);
    }

    static java.util.List<Container> readContainers(Path source, boolean indev) throws IOException {
        return readContainers(source, indev, null);
    }

    static java.util.List<Container> readContainers(Path source, boolean indev, String compound) throws IOException {
        java.util.List<Container> containers = new java.util.ArrayList<>();
        try (InputStream raw = Files.newInputStream(source);
             Capture capture = new Capture(new BufferedInputStream(new GZIPInputStream(raw)));
             DataInputStream in = new DataInputStream(capture)) {
            if (in.readUnsignedByte() != 10) return containers;
            String root = in.readUTF();
            if (compound == null && !root.equals(indev ? "MinecraftLevel" : "")) return containers;
            if (compound != null) {
                boolean found = false;
                for (int kind; (kind = in.readUnsignedByte()) != 0;) {
                    if (in.readUTF().equals(compound) && kind == 10) {
                        found = true;
                        break;
                    }
                    skipTag(in, kind, 0);
                }
                if (!found) throw new IOException("Missing " + compound + " in " + source);
            }
            for (int kind; (kind = in.readUnsignedByte()) != 0;) {
                String name = in.readUTF();
                if (kind != 9 || !name.equals("TileEntities")) {
                    skipTag(in, kind, 0);
                    continue;
                }
                int element = in.readUnsignedByte();
                int count = boundedLength(in.readInt(), 65535);
                if (count != 0 && element != 10) throw new IOException("Expected tile entity compounds");
                long retainedBytes = 0;
                for (int i = 0; i < count; i++) {
                    java.io.ByteArrayOutputStream tags = new java.io.ByteArrayOutputStream();
                    int pos = -1, x = 0, y = -1, z = 0;
                    String id = "";
                    while (true) {
                        capture.output = tags;
                        int start = tags.size();
                        int member = in.readUnsignedByte();
                        if (member == 0) {
                            capture.output = null;
                            byte[] payload = tags.toByteArray();
                            if ((indev ? pos >= 0 : y >= 0) && (id.equals("Chest") || id.equals("Furnace"))) {
                                retainedBytes += start;
                                if (retainedBytes > Wire.MAX_VOLUME) throw new IOException("Too much Indev container data");
                                containers.add(new Container(indev ? pos & 1023 : x,
                                    indev ? pos >>> 10 & 1023 : y, indev ? pos >>> 20 & 1023 : z,
                                    id, java.util.Arrays.copyOf(payload, start)));
                            }
                            break;
                        }
                        String key = in.readUTF();
                        if (member == 3 && (indev ? key.equals("Pos") :
                                key.equals("x") || key.equals("y") || key.equals("z"))) {
                            int value = in.readInt();
                            if (indev) pos = value;
                            else if (key.equals("x")) x = value;
                            else if (key.equals("y")) y = value;
                            else z = value;
                            byte[] prefix = tags.toByteArray();
                            tags.reset();
                            tags.write(prefix, 0, start);
                        } else if (member == 8 && key.equals("id")) id = in.readUTF();
                        else skipTag(in, member, 0);
                    }
                }
                return containers;
            }
        }
        return containers;
    }

    static final class Capture extends java.io.FilterInputStream {
        java.io.ByteArrayOutputStream output;
        Capture(InputStream input) { super(input); }

        @Override public int read() throws IOException {
            int value = in.read();
            if (value >= 0 && output != null) {
                checkSize(1);
                output.write(value);
            }
            return value;
        }

        @Override public int read(byte[] bytes, int offset, int length) throws IOException {
            int count = in.read(bytes, offset, length);
            if (count > 0 && output != null) {
                checkSize(count);
                output.write(bytes, offset, count);
            }
            return count;
        }

        @Override public long skip(long length) throws IOException {
            if (output == null) return in.skip(length);
            byte[] bytes = new byte[(int)Math.min(8192, length)];
            return Math.max(0, read(bytes, 0, bytes.length));
        }

        private void checkSize(int bytes) throws IOException {
            if (output.size() + bytes > 1024 * 1024) throw new IOException("Indev tile entity is too large");
        }
    }

    private static FiniteTerrain readMap(DataInputStream input) throws IOException {
        int width = 0, height = 0, length = 0;
        byte[] blocks = null, metadata = null;
        for (int kind; (kind = input.readUnsignedByte()) != 0;) {
            String name = input.readUTF();
            if (kind == 2 && name.equals("Width")) width = input.readShort();
            else if (kind == 2 && name.equals("Height")) height = input.readShort();
            else if (kind == 2 && name.equals("Length")) length = input.readShort();
            else if (kind == 7 && (name.equals("Blocks") || name.equals("Data"))) {
                byte[] values = new byte[boundedLength(input.readInt(), Wire.MAX_VOLUME)];
                input.readFully(values);
                if (name.equals("Blocks")) blocks = values;
                else metadata = values;
            } else skipTag(input, kind, 0);
        }
        if (blocks == null) throw new IOException("Missing Indev Blocks array");
        return new FiniteTerrain(width, height, length, blocks, metadata);
    }

    public static boolean isRubyDung(Path source) {
        return source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".dat")
            && LegacyTerrain.isRubyDung(source);
    }

    public static boolean isClassicVersionOne(Path source) {
        return isClassic(source, 1);
    }

    public static boolean isClassicVersionTwo(Path source) {
        return isClassic(source, 2);
    }

    private static boolean isClassic(Path source, int version) {
        if (!source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".dat")) return false;
        try (InputStream raw = Files.newInputStream(source);
             DataInputStream input = new DataInputStream(new GZIPInputStream(raw))) {
            return input.readInt() == 0x271bb788 && input.readUnsignedByte() == version;
        } catch (IOException invalid) {
            return false;
        }
    }

    public static void exportMcLevel(Path source, Path output) throws IOException {
        FiniteTerrain terrain = read(source);
        terrain.exportMcLevel(output, source.getFileName().toString(),
            isMcLevel(source) ? source : null);
    }

    public static void exportMcLevel(Path output, String name, int width, int height, int length, byte[] blocks)
            throws IOException {
        new FiniteTerrain(width, height, length, blocks).exportMcLevel(output, name, null);
    }

    private void exportMcLevel(Path output, String name, Path original) throws IOException {
        exportMcLevel(output, name, original, java.util.Collections.emptyList());
    }

    static void exportMcLevel(Path output, String name, int width, int height, int length, byte[] blocks,
                             java.util.List<Container> containers) throws IOException {
        new FiniteTerrain(width, height, length, blocks).exportMcLevel(output, name, null, containers);
    }

    private void exportMcLevel(Path output, String name, Path original, java.util.List<Container> containers)
            throws IOException {
        if (!output.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mclevel")) {
            throw new IOException("Export path must end in .mclevel");
        }
        if (width > Short.MAX_VALUE || height > Short.MAX_VALUE || length > Short.MAX_VALUE) {
            throw new IOException("World dimensions cannot be represented in .mclevel");
        }
        Path absolute = output.toAbsolutePath();
        if (Files.exists(absolute)) throw new IOException("Export already exists: " + output);
        Path temporary = Files.createTempFile(absolute.getParent(), "mclevel-", ".tmp");
        try {
            if (original != null) {
                Files.copy(original, temporary, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else {
                try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(temporary)))) {
                    writeMcLevel(out, name, containers);
                }
            }
            Files.move(temporary, absolute);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void writeMcLevel(DataOutputStream out, String name, java.util.List<Container> containers) throws IOException {
        tag(out, 10, "MinecraftLevel");
        tag(out, 10, "About");
        tag(out, 8, "Name"); out.writeUTF(name);
        tag(out, 8, "Author"); out.writeUTF("");
        tag(out, 4, "CreatedOn"); out.writeLong(System.currentTimeMillis());
        out.writeByte(0);
        tag(out, 10, "Environment");
        tag(out, 3, "SkyColor"); out.writeInt(0x99ccff);
        tag(out, 3, "FogColor"); out.writeInt(0xffffff);
        tag(out, 3, "CloudColor"); out.writeInt(0xffffff);
        tag(out, 1, "SkyBrightness"); out.writeByte(15);
        tag(out, 2, "CloudHeight"); out.writeShort(66);
        tag(out, 2, "SurroundingGroundHeight"); out.writeShort(30);
        tag(out, 2, "SurroundingWaterHeight"); out.writeShort(32);
        tag(out, 1, "SurroundingGroundType"); out.writeByte(2);
        tag(out, 1, "SurroundingWaterType"); out.writeByte(9);
        out.writeByte(0);
        tag(out, 10, "Map");
        tag(out, 2, "Width"); out.writeShort(width);
        tag(out, 2, "Height"); out.writeShort(height);
        tag(out, 2, "Length"); out.writeShort(length);
        tag(out, 7, "Blocks"); out.writeInt(blocks.length); out.write(blocks);
        tag(out, 7, "Data"); out.writeInt(blocks.length);
        if (metadata != null) out.write(metadata);
        else {
            byte[] zero = new byte[8192];
            for (int remaining = blocks.length; remaining > 0; remaining -= zero.length) {
                out.write(zero, 0, Math.min(remaining, zero.length));
            }
        }
        int x = width / 2, y = height - 1, z = length / 2;
        while (y > 0 && blocks[(y * length + z) * width + x] == 0) y--;
        tag(out, 9, "Spawn"); out.writeByte(2); out.writeInt(3);
        out.writeShort(x); out.writeShort(Math.min(Short.MAX_VALUE, y + 2)); out.writeShort(z);
        out.writeByte(0);
        tag(out, 9, "Entities"); out.writeByte(10); out.writeInt(0);
        tag(out, 9, "TileEntities"); out.writeByte(10); out.writeInt(containers.size());
        for (Container container : containers) container.write(out, true);
        out.writeByte(0);
    }

    private static void tag(DataOutputStream out, int kind, String name) throws IOException {
        out.writeByte(kind);
        out.writeUTF(name);
    }

    private static int volume(int width, int height, int length) throws IOException {
        long volume = (long) width * height * length;
        if (width < 1 || height < 1 || length < 1 || volume > Wire.MAX_VOLUME) {
            throw new IOException("Invalid finite world dimensions");
        }
        return (int) volume;
    }

    private static int boundedLength(int count, int maximum) throws IOException {
        if (count < 0 || count > maximum) throw new IOException("Invalid level array size " + count);
        return count;
    }

    static void skipTag(DataInputStream input, int kind, int depth) throws IOException {
        if (depth > 32) throw new IOException("Level tags are too deeply nested");
        switch (kind) {
            case 1: skip(input, 1); break;
            case 2: skip(input, 2); break;
            case 3: case 5: skip(input, 4); break;
            case 4: case 6: skip(input, 8); break;
            case 7: skip(input, boundedLength(input.readInt(), Wire.MAX_VOLUME)); break;
            case 8: skip(input, input.readUnsignedShort()); break;
            case 9:
                int itemKind = input.readUnsignedByte();
                int size = boundedLength(input.readInt(), Wire.MAX_VOLUME);
                for (int i = 0; i < size; i++) skipTag(input, itemKind, depth + 1);
                break;
            case 10:
                for (int member; (member = input.readUnsignedByte()) != 0;) {
                    skip(input, input.readUnsignedShort());
                    skipTag(input, member, depth + 1);
                }
                break;
            default: throw new IOException("Unknown Indev tag type " + kind);
        }
    }

    private static void skip(DataInputStream input, int count) throws IOException {
        while (count > 0) {
            int skipped = input.skipBytes(count);
            if (skipped == 0) {
                if (input.read() == -1) throw new EOFException();
                skipped = 1;
            }
            count -= skipped;
        }
    }
}
