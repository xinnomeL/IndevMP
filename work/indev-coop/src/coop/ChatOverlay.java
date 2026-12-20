package coop;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Deque;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

public final class ChatOverlay {
    private static final class Line {
        final String text;
        final int color;
        final long time = System.nanoTime();
        Line(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    private static final Deque<Line> lines = new ArrayDeque<>();
    private static Object inputScreen;
    private static final TextInput input = new TextInput(Wire.MAX_CHAT_LENGTH);
    private static boolean keyHeld;

    private ChatOverlay() {}

    static void tick(Object client) {
        Object active = Game.get(client, "f_70816363");
        boolean down = Keyboard.isCreated() && Keyboard.isKeyDown(Keyboard.KEY_T);
        if (down && !keyHeld && active == null) {
            try {
                inputScreen = Game.type(client, "C_85740840").getConstructor().newInstance();
                input.clear();
                Game.call(client, "m_52715402", inputScreen);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Opening chat", exception);
            }
        }
        keyHeld = down;
    }

    static void receive(String text) {
        receive(text, 0xffffff);
    }

    static void receive(String text, int color) {
        lines.addFirst(new Line(text, color));
        while (lines.size() > 20) lines.removeLast();
    }

    static void clear() {
        lines.clear();
        inputScreen = null;
        input.clear();
        keyHeld = false;
    }

    public static boolean isInput(Object screen) {
        return screen != null && screen == inputScreen;
    }

    public static boolean key(Object screen, char character, int key) {
        if (!isInput(screen)) return false;
        if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            String message = input.text().trim();
            if (key != Keyboard.KEY_ESCAPE && !message.isEmpty()) {
                if (message.equalsIgnoreCase("/world") || message.regionMatches(true, 0, "/world ", 0, 7)) {
                    Session.send(Wire.WORLD_REQUEST, out -> out.writeUTF(message.substring(6).trim()));
                } else {
                    Session.send(Wire.CHAT, out -> out.writeUTF(message));
                }
            }
            inputScreen = null;
            input.clear();
            Game.call(Game.get(screen, "f_78495264"), "m_52715402", (Object) null);
        } else {
            input.key(character, key);
        }
        return true;
    }

    public static void render(Object gui) {
        if (lines.isEmpty() && inputScreen == null) return;
        Object client = Game.get(gui, "f_18124716");
        Object font = Game.get(client, "f_21497584");
        try {
            int[] size = hudSize(client);
            int width = size[0], height = size[1];
            int y = height - 54;
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            try {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
                GL11.glDisable(GL11.GL_FOG);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                int rows = 0;
                for (Line line : lines) {
                    if (inputScreen == null && System.nanoTime() - line.time > 10_000_000_000L) continue;
                    List<String> wrapped = wrap(font, line.text, width - 10);
                    for (int i = wrapped.size() - 1; i >= 0 && rows < 10 && y >= 2; i--, rows++, y -= 10) {
                        drawLine(font, wrapped.get(i), y, line.color);
                    }
                    if (rows == 10 || y < 2) break;
                }
                if (inputScreen != null) {
                    input.draw(value -> (Integer) Game.call(font, "m_09235706", value),
                        (value, px, py, color) -> Game.call(font, "m_27673420", value, px, py, color),
                        "> ", 4, height - 41, width - 10, 0xffffff);
                }
            } finally {
                GL11.glPopAttrib();
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Drawing chat", exception);
        }
    }

    private static int[] hudSize(Object client) throws ReflectiveOperationException {
        int width = Game.integer(client, "f_31800787");
        int height = Game.integer(client, "f_74192110");
        if (!BuildProfile.CURRENT.usesCursorStack()) {
            // The original HUD scales to 240 units high in these snapshots.
            return new int[] { (int) ((long) width * 240 / Math.max(1, height)), 240 };
        }
        Object size = Game.type(client, "C_43718703").getConstructor(int.class, int.class)
            .newInstance(width, height);
        return new int[] {(Integer) Game.call(size, "m_39119333"), (Integer) Game.call(size, "m_16103615")};
    }

    private static List<String> wrap(Object font, String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        while (!text.isEmpty()) {
            int end = text.length();
            while (end > 1 && textWidth(font, text.substring(0, end)) > maxWidth) end--;
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > 0) end = space;
            }
            lines.add(text.substring(0, end));
            text = text.substring(end).trim();
        }
        return lines;
    }

    private static int textWidth(Object font, String text) {
        return (Integer) Game.call(font, "m_09235706", text);
    }

    private static void drawLine(Object font, String text, int y, int color) {
        Game.call(font, "m_27673420", text, 4, y, color);
    }
}
