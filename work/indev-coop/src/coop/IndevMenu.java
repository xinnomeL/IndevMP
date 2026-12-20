package coop;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

interface WorldMenu {
    int token();
    void click(int index, boolean right);
    byte[] snapshot() throws IOException;
}

final class IndevMenu implements WorldMenu {
    private static final int[] CHEST_DX = {-1, 1, 0, 0};
    private static final int[] CHEST_DZ = {0, 0, -1, 1};
    private static final Class<?>[] POINT = {int.class, int.class, int.class};
    final MenuKind kind;
    final int token;
    private final NativeIndev game;
    private final Object world, player, tile, container;
    private final int x, y, z, extra;
    private final StackData[] grid;
    private StackData cursor;
    private int selectedSlot = Wire.NO_MENU_SLOT;

    static IndevMenu open(NativeIndev game, Object world, Object player, int token, boolean personal,
                          int x, int y, int z) {
        if (personal) {
            if (BuildProfile.CURRENT.hasPortableCrafting() && x == Wire.PORTABLE_CRAFTING) {
                return new IndevMenu(game, world, player, token, MenuKind.CRAFTING, -1, 0, 0, null, null, 10);
            }
            int slots = BuildProfile.CURRENT.inventoryExtraSlots();
            return new IndevMenu(game, world, player, token, MenuKind.PERSONAL, x, y, z, null, null, slots);
        }
        if (BuildProfile.CURRENT.usesIndexedInventory()) return null;
        int block = block(game, world, x, y, z);
        if (block == 58 && BuildProfile.CURRENT.usesCursorStack() && !BuildProfile.CURRENT.hasPortableCrafting()) {
            return new IndevMenu(game, world, player, token, MenuKind.CRAFTING, x, y, z, null, null, 10);
        }
        if (block != 54 && !BuildProfile.CURRENT.isFurnace(block)) return null;
        Object tile = game.call(world, "j", POINT, x, y, z);
        if (tile == null) return null;
        if (block != 54) {
            return new IndevMenu(game, world, player, token, MenuKind.FURNACE, x, y, z, tile, tile, 3);
        }
        if ((Boolean) game.call(world, "b", POINT, x, y + 1, z)) return null;
        Object chest = tile;
        for (int i = 0; i < CHEST_DX.length; i++) {
            int nx = x + CHEST_DX[i], nz = z + CHEST_DZ[i];
            if (block(game, world, nx, y, nz) != 54) continue;
            if ((Boolean) game.call(world, "b", POINT, nx, y + 1, nz)) return null;
            Object other = game.call(world, "j", POINT, nx, y, nz);
            if (other == null) return null;
            Class<?> inventory = game.type("net.minecraft.a.b");
            chest = game.create("net.minecraft.a.a", new Class<?>[] {String.class, inventory, inventory},
                "Large chest", i % 2 == 0 ? other : tile, i % 2 == 0 ? tile : other);
            break;
        }
        return new IndevMenu(game, world, player, token, MenuKind.CHEST, x, y, z, tile, chest,
            (Integer) game.call(chest, "a", new Class<?>[0]));
    }

    private IndevMenu(NativeIndev game, Object world, Object player, int token, MenuKind kind,
                      int x, int y, int z, Object tile, Object container, int extra) {
        this.game = game;
        this.world = world;
        this.player = player;
        this.token = token;
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.z = z;
        this.tile = tile;
        this.container = container;
        this.extra = extra;
        grid = new StackData[kind == MenuKind.PERSONAL && extra == 9 ? 4 : kind == MenuKind.CRAFTING ? 9 : 0];
    }

    boolean usable(Pose pose) {
        if (kind == MenuKind.PERSONAL || kind == MenuKind.CRAFTING && x < 0) return true;
        if (pose == null || pose.distanceSquared(x + .5f, y + .5f, z + .5f) > 64) return false;
        int id = block(game, world, x, y, z);
        if (kind == MenuKind.CRAFTING) return id == 58;
        if (kind == MenuKind.CHEST && id != 54 || kind == MenuKind.FURNACE && !BuildProfile.CURRENT.isFurnace(id)) return false;
        // Re-check both chest halves before accepting a click. Either half may have been removed or blocked.
        if (kind == MenuKind.CHEST) {
            IndevMenu current = open(game, world, player, token, false, x, y, z);
            if (current == null || current.extra != extra) return false;
            if (container != tile && (game.get(container, "b") != game.get(current.container, "b")
                    || game.get(container, "c") != game.get(current.container, "c"))) return false;
        }
        return game.call(world, "j", POINT, x, y, z) == tile;
    }

    @Override public int token() { return token; }

