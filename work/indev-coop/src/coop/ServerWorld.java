package coop;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** World and player operations used by the shared dedicated server. */
interface ServerWorld {
    byte[] snapshot() throws IOException;
    byte[] blocks();
    byte[] blockData();
    void save() throws IOException;
    default void checkpoint() throws IOException { save(); }
    void tick() throws IOException;
    Object join(String name);
    void leave(String name);
    Pose location(String name);
    void remember(String name, Pose pose);
    int editableIndex(int x, int y, int z);
    void edit(Object player, int x, int y, int z, int index, int expected, int block, int slot, int face) throws IOException;

    default void position(Object player, Pose pose) {}
    default void selectedSlot(Object player, int slot) {}
    default void position(Object player, Pose pose, float[] bounds) {}
    default void setNetworkId(Object player, int id) {}
    default void interactMinecart(Object player, Pose eye) {}
    default Pose mountedPose(Object player) { return null; }
    default void playerVelocity(Object player, float x, float y, float z) {}
    default void writeHurt(Object player, DataOutputStream out) throws IOException {}
    default IndevWorld.PlayerItems playerItems(String name) { return null; }
    default void storePlayerItems(String name, IndevWorld.PlayerItems items) {}
    default WorldMenu openMenu(String name, int token, boolean personal, int x, int y, int z, Pose pose) { return null; }
    default WorldMenu menu(String name, Pose pose) { return null; }
    default void closeMenu(String name) {}
    default StackData[] inventory(Object player) { return new StackData[0]; }
    default byte[] customInventory(Object player) throws IOException { return null; }
    default void reportSurvivalDamage(Object player, int health) {}
    default StackData[] armor(Object player) { return new StackData[4]; }
    default int give(Object player, int id, int count, int metadata) { return 0; }
    default int hitPoints(Object player) { return 20; }
    default int air(Object player) { return 300; }
    default int fire(Object player) { return 0; }
    default boolean aimedAtEntity(Object player, Pose pose) { return false; }
    default boolean aimedAtEntity(Object player, Pose pose, int x, int y, int z) {
        return aimedAtEntity(player, pose);
    }
    default List<IndevWorld.Pickup> collect(Object player, float[] bounds) { return Collections.emptyList(); }
    default List<byte[]> drainSounds() { return Collections.emptyList(); }
    default byte[] drainExplosionParticles() throws IOException { return null; }
    default byte[] steves() throws IOException { return null; }
    default void spawnSteve(Pose pose) throws IOException {}
    default byte[] entities() throws IOException { return DedicatedServer.frame(Wire.ENTITIES, out -> out.writeShort(0)); }
    default List<TrackedEntity> trackedEntities() throws IOException { return Collections.emptyList(); }

    final class TrackedEntity {
        final int id;
        final float x, y, z;
        final byte[] state;

        TrackedEntity(int id, float x, float y, float z, byte[] state) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.z = z;
            this.state = state;
        }
    }
    default byte[] clock() throws IOException { throw new IOException("This build has no world clock"); }
    default void drop(Object player, int slot) {}
    default void swap(Object player, int from, int to) {}
    default void attack(Object player, Pose pose, int slot) {}
    default void died(String name, Object player) {}
    default Pose respawn(String name, Object player) { return location(name); }
    default void useHeldItem(Object player, int slot) {}
    default void useItemOnBlock(Object player, int slot, int x, int y, int z, int face) {}
}
