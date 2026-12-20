package coop;

/** Stable entity kind IDs for the initial protocol. Class names stay with the Indev adapters. */
enum EntityKind {
    ITEM, PIG, SHEEP, ZOMBIE, SKELETON, SPIDER, CREEPER, GIANT, TNT, ARROW, PAINTING, HUMANOID, MINECART,
    SLIME, CHICKEN, GHAST, ZOMBIE_PIGMAN, BOAT, FIREBALL, FISHING_BOBBER;

    boolean isMob() {
        return this == HUMANOID || ordinal() >= PIG.ordinal() && ordinal() <= GIANT.ordinal() || isAlphaMob();
    }

    boolean isAlphaMob() { return ordinal() >= SLIME.ordinal() && ordinal() <= ZOMBIE_PIGMAN.ordinal(); }

    static boolean isRideable(int kind) { return kind == MINECART.ordinal() || kind == BOAT.ordinal(); }
}
