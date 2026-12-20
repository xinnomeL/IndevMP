package coop;

import java.lang.reflect.Constructor;
import java.util.List;

public final class ConnectMenu {
    private static final int MULTIPLAYER = 291;
    private static final int CONNECT = 292;
    private static final int CANCEL = 293;
    private static final int DISCONNECT = 294;
    private static final int RESPAWN = 295;
    private static final int CONFIRM_DISCONNECT = 296;
    private static final int CANCEL_DISCONNECT = 297;
    private static Object screen, startScreen;
    private static Object deathParent, deathConfirmation;
    private static final TextInput address = new TextInput(261);
    private static String error;

    private ConnectMenu() {}

    public static void init(Object title) {
        int width = Game.integer(title, "f_05230747");
        int height = Game.integer(title, "f_07021018");
        List<Object> buttons = buttons(title);
        if (screen == title) {
            buttons.clear();
            buttons.add(button(title, CONNECT, width / 2 - 100, height / 4 + 92, "Connect"));
            buttons.add(button(title, CANCEL, width / 2 - 100, height / 4 + 116, "Cancel"));
        } else {
            // The original tutorial button is disabled in this exact build.
            buttons.set(2, button(title, MULTIPLAYER, width / 2 - 100, height / 4 + 96, "Multi player"));
        }
    }

    public static boolean click(Object title, Object button) {
        int id = Game.integer(button, "f_92999450");
        if (id == MULTIPLAYER) {
            screen = title;
            error = null;
            init(title);
        } else if (id == CANCEL) {
            leave(title);
        } else if (id == CONNECT) {
            connect();
        } else {
            return false;
        }
        return true;
    }

    public static void openFromStart(Object client) {
        try {
            startScreen = Game.type(client, "C_55401126").getConstructor().newInstance();
            screen = startScreen;
            error = null;
            Game.call(client, "m_52715402", screen);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Opening Direct Connect", exception);
        }
    }

    public static void grabMouse(Object client) {
        Game.call(client, "m_57091929");
    }

    public static void initPause(Object pause) {
        if (pause == screen) {
            init(pause);
            return;
        }
        Object client = Game.get(pause, "f_78495264");
        if (Session.isGuestWorld(Game.get(client, Game.WORLD))) {
            int width = Game.integer(pause, "f_05230747");
            int height = Game.integer(pause, "f_07021018");
            List<Object> entries = buttons(pause);
            entries.subList(1, 4).clear();
            entries.add(1, button(pause, DISCONNECT, width / 2 - 100, height / 4 + 24, "Disconnect"));
        } else if (!BuildProfile.CURRENT.hasTitleScreen()) {
            int width = Game.integer(pause, "f_05230747");
            int height = Game.integer(pause, "f_07021018");
            buttons(pause).add(button(pause, MULTIPLAYER, width / 2 - 100, height / 4 + 96, "Multi player"));
        }
    }

    public static boolean clickPause(Object pause, Object button) {
        if (!BuildProfile.CURRENT.hasTitleScreen() && click(pause, button)) return true;
        if (Game.integer(button, "f_92999450") != DISCONNECT) {
            return false;
        }
        Session.leaveWorld(Game.get(pause, "f_78495264"));
        return true;
    }

    public static boolean initEarlyDeath(Object death) {
        if (!BuildProfile.CURRENT.usesPrototypeStacks()) return false;
        Object client = Game.get(death, "f_78495264");
        if (!Session.isGuestWorld(Game.get(client, Game.WORLD))) return false;
        initDeath(death);
        return true;
    }

    public static void initDeath(Object death) {
        Object client = Game.get(death, "f_78495264");
        if (!Session.isGuestWorld(Game.get(client, Game.WORLD))) return;
        List<Object> entries = buttons(death);
        entries.clear();
        int x = Game.integer(death, "f_05230747") / 2 - 100;
        int y = Game.integer(death, "f_07021018") / 4 + 72;
        entries.add(button(death, RESPAWN, x, y, "Respawn"));
        entries.add(button(death, DISCONNECT, x, y + 24, "Disconnect"));
    }

    public static boolean clickDeath(Object death, Object button) {
        int id = Game.integer(button, "f_92999450");
        if (id == RESPAWN) {
            Session.requestRespawn();
        } else if (id == DISCONNECT) {
            openDeathConfirmation(death);
        } else {
            return false;
        }
        return true;
    }

    private static void openDeathConfirmation(Object death) {
        try {
            deathConfirmation = Game.type(death, "C_85740840").getConstructor().newInstance();
            deathParent = death;
            Game.call(Game.get(death, "f_78495264"), "m_52715402", deathConfirmation);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Opening disconnect confirmation", exception);
        }
    }

    public static void clearDeathConfirmation() {
        deathConfirmation = null;
        deathParent = null;
    }