    @Override public void click(int index, boolean right) {
        if (!BuildProfile.CURRENT.usesCursorStack()) {
            if (!right) clickSelectedSlot(index);
            return;
        }
        if (index < 0 || index >= extra + StackData.SLOTS) return;
        StackData slot = get(index);
        int armorSlot = armorSlot(index);
        boolean armor = armorSlot >= 0;
        if (armor && BuildProfile.CURRENT.separateArmor && cursor != null && !armorFits(cursor, armorSlot)) return;
        boolean recipe = grid.length != 0 && index == 0;
        boolean output = recipe || kind == MenuKind.FURNACE && index == 2;
        if (output && slot == null) return;
        int limit = armor && BuildProfile.CURRENT.separateArmor ? 1 : limit(output ? slot : cursor);
        MenuTransfer change = MenuTransfer.click(slot, cursor, right, output, limit);
        if (recipe) {
            if (change.slot == null && change.cursor != cursor) {
                for (int i = 0; i < grid.length; i++) {
                    if (grid[i] != null) {
                        grid[i] = BuildProfile.CURRENT == BuildProfile.JANUARY_28_2304
                            ? null : MenuTransfer.count(grid[i], grid[i].count - 1);
                    }
                }
            }
        } else {
            put(index, change.slot);
        }
        cursor = change.cursor;
    }

    private void clickSelectedSlot(int index) {
        if (index == Wire.NO_MENU_SLOT) {
            if (selectedSlot != Wire.NO_MENU_SLOT) {
                StackData selected = get(selectedSlot);
                if (selected != null) {
                    put(selectedSlot, MenuTransfer.count(selected, selected.count - 1));
                    game.drop(player, game.stack(selected.id, 1, selected.metadata));
                }
                if (get(selectedSlot) == null) selectedSlot = Wire.NO_MENU_SLOT;
            }
            return;
        }
        if (index < 0 || index >= extra + StackData.SLOTS) return;
        if (index == selectedSlot) {
            selectedSlot = Wire.NO_MENU_SLOT;
            return;
        }
        StackData target = get(index);
        if (selectedSlot == Wire.NO_MENU_SLOT) {
            if (target != null) selectedSlot = index;
            return;
        }
        put(index, get(selectedSlot));
        put(selectedSlot, target);
        if (target == null) selectedSlot = Wire.NO_MENU_SLOT;
    }

    @Override public byte[] snapshot() throws IOException {
        return DedicatedServer.frame(Wire.MENU_STATE, out -> {
            out.writeInt(token);
            out.writeByte(kind.ordinal());
            out.writeByte(extra);
            StackData.write(out, cursor);
            for (int i = 0; i < extra; i++) StackData.write(out, get(i));
            if (!BuildProfile.CURRENT.usesCursorStack()) out.writeByte(selectedSlot);
            if (kind == MenuKind.FURNACE) {
                out.writeShort(game.integer(tile, "f"));
                out.writeShort(game.integer(tile, "g"));
                out.writeShort(game.integer(tile, "h"));
            }
        });
    }

    List<StackData> held() {
        List<StackData> pending = new ArrayList<>();
        if (cursor != null) pending.add(cursor);
        for (StackData item : grid) if (item != null) pending.add(item);
        return pending;
    }

    private StackData get(int index) {
        if (index >= extra) return game.stackData(game.slots(player)[playerIndex(index - extra)]);
        int armor = armorSlot(index);
        if (armor >= 0) return game.stackData(game.gearInventory(player)[game.gearIndex(3 - armor)]);
        if (grid.length != 0) return index == 0 ? recipe() : grid[index - 1];
        return game.stackData(game.call(container, "a", new Class<?>[] {int.class}, index));
    }

    private void put(int index, StackData stack) {
        if (index >= extra) {
            game.slots(player)[playerIndex(index - extra)] = game.nativeStack(stack);
        } else if (armorSlot(index) >= 0) {
            game.gearInventory(player)[game.gearIndex(3 - armorSlot(index))] = game.nativeStack(stack);
        } else if (grid.length != 0) {
            grid[index - 1] = stack;
        } else {
            game.call(container, "a", new Class<?>[] {int.class, game.stackType}, index, game.nativeStack(stack));
        }
    }

    private int armorSlot(int index) {
        if (kind != MenuKind.PERSONAL || index >= extra) return -1;
        return index - (extra - 4);
    }

    private boolean armorFits(StackData item, int slot) {
        Object nativeItem = game.call(game.nativeStack(item), "a", new Class<?>[0]);
        return game.type("net.minecraft.a.b.j").isInstance(nativeItem) && game.integer(nativeItem, "as") == slot;
    }

    private StackData recipe() {
        int[] ingredients = new int[9];
        java.util.Arrays.fill(ingredients, -1);
        int width = grid.length == 4 ? 2 : 3;
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] != null) ingredients[i / width * 3 + i % width] = grid[i].id;
        }
        Class<?> recipes = game.type("net.minecraft.a.b.a.f");
        if (BuildProfile.CURRENT == BuildProfile.JANUARY_28_2304) {
            return game.stackData(game.callStatic(recipes, "a", new Class<?>[] {int[].class}, ingredients));
        }
        Object manager = game.callStatic(recipes, "a", new Class<?>[0]);
        return game.stackData(game.call(manager, "a", new Class<?>[] {int[].class}, ingredients));
    }

    private int limit(StackData stack) {
        if (stack == null) return 64;
        Object item = game.call(game.nativeStack(stack), "a", new Class<?>[0]);
        return Math.min(64, (Integer) game.call(item, "c", new Class<?>[0]));
    }

    private static int playerIndex(int position) {
        return (position + 9) % StackData.SLOTS;
    }

    private static int block(NativeIndev game, Object world, int x, int y, int z) {
        return (Integer) game.call(world, "a", POINT, x, y, z);
    }
}
