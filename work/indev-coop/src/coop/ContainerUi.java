package coop;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.List;

final class ContainerUi {
    private static final MenuKind[] KINDS = MenuKind.values();
    private int nextToken = 1;
    private int token;
    private Object screen;
    private Object[] chestContents;
    private Object furnace;

    void tick(Object client) {
        Object active = Game.get(client, "f_70816363");
        if (screen != null && screen != active) {
            int closing = token;
            Session.send(Wire.MENU_CLOSE, out -> out.writeInt(closing));
            clear();
        }
        if (token != 0 || active == null) return;
        if (BuildProfile.CURRENT.hasPortableCrafting()) {
            if (active.getClass() == Game.type(client, "C_28000924")) {
                screen = active;
                request(true, Wire.PORTABLE_CRAFTING, 0, 0);
                return;
            }
        }
        boolean inventory = BuildProfile.CURRENT.inventoryExtraSlots() == 4
            ? active.getClass() == Game.type(client, "C_87711245")
            : Game.type(client, "C_85589673").isInstance(active);
        if (inventory) {
            screen = active;
            request(true, 0, 0, 0);
        }
    }

    void request(boolean personal, int x, int y, int z) {
        if (token != 0) return;
        int request = nextToken++;
        token = request;
        Session.send(Wire.MENU_OPEN, out -> {
            out.writeInt(request);
            out.writeBoolean(personal);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
        });
    }

    void receive(Object client, Object world, DataInputStream input) throws IOException {
        int reply = input.readInt();
        int id = input.readUnsignedByte();
        if (id >= KINDS.length) throw new IOException("Invalid menu type");
        if (reply != token || reply == 0) return;
        MenuKind kind = KINDS[id];
        if (kind == MenuKind.NONE) {
            if (screen != null && Game.get(client, "f_70816363") == screen) {
                Game.put(screen, "f_33150667", BuildProfile.CURRENT.usesIndexedInventory() ? -1 : null);
                Game.call(client, "m_52715402", (Object) null);
            }
            clear();
            return;
        }

        int count = input.readUnsignedByte();
        if (!validSize(kind, count)) throw new IOException("Invalid menu size");
        StackData cursor = StackData.read(input);
        StackData[] contents = new StackData[count];
        for (int i = 0; i < count; i++) contents[i] = StackData.read(input);
        int selectedSlot = BuildProfile.CURRENT.usesCursorStack() ? Wire.NO_MENU_SLOT : input.readUnsignedByte();
        int fuel = kind == MenuKind.FURNACE ? input.readUnsignedShort() : 0;
        int totalFuel = kind == MenuKind.FURNACE ? input.readUnsignedShort() : 0;
        int cook = kind == MenuKind.FURNACE ? input.readUnsignedShort() : 0;
        if (input.available() != 0) throw new IOException("Unexpected menu data");

        if (screen == null) {
            if (kind == MenuKind.PERSONAL) return;
            Object player = Game.get(client, Game.PLAYER);
            Object inventory = Game.get(player, "f_29439708");
            screen = create(world, inventory, kind, count);
            Game.call(client, "m_52715402", screen);
        }
        List<?> slots = (List<?>) Game.get(screen, "f_76651046");
        if (slots.size() != count + StackData.SLOTS) throw new IOException("Unexpected native menu layout");
        // Crafting-grid setters call the native preview callback. Apply the authoritative result last.
        for (int i = count - 1; i >= 0; i--) {
            Object slot = slots.get(i);
            int slotId = Game.integer(slot, "f_60588095");
            if (BuildProfile.CURRENT.usesIndexedInventory()) {
                Object inventory = Game.get(Game.get(client, Game.PLAYER), "f_29439708");
                ((Object[]) Game.get(inventory, "f_35249023"))[slotId] = item(world, contents[i]);
            } else {
                Object inventory = Game.get(slot, "f_76989145");
                Game.call(inventory, "m_33431716", slotId, item(world, contents[i]));
            }
        }
        if (BuildProfile.CURRENT.usesCursorStack()) {
            Game.put(screen, "f_33150667", item(world, cursor));
        } else {
            if (selectedSlot != Wire.NO_MENU_SLOT && selectedSlot >= slots.size()) {
                throw new IOException("Invalid selected inventory slot");
            }
            Object selection = selectedSlot == Wire.NO_MENU_SLOT ? null : slots.get(selectedSlot);
            if (BuildProfile.CURRENT.usesIndexedInventory()) {
                Game.put(screen, "f_33150667", selection == null ? -1 : Game.integer(selection, "f_60588095"));
            } else {
                Game.put(screen, "f_33150667", selection);
            }
        }
        if (kind == MenuKind.FURNACE) {
            Game.put(furnace, "f_12527950", fuel);
            Game.put(furnace, "f_46600590", totalFuel);
            Game.put(furnace, "f_41914682", cook);
        }
    }

