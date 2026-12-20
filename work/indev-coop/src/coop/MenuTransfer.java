package coop;

/** Ordinary cursor/slot transfers, shared independently of a game's inventory implementation. */
final class MenuTransfer {
    final StackData slot, cursor;

    private MenuTransfer(StackData slot, StackData cursor) {
        this.slot = slot;
        this.cursor = cursor;
    }

    static MenuTransfer click(StackData slot, StackData cursor, boolean right, boolean output, int limit) {
        if (cursor == null) {
            if (slot == null) return new MenuTransfer(null, null);
            int take = right && !output ? (slot.count + 1) / 2 : slot.count;
            return new MenuTransfer(count(slot, slot.count - take), count(slot, take));
        }
        if (output) {
            if (same(slot, cursor) && slot.count + cursor.count <= limit) {
                return new MenuTransfer(null, count(cursor, cursor.count + slot.count));
            }
            return new MenuTransfer(slot, cursor);
        }
        if (slot == null || same(slot, cursor)) {
            int already = slot == null ? 0 : slot.count;
            int amount = Math.max(0, Math.min(limit - already, right ? 1 : cursor.count));
            return new MenuTransfer(count(cursor, already + amount), count(cursor, cursor.count - amount));
        }
        return right || cursor.count > limit ? new MenuTransfer(slot, cursor) : new MenuTransfer(cursor, slot);
    }

    static boolean same(StackData a, StackData b) {
        return a != null && b != null && a.id == b.id && a.metadata == b.metadata;
    }

    static StackData count(StackData item, int size) {
        return size == 0 ? null : new StackData(item.id, size, item.metadata);
    }
}
