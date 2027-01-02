package legacyconnector.v1_7_10.net.minecraft.util;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class ChatComponentTranslation extends ChatComponentStyle {
    private final String key;
    private final Object[] formatArgs;

    public ChatComponentTranslation(String key, Object... args) {
        this.key = key;
        this.formatArgs = args;
        linkArguments();
    }

    /** An argument that is a text of its own takes from this one's style what its own does not say. */
    private void linkArguments() {
        for (Object arg : formatArgs) if (arg instanceof IChatComponent c) c.getChatStyle().setParentStyle(getChatStyle());
    }

    @Override
    public IChatComponent setChatStyle(ChatStyle style) {
        super.setChatStyle(style);
        linkArguments();
        return this;
    }

    private static final java.util.regex.Pattern MCC_VARIABLE = java.util.regex.Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    /** The words between the arguments and the arguments, in the order of the line. A line that fits its arguments badly stands as it is (1.7.10 threw). */
    private java.util.List<IChatComponent> mcc$pieces() {
        java.util.List<IChatComponent> out = new java.util.ArrayList<>();
        String line = StatCollector.translateToLocal(key);
        var variable = MCC_VARIABLE.matcher(line);
        int next = 0, at = 0;
        while (variable.find(at)) {
            if (variable.start() > at) out.add(mcc$piece(line.substring(at, variable.start())));
            at = variable.end();
            if (variable.group().equals("%%")) {
                out.add(mcc$piece("%"));
                continue;
            }
            String number = variable.group(1);
            int index = number == null ? next++ : number.length() > 9 ? -1 : Integer.parseInt(number) - 1;
            if (!"s".equals(variable.group(2)) || index < 0 || index >= formatArgs.length) return java.util.List.of(mcc$piece(line));
            out.add(formatArgs[index] instanceof IChatComponent c ? c : mcc$piece(String.valueOf(formatArgs[index])));
        }
        if (at < line.length()) out.add(mcc$piece(line.substring(at)));
        return out;
    }

    private IChatComponent mcc$piece(String words) {
        IChatComponent piece = new ChatComponentText(words);
        piece.getChatStyle().setParentStyle(getChatStyle());
        return piece;
    }

    /** The pieces of the translated line and their siblings, then the siblings, never this component itself: all of them copies with their complete style. */
    @Override
    public java.util.Iterator<IChatComponent> iterator() {
        return com.google.common.collect.Iterators.concat(createDeepCopyIterator(mcc$pieces()), createDeepCopyIterator(siblings));
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ChatComponentTranslation that && java.util.Arrays.equals(formatArgs, that.formatArgs) && key.equals(that.key)
                && super.equals(other);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * super.hashCode() + key.hashCode()) + java.util.Arrays.hashCode(formatArgs);
    }

    @Override
    public String toString() {
        return "TranslatableComponent{key='" + key + "', args=" + java.util.Arrays.toString(formatArgs) + ", siblings=" + siblings + ", style=" + getChatStyle() + '}';
    }

    public String getKey() {
        return key;
    }

    public Object[] getFormatArgs() {
        return formatArgs;
    }

    @Override
    public String getUnformattedTextForChat() {
        // of an argument only its own words, not its siblings'
        StringBuilder out = new StringBuilder();
        for (IChatComponent piece : mcc$pieces()) out.append(piece.getUnformattedTextForChat());
        return out.toString();
    }

    @Override
    public ChatComponentTranslation createCopy() {
        Object[] args = java.util.Arrays.copyOf(formatArgs, formatArgs.length, Object[].class);
        for (int i = 0; i < args.length; i++) if (args[i] instanceof IChatComponent c) args[i] = c.createCopy();
        ChatComponentTranslation copy = new ChatComponentTranslation(key, args);
        copy.setChatStyle(getChatStyle().createShallowCopy());
        for (IChatComponent s : getSiblings()) copy.appendSibling(s.createCopy());
        return copy;
    }

    @Override
    protected MutableComponent mcc$self() {
        Object[] args = new Object[formatArgs.length];
        for (int i = 0; i < args.length; i++) {
            Object arg = formatArgs[i];
            // 1.7.10 sent anything else as its text; the modern game refuses a message with an argument it does not know
            args[i] = arg instanceof IChatComponent c ? c.mcc$toModern() : arg instanceof String || arg instanceof Number || arg instanceof Boolean ? arg : String.valueOf(arg);
        }
        return Component.translatable(key, args);
    }
}
