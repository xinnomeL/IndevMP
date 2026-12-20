package coop;

public final class ChunkOrder {
    private ChunkOrder() {}

    public static int compare(Object left, Object right, Object player) {
        float leftDistance = (Float) Game.call(left, "m_10836237", player);
        float rightDistance = (Float) Game.call(right, "m_10836237", player);
        return Float.compare(leftDistance, rightDistance);
    }

    public static int distanceOrder(Object comparator, Object left, Object right) {
        return compare(left, right, Game.get(comparator, "f_09328661"));
    }

    public static int rebuildOrder(Object comparator, Object left, Object right) {
        int visibility = Boolean.compare((Boolean) Game.get(left, "f_09460685"),
            (Boolean) Game.get(right, "f_09460685"));
        if (visibility != 0) return visibility;
        return compare(right, left, Game.get(comparator, "f_91616727"));
    }
}
