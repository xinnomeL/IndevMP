package coop;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

public final class TextInput {
    private final int limit;
    private final IntPredicate allowed;
    private String text = "";
    private int cursor, anchor;

    public TextInput(int limit) {
        this(limit, character -> character >= 32 && character < 127);
    }

    public TextInput(int limit, IntPredicate allowed) {
        this.limit = limit;
        this.allowed = allowed;
    }

    public static java.util.List<String> wrap(ToIntFunction<String> measure, String text, int width, int rows) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (text == null || width <= 0) return lines;
        text = text.replaceAll("\\s+", " ").trim();
        while (!text.isEmpty() && lines.size() < rows) {
            if (measure.applyAsInt(text) <= width) {
                lines.add(text);
                break;
            }
            boolean last = lines.size() == rows - 1;
            String suffix = last ? "..." : "";
            int end = 0;
            while (end < text.length() && measure.applyAsInt(text.substring(0, end + 1) + suffix) <= width) end++;
            if (end == 0) {
                if (last && measure.applyAsInt(suffix) <= width) lines.add(suffix);
                break;
            }
            int space = text.lastIndexOf(' ', end);
            if (space > 0) end = space;
            lines.add(text.substring(0, end) + suffix);
            text = text.substring(end).trim();
        }
        return lines;
    }

    public void setText(String value) {
        clear();
        replace(clean(value));
    }

    public String text() {
        return text;
    }

    void clear() {
        text = "";
        cursor = anchor = 0;
    }

    public boolean key(char character, int key) {
        boolean shift = down(Keyboard.KEY_LSHIFT) || down(Keyboard.KEY_RSHIFT);
        boolean shortcut = down(Keyboard.KEY_LCONTROL) || down(Keyboard.KEY_RCONTROL)
            || down(Keyboard.KEY_LMETA) || down(Keyboard.KEY_RMETA);
        if (shortcut) {
            switch (key) {
                case Keyboard.KEY_A: anchor = 0; cursor = text.length(); return true;
                case Keyboard.KEY_C: copy(false); return true;
                case Keyboard.KEY_X: copy(true); return true;
                case Keyboard.KEY_V: paste(); return true;
                default: break;
            }
        }
        switch (key) {
            case Keyboard.KEY_LEFT: move(Math.max(0, cursor - 1), shift); return true;
            case Keyboard.KEY_RIGHT: move(Math.min(text.length(), cursor + 1), shift); return true;
            case Keyboard.KEY_HOME: move(0, shift); return true;
            case Keyboard.KEY_END: move(text.length(), shift); return true;
            case Keyboard.KEY_BACK:
                if (cursor == anchor && cursor > 0) anchor--;
                replace("");
                return true;
            case Keyboard.KEY_DELETE:
                if (cursor == anchor && cursor < text.length()) anchor++;
                replace("");
                return true;
            default:
                if (!shortcut && allowed.test(character)) {
                    replace(Character.toString(character));
                    return true;
                }
                return false;
        }
    }

    private static boolean down(int key) {
        return Keyboard.isCreated() && Keyboard.isKeyDown(key);
    }

    private void move(int position, boolean selecting) {
        cursor = position;
        if (!selecting) anchor = cursor;
    }

    private void replace(String value) {
        int first = Math.min(cursor, anchor), end = Math.max(cursor, anchor);
        int room = limit - text.length() + end - first;
        if (value.length() > room) value = value.substring(0, room);
        text = text.substring(0, first) + value + text.substring(end);
        cursor = anchor = first + value.length();
    }

    private void copy(boolean cut) {
        if (cursor == anchor) return;
        try {
            String value = text.substring(Math.min(cursor, anchor), Math.max(cursor, anchor));
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(value), null);
            if (cut) replace("");
        } catch (RuntimeException ignored) {
            // Keep the selection when the clipboard is unavailable.
        }
    }

    private void paste() {
        try {
            Object contents = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if (contents instanceof String) {
                String clean = clean((String) contents);
                if (!clean.isEmpty()) replace(clean);
            }
        } catch (Exception ignored) {
            // Pasting is optional when no system clipboard is available.
        }
    }

    private String clean(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length() && result.length() < limit; i++) {
            char character = value.charAt(i);
            if (allowed.test(character)) result.append(character);
        }
        return result.toString();
    }

    public interface TextRenderer {
        void draw(String value, int x, int y, int color);
    }

    void draw(ToIntFunction<String> measure, TextRenderer render, String prefix, int x, int y, int width, int color) {
        draw(measure, render, prefix, x, y, width, color, true);
    }

    public void draw(ToIntFunction<String> measure, TextRenderer render, String prefix, int x, int y, int width, int color,
                     boolean caretVisible) {
        int first = 0;
        while (first < cursor && measure.applyAsInt(prefix + text.substring(first, cursor) + "_") > width) first++;
        int end = text.length();
        while (end > cursor && measure.applyAsInt(prefix + text.substring(first, end)) > width) end--;
        String visible = prefix + text.substring(first, end);
        int selectionStart = Math.max(first, Math.min(cursor, anchor));
        int selectionEnd = Math.min(end, Math.max(cursor, anchor));
        if (selectionStart < selectionEnd) {
            int left = x + measure.applyAsInt(prefix + text.substring(first, selectionStart));
            int right = x + measure.applyAsInt(prefix + text.substring(first, selectionEnd));
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glColor3f(.22f, .34f, .55f);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2i(left, y);
            GL11.glVertex2i(right, y);
            GL11.glVertex2i(right, y + 9);
            GL11.glVertex2i(left, y + 9);
            GL11.glEnd();
            GL11.glPopAttrib();
        }
        render.draw(visible, x, y, color);
        int caret = x + measure.applyAsInt(prefix + text.substring(first, cursor));
        if (caretVisible) render.draw("_", caret, y, color);
    }

}