    public static void initConfirmation(Object screen) {
        if (screen != deathConfirmation) return;
        int x = Game.integer(screen, "f_05230747") / 2 - 100;
        int y = Game.integer(screen, "f_07021018") / 2;
        List<Object> entries = buttons(screen);
        entries.clear();
        entries.add(button(screen, CONFIRM_DISCONNECT, x, y, "Yes, disconnect"));
        entries.add(button(screen, CANCEL_DISCONNECT, x, y + 24, "Cancel"));
    }

    public static boolean confirmationClick(Object screen, Object button) {
        if (screen != deathConfirmation) return false;
        int id = Game.integer(button, "f_92999450");
        if (id == CONFIRM_DISCONNECT) {
            Session.leaveWorld(Game.get(screen, "f_78495264"));
        } else if (id == CANCEL_DISCONNECT) {
            confirmationBack(screen);
        }
        return true;
    }

    public static boolean confirmationBack(Object screen) {
        if (screen != deathConfirmation) return false;
        Object parent = deathParent;
        clearDeathConfirmation();
        Game.call(Game.get(screen, "f_78495264"), "m_52715402", parent);
        return true;
    }

    public static void drawDeathConfirmation(Object screen) {
        if (screen != deathConfirmation) return;
        Object font = Game.get(screen, "f_11884601");
        String question = "Disconnect from the server?";
        int width = (Integer) Game.call(font, "m_09235706", question);
        Game.call(font, "m_27673420", question, (Game.integer(screen, "f_05230747") - width) / 2,
            Game.integer(screen, "f_07021018") / 2 - 18, 0xffffff);
    }

    public static void drawConfirmationBackground(Object screen) {
        if (screen == deathConfirmation && !BuildProfile.CURRENT.usesFebruary02Engine()) Game.call(screen, "m_28963996");
    }

    public static boolean key(Object title, char character, int key) {
        if (title != screen) {
            return false;
        }
        if (key == 1) {
            leave(title);
        } else if (key == 28 || key == 156) {
            connect();
        } else if (address.key(character, key)) {
            error = null;
        }
        return true;
    }

    static void clearConnectScreen() {
        screen = null;
        startScreen = null;
    }

    public static void drawStartBackground(Object menu) {
        if (menu != startScreen) return;
        int width = Game.integer(menu, "f_05230747");
        int height = Game.integer(menu, "f_07021018");
        Game.call(menu, "m_58083806", 0, 0, width, height, 0xff000000, 0xff000000);
    }

    public static void render(Object title) {
        if (title != screen) {
            String status = Session.connectionStatus();
            if (status != null) {
                Object text = Game.get(title, "f_11884601");
                drawStatus(title, text, status, 8, Game.integer(title, "f_07021018") - 23, true);
            }
            return;
        }
        Object text = Game.get(title, "f_11884601");
        int x = Game.integer(title, "f_05230747") / 2 - 100;
        int y = Game.integer(title, "f_07021018") / 4;
        Game.call(text, "m_27673420", "IP or hostname, optional port", x, y + 51, 0xffffff);
        address.draw(value -> (Integer) Game.call(text, "m_09235706", value),
            (value, px, py, color) -> Game.call(text, "m_27673420", value, px, py, color), "> ", x, y + 64, 200, 0xffffa0);
        String status = error == null ? Session.connectionStatus() : error;
        drawStatus(title, text, status, Math.max(8, x), y + 76, false);
    }

    private static void drawStatus(Object screen, Object font, String status, int left, int y, boolean centered) {
        int screenWidth = Game.integer(screen, "f_05230747");
        java.util.function.ToIntFunction<String> measure = line -> (Integer) Game.call(font, "m_09235706", line);
        centered = centered || status != null && measure.applyAsInt(status) > screenWidth - left - 8;
        int width = screenWidth - (centered ? 16 : left + 8);
        for (String line : TextInput.wrap(measure, status, width, 2)) {
            int x = centered ? (screenWidth - measure.applyAsInt(line)) / 2 : left;
            Game.call(font, "m_27673420", line, x, y, 0xffffff);
            y += 8;
        }
    }

    private static void connect() {
        error = Session.directConnect(address.text());
    }

    private static void leave(Object title) {
        Session.cancelDirectConnect();
        screen = null;
        if (title == startScreen) {
            startScreen = null;
            Game.put(Game.get(title, "f_78495264"), "f_70816363", null);
        } else {
            Game.call(title, "m_41805697");
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> buttons(Object title) {
        return (List<Object>) Game.get(title, "f_78519977");
    }

    private static Object button(Object title, int id, int x, int y, String label) {
        try {
            Constructor<?> ctor = Game.type(title, "C_85125467")
                .getConstructor(int.class, int.class, int.class, String.class);
            return ctor.newInstance(id, x, y, label);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating Direct Connect buttons", exception);
        }
    }
}
