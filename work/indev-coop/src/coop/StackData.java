package coop;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

final class StackData {
    static final int SLOTS = 36;
    final int id, count, metadata;

    StackData(int id, int count, int metadata) {
        this.id = id;
        this.count = count;
        this.metadata = metadata;
    }

    static void write(DataOutput output, StackData value) throws IOException {
        if (value == null) {
            output.writeShort(-1);
        } else {
            output.writeShort(value.id);
            output.writeByte(value.count);
            output.writeShort(value.metadata);
        }
    }

    static StackData read(DataInput input) throws IOException {
        int id = input.readShort();
        if (id == -1) {
            return null;
        }
        int count = input.readUnsignedByte();
        int metadata = input.readUnsignedShort();
        int maximum = BuildProfile.CURRENT.usesCursorStack() ? 64 : 99;
        if (id < 0 || id > 511 || count == 0 || count > maximum) {
            throw new IOException("Invalid item stack");
        }
        return new StackData(id, count, metadata);
    }

    static StackData[] readInventory(DataInput input) throws IOException {
        StackData[] slots = new StackData[SLOTS];
        for (int slot = 0; slot < slots.length; slot++) {
            slots[slot] = read(input);
        }
        return slots;
    }

    boolean matches(int actualId, int actualCount, int actualMetadata) {
        return id == actualId && count == actualCount && metadata == actualMetadata;
    }
}