    boolean click(Object clicked, int x, int y, int button) {
        if (clicked == screen && token != 0 && (button == 0 || button == 1)) {
            List<?> slots = (List<?>) Game.get(screen, "f_76651046");
            for (int i = 0; i < slots.size(); i++) {
                if (!(Boolean) Game.call(slots.get(i), "m_40929230", x, y)) continue;
                sendClick(i, button);
                return true;
            }
            if (!BuildProfile.CURRENT.usesCursorStack() && button == 0) {
                int width = BuildProfile.CURRENT.usesIndexedInventory() ? 176 : Game.integer(screen, "f_99871233");
                int left = (Game.integer(screen, "f_05230747") - width) / 2;
                int height = BuildProfile.CURRENT.usesIndexedInventory() ? 184 : Game.integer(screen, "f_73003637");
                int top = (Game.integer(screen, "f_07021018") - height) / 2;
                if (x < left || y < top || x >= left + width || y >= top + width) sendClick(Wire.NO_MENU_SLOT, button);
            }
        }
        return true;
    }

    private void sendClick(int slot, int button) {
        int current = token;
        Session.send(Wire.MENU_CLICK, out -> {
            out.writeInt(current);
            out.writeByte(slot);
            out.writeBoolean(button == 1);
        });
    }

    void clear() {
        token = 0;
        screen = null;
        chestContents = null;
        furnace = null;
    }

    private static boolean validSize(MenuKind kind, int count) {
        switch (kind) {
            case PERSONAL: return count == BuildProfile.CURRENT.inventoryExtraSlots();
            case CRAFTING: return count == 10;
            case FURNACE: return BuildProfile.CURRENT.furnaces && count == 3;
            case CHEST: return count >= 9 && count <= 108 && count % 9 == 0;
            default: return false;
        }
    }

    private Object create(Object world, Object inventory, MenuKind kind, int count) {
        try {
            if (kind == MenuKind.CRAFTING) {
                return Game.type(world, "C_28000924").getConstructor(inventory.getClass()).newInstance(inventory);
            }
            if (kind == MenuKind.FURNACE) {
                Class<?> tile = Game.type(world, "C_53504297");
                furnace = tile.getConstructor().newInstance();
                return Game.type(world, "C_21951175").getConstructor(inventory.getClass(), tile)
                    .newInstance(inventory, furnace);
            }
            Class<?> type = Game.type(world, "C_43616774");
            chestContents = new Object[count];
            Object chest = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "m_54518913": return count;
                    case "m_03432210": return count > 36 ? "Large chest" : "Chest";
                    case "m_48421899": return 64;
                    case "m_87969967": return chestContents[(Integer) args[0]];
                    case "m_33431716": chestContents[(Integer) args[0]] = args[1]; return null;
                    default: return null;
                }
            });
            return Game.type(world, "C_80147496").getConstructor(type, type).newInstance(inventory, chest);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Opening the server's " + kind + " menu", exception);
        }
    }

    private static Object item(Object world, StackData stack) {
        return stack == null ? null : Game.itemStack(world, stack);
    }
}
