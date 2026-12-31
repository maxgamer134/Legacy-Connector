package legacyconnector.v1_7_10.net.minecraft.client.gui;

/**
 * 1.7.10's single-line text box: text, a caret, a selection, the clipboard keys, focus and scrolling of a text wider than the box. Key codes are LWJGL 2's
 * (see {@code org.lwjgl.input.Keyboard}); mods feed it through {@link #textboxKeyTyped}.
 */
public class GuiTextField extends Gui {
    private final FontRenderer fontRenderer;
    public int xPosition;
    public int yPosition;
    public int width;
    public int height;
    private String text = "";
    private int maxStringLength = 32;
    private int cursorCounter;
    private boolean enableBackgroundDrawing = true;
    private boolean canLoseFocus = true;
    private boolean isFocused;
    private boolean isEnabled = true;
    private int lineScrollOffset;
    private int cursorPosition;
    private int selectionEnd;
    private int enabledColor = 14737632;
    private int disabledColor = 7368816;
    private boolean visible = true;

    public GuiTextField(FontRenderer fontRenderer, int x, int y, int width, int height) {
        this.fontRenderer = fontRenderer;
        this.xPosition = x;
        this.yPosition = y;
        this.width = width;
        this.height = height;
    }

    public void updateCursorCounter() {
        ++cursorCounter;
    }

    public void setText(String text) {
        if (text == null) text = "";
        this.text = text.length() > maxStringLength ? text.substring(0, maxStringLength) : text;
        setCursorPositionEnd();
    }

    public String getText() {
        return text;
    }

    public String getSelectedText() {
        int i = Math.min(cursorPosition, selectionEnd);
        int j = Math.max(cursorPosition, selectionEnd);
        return text.substring(i, j);
    }

    private static boolean isAllowedCharacter(char c) {
        return c != 167 && c >= ' ' && c != 127;
    }

    private static String filterAllowedCharacters(String input) {
        StringBuilder sb = new StringBuilder();
        for (char c : input.toCharArray()) if (isAllowedCharacter(c)) sb.append(c);
        return sb.toString();
    }

    public void writeText(String textToWrite) {
        if (textToWrite == null) return;
        String out = "";
        String filtered = filterAllowedCharacters(textToWrite);
        int i = Math.min(cursorPosition, selectionEnd);
        int j = Math.max(cursorPosition, selectionEnd);
        int k = maxStringLength - text.length() - (i - j);
        if (!text.isEmpty()) out = out + text.substring(0, i);
        int l;
        if (k < filtered.length()) {
            out = out + filtered.substring(0, k);
            l = k;
        } else {
            out = out + filtered;
            l = filtered.length();
        }
        if (!text.isEmpty() && j < text.length()) out = out + text.substring(j);
        if (!mcc$accepts(out)) return;
        text = out;
        moveCursorBy(i - selectionEnd + l);
    }

    public void deleteFromCursor(int num) {
        if (text.isEmpty()) return;
        if (selectionEnd != cursorPosition) {
            writeText("");
            return;
        }
        boolean back = num < 0;
        int i = back ? cursorPosition + num : cursorPosition;
        int j = back ? cursorPosition : cursorPosition + num;
        i = Math.max(0, i);
        j = Math.min(text.length(), j);
        String out = text.substring(0, i) + text.substring(j);
        text = out;
        if (back) moveCursorBy(num);
    }

    public void deleteWords(int num) {
        if (text.isEmpty()) return;
        if (selectionEnd != cursorPosition) writeText("");
        else deleteFromCursor(getNthWordFromCursor(num) - cursorPosition);
    }

    public void moveCursorBy(int num) {
        setCursorPosition(selectionEnd + num);
    }

    public void setCursorPosition(int pos) {
        cursorPosition = Math.max(0, Math.min(text.length(), pos));
        setSelectionPos(cursorPosition);
    }

    public void setCursorPositionZero() {
        setCursorPosition(0);
    }

    public void setCursorPositionEnd() {
        setCursorPosition(text.length());
    }

    /** The other end of the selection (the cursor's position when nothing is selected). */
    public int getSelectionEnd() {
        return selectionEnd;
    }

    /** Position of the start of the {@code n}th word from the cursor (negative n: backwards). */
    public int getNthWordFromCursor(int n) {
        return getNthWordFromPos(n, cursorPosition);
    }

    /** 1.7.10's {@code func_146197_a}: the position {@code n} words from {@code pos}; {@code skipSpaces} moves past the spaces after a word. */
    public int func_146197_a(int n, int pos, boolean skipSpaces) {
        int p = pos;
        boolean back = n < 0;
        for (int k = Math.abs(n); k > 0; k--) {
            if (!back) {
                int len = text.length();
                p = text.indexOf(' ', p);
                if (p == -1) p = len;
                else while (skipSpaces && p < len && text.charAt(p) == ' ') p++;
            } else {
                while (skipSpaces && p > 0 && text.charAt(p - 1) == ' ') p--;
                while (p > 0 && text.charAt(p - 1) != ' ') p--;
            }
        }
        return p;
    }

