package coop;

import java.io.IOException;

/** Shared dedicated-server terrain operations for infinite-world profiles. */
interface ChunkWorld extends ServerWorld {
    default long terrainSeed() { throw new UnsupportedOperationException(); }
    default boolean portalReady(Object player) { return false; }
    default void portalEntered(Object player) {}
    default Pose portalArrival(Pose source, double scale) throws IOException { throw new UnsupportedOperationException(); }
    default void rememberTravelHealth(String name, int health) {}
    default void prepareOverworldRespawn(String name) {}
    byte[] chunkPacket(int chunkX, int chunkZ) throws IOException;
    int blockAt(int x, int y, int z) throws IOException;
    default int blockMetadata(int x, int y, int z) { return 0; }
    default boolean chunkCached(int x, int z) { return true; }
    default boolean canStreamTerrain() { return true; }
    byte[] inventoryPacket(Object player) throws IOException;
    void acceptInventory(Object player, java.io.DataInputStream input) throws IOException;
    void reportDamage(Object player, int health);
    default java.util.List<byte[]> drainBlockChanges() throws IOException {
        return java.util.Collections.emptyList();
    }
}