    public int getNthWordFromPos(int n, int pos) {
        int p = Math.max(0, Math.min(text.length(), pos));
        boolean back = n < 0;
        for (int k = Math.abs(n); k > 0; k--) {
            if (back) {
                while (p > 0 && text.charAt(p - 1) == ' ') p--;
                while (p > 0 && text.charAt(p - 1) != ' ') p--;
            } else {
                int len = text.length();
                while (p < len && text.charAt(p) != ' ') p++;
                while (p < len && text.charAt(p) == ' ') p++;
            }
        }
        return p;
    }

    public int getCursorPosition() {
        return cursorPosition;
    }

    /** Whether Ctrl (or Shift) is held; no key is without a window. */
    private static boolean mcc$down(boolean ctrl) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && mc.getWindow() != null && (ctrl ? GuiScreen.isCtrlKeyDown() : GuiScreen.isShiftKeyDown());
    }

    public boolean textboxKeyTyped(char c, int keyCode) {
        if (!isFocused) return false;
        // GLFW delivers the physical key before its character. Reserve container shortcuts now, then insert text on charTyped.
        if (visible && isEnabled && c == '\0' && keyCode != 0) {
            legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.mcc$markTextInput();
        }
        boolean ctrl = mcc$down(true), shift = mcc$down(false);
        // the control character 1.7.10 got with the key, or the physical key while Ctrl is held
        boolean combo = ctrl && !shift && c == '\0' && !net.minecraft.client.gui.screens.Screen.hasAltDown(); // AltGr counts as Ctrl+Alt
        if (c == 1 || combo && keyCode == 30) { // Ctrl+A
            setCursorPositionEnd();
            setSelectionPos(0);
            return true;
        } else if (c == 3 || combo && keyCode == 46) { // Ctrl+C
            GuiScreen.setClipboardString(getSelectedText());
            return true;
        } else if (c == 22 || combo && keyCode == 47) { // Ctrl+V
            if (isEnabled) writeText(GuiScreen.getClipboardString());
            return true;
        } else if (c == 24 || combo && keyCode == 45) { // Ctrl+X
            GuiScreen.setClipboardString(getSelectedText());
            if (isEnabled) writeText("");
            return true;
        }
        switch (keyCode) {
            case 14 -> { // backspace
                if (isEnabled) {
                    if (ctrl) deleteWords(-1);
                    else deleteFromCursor(-1);
                }
                return true;
            }
            case 199 -> { // home
                if (shift) setSelectionPos(0);
                else setCursorPositionZero();
                return true;
            }
            case 203 -> { // left
                if (shift) setSelectionPos(ctrl ? getNthWordFromPos(-1, selectionEnd) : selectionEnd - 1);
                else if (ctrl) setCursorPosition(getNthWordFromCursor(-1));
                else moveCursorBy(-1);
                return true;
            }
            case 205 -> { // right
                if (shift) setSelectionPos(ctrl ? getNthWordFromPos(1, selectionEnd) : selectionEnd + 1);
                else if (ctrl) setCursorPosition(getNthWordFromCursor(1));
                else moveCursorBy(1);
                return true;
            }
            case 207 -> { // end
                if (shift) setSelectionPos(text.length());
                else setCursorPositionEnd();
                return true;
            }
            case 211 -> { // delete
                if (isEnabled) {
                    if (ctrl) deleteWords(1);
                    else deleteFromCursor(1);
                }
                return true;
            }
            default -> {
                if (c >= ' ' && c != 127 && c != 167) {
                    if (isEnabled) writeText(Character.toString(c));
                    return true;
                }
                return false;
            }
        }
    }

    public void mouseClicked(int mouseX, int mouseY, int button) {
        boolean inside = mouseX >= xPosition && mouseX < xPosition + width && mouseY >= yPosition && mouseY < yPosition + height;
        if (canLoseFocus) setFocused(inside);
        if (isFocused && inside && button == 0 && fontRenderer != null) {
            int relative = mouseX - xPosition - (enableBackgroundDrawing ? 4 : 0);
            String visibleText = fontRenderer.trimStringToWidth(text.substring(lineScrollOffset), getWidth());
            setCursorPosition(fontRenderer.trimStringToWidth(visibleText, Math.max(0, relative)).length() + lineScrollOffset);
        }
    }

    /** Whether a text typed or pasted may become the box's: for a kind of box that checks it. */
    protected boolean mcc$accepts(String text) {
        return true;
    }

    /** What is shown in the empty box while the player does not type in it. */
    protected String mcc$hint() {
        return "";
    }

    /** The part of the text as it is drawn: for a kind of box that shows it in colours. */
    protected String mcc$shown(int from, int to) {
        return text.substring(from, to);
    }

    public void drawTextBox() {
        if (!getVisible()) return;
        if (getEnableBackgroundDrawing()) {
            drawRect(xPosition - 1, yPosition - 1, xPosition + width + 1, yPosition + height + 1, -6250336);
            drawRect(xPosition, yPosition, xPosition + width, yPosition + height, -16777216);
        }
        int color = isEnabled ? enabledColor : disabledColor;
        int j = cursorPosition - lineScrollOffset;
        int k = selectionEnd - lineScrollOffset;
        String s = fontRenderer.trimStringToWidth(text.substring(Math.min(lineScrollOffset, text.length())), getWidth());
        boolean caretInside = j >= 0 && j <= s.length();
        boolean blink = isFocused && cursorCounter / 6 % 2 == 0 && caretInside;
        int l = enableBackgroundDrawing ? xPosition + 4 : xPosition;
        int i1 = enableBackgroundDrawing ? yPosition + (height - 8) / 2 : yPosition;
        int j1 = l;
        int first = Math.min(lineScrollOffset, text.length());
        if (text.isEmpty() && !isFocused && !mcc$hint().isEmpty()) {
            fontRenderer.drawStringWithShadow(fontRenderer.trimStringToWidth(mcc$hint(), getWidth()), l, i1, disabledColor);
            return;
        }
        if (k > s.length()) k = s.length();
        if (!s.isEmpty()) {
            String before = mcc$shown(first, first + (caretInside ? j : s.length()));
            j1 = fontRenderer.drawStringWithShadow(before, l, i1, color);
        }
        boolean caretAtEnd = cursorPosition < text.length() || text.length() >= maxStringLength;
        int k1 = j1;
        if (!caretInside) k1 = j > 0 ? l + width : l;
        else if (caretAtEnd) {
            k1 = j1 - 1;
            --j1;
        }
        if (!s.isEmpty() && caretInside && j < s.length()) fontRenderer.drawStringWithShadow(mcc$shown(first + j, first + s.length()), j1, i1, color);
        if (blink) {
            if (caretAtEnd) drawRect(k1, i1 - 1, k1 + 1, i1 + 1 + 9, -3092272);
            else fontRenderer.drawStringWithShadow("_", k1, i1, color);
        }
        if (k != j) {
            int l1 = l + fontRenderer.getStringWidth(s.substring(0, Math.max(0, k)));
            int left = Math.min(k1, l1 - 1);
            int right = Math.max(k1, l1 - 1);
            // the selection, inverted in 1.7.10 with a colour logic op: drawn as a translucent highlight
            mcc$box(left, i1 - 1, right, i1 + 1 + 9, 0x800000FF);
        }
    }

    public void setMaxStringLength(int length) {
        maxStringLength = length;
        if (text.length() <= length) return;
        text = text.substring(0, length);
        lineScrollOffset = Math.min(lineScrollOffset, length);
        cursorPosition = Math.min(cursorPosition, length);
        setSelectionPos(selectionEnd);
    }

    public int getMaxStringLength() {
        return maxStringLength;
    }

    public boolean isFocused() {
        return isFocused;
    }

    public void setFocused(boolean focused) {
        if (focused && !isFocused) cursorCounter = 0;
        isFocused = focused;
    }

    public void setEnabled(boolean enabled) {
        isEnabled = enabled;
    }

    public void setCanLoseFocus(boolean value) {
        canLoseFocus = value;
    }

    public void setEnableBackgroundDrawing(boolean value) {
        enableBackgroundDrawing = value;
    }

    public boolean getEnableBackgroundDrawing() {
        return enableBackgroundDrawing;
    }

    public void setTextColor(int color) {
        enabledColor = color;
    }

    public void setDisabledTextColour(int color) {
        disabledColor = color;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public boolean getVisible() {
        return visible;
    }

    public int getWidth() {
        return enableBackgroundDrawing ? width - 8 : width;
    }

    /** Moves the other end of the selection, scrolling the visible part of the text so it stays in view. */
    public void setSelectionPos(int position) {
        int i = text.length();
        if (position > i) position = i;
        if (position < 0) position = 0;
        selectionEnd = position;
        if (lineScrollOffset > i) lineScrollOffset = i;
        if (fontRenderer == null) return;
        int j = getWidth();
        String s = fontRenderer.trimStringToWidth(text.substring(lineScrollOffset), j);
        int k = s.length() + lineScrollOffset;
        if (position == lineScrollOffset) lineScrollOffset -= fontRenderer.trimStringToWidth(text, j, true).length();
        if (position > k) lineScrollOffset += position - k;
        else if (position <= lineScrollOffset) lineScrollOffset -= lineScrollOffset - position;
        lineScrollOffset = Math.max(0, Math.min(lineScrollOffset, i));
    }
}
