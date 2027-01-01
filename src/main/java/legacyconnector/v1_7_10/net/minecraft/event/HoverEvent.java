package legacyconnector.v1_7_10.net.minecraft.event;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.network.chat.Component;

/**
 * What hovering a chat component shows: a text, an item (its NBT as text) or an achievement (its id), which the modern game has no tooltip for: it gets
 * the text 1.7.10 drew.
 */
public class HoverEvent {
    public enum Action {
        SHOW_TEXT("show_text", true),
        SHOW_ACHIEVEMENT("show_achievement", true),
        SHOW_ITEM("show_item", true);

        /** 1.7.10's name -> action table; mods read it by reflection and add the actions they create with EnumHelper (LOTR's chat events). */
        private static final java.util.Map nameMapping = new java.util.HashMap();

        static {
            for (Action a : values()) nameMapping.put(a.name, a);
        }

        private final String name;
        private final boolean allowedInChat;

        Action(String name, boolean allowedInChat) {
            this.name = name;
            this.allowedInChat = allowedInChat;
        }

        public boolean shouldAllowInChat() {
            return allowedInChat;
        }

        public String getCanonicalName() {
            return name;
        }

        public static Action getValueByCanonicalName(String name) {
            return (Action) nameMapping.get(name);
        }
    }

    private final Action action;
    private final IChatComponent value;

    public HoverEvent(Action action, IChatComponent value) {
        this.action = action;
        this.value = value;
    }

    public Action getAction() {
        return action;
    }

    public IChatComponent getValue() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other != null && getClass() == other.getClass() && action == ((HoverEvent) other).action && java.util.Objects.equals(value, ((HoverEvent) other).value);
    }

    @Override
    public String toString() {
        return "HoverEvent{action=" + action + ", value='" + value + "'}";
    }

    @Override
    public int hashCode() {
        return 31 * action.hashCode() + (value == null ? 0 : value.hashCode());
    }

    /** The modern tooltip an item's was read from: its text cannot say all the modern stack has. */
    private net.minecraft.network.chat.HoverEvent mcc$from;

    /** A modern tooltip; null for one 1.7.10 had no kind of (an entity). */
    public static HoverEvent mcc$of(net.minecraft.network.chat.HoverEvent modern) {
        var text = modern.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT);
        if (text != null) return new HoverEvent(Action.SHOW_TEXT, IChatComponent.mcc$fromModern(text));
        var item = modern.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM);
        if (item == null) return null;
        try {
            var tag = ItemStack.mcc$wrap(item.getItemStack()).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
            HoverEvent out = new HoverEvent(Action.SHOW_ITEM, new ChatComponentText(tag.toString()));
            out.mcc$from = modern;
            return out;
        } catch (RuntimeException | LinkageError e) {
            return null; // an item 1.7.10's format cannot name
        }
    }

    public net.minecraft.network.chat.HoverEvent mcc$modern() {
        if (mcc$from != null) return mcc$from;
        if (value == null) return null;
        if (action == Action.SHOW_TEXT) return mcc$text(value.mcc$toModern());
        if (action == Action.SHOW_ITEM) {
            var tag = mcc$tag(value.getUnformattedText());
            var modern = tag == null ? net.minecraft.world.item.ItemStack.EMPTY : mcc$stack(tag);
            if (modern.isEmpty()) return mcc$text(Component.literal("Invalid Item!").withStyle(net.minecraft.ChatFormatting.RED));
            return new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM,
                    new net.minecraft.network.chat.HoverEvent.ItemStackInfo(modern.copy()));
        }
        if (action == Action.SHOW_ACHIEVEMENT) {
            var stat = legacyconnector.v1_7_10.net.minecraft.stats.StatList.getOneShotStat(value.getUnformattedText());
            if (stat == null) return mcc$text(Component.literal("Invalid statistic/achievement!").withStyle(net.minecraft.ChatFormatting.RED));
            IChatComponent name = stat.getStatName().createCopy();
            name.getChatStyle().setChatHoverEvent(null); // the name has this same tooltip
            var shown = Component.empty().append(name.mcc$toModern()).append("\n").append((stat.isAchievement()
                    ? Component.translatableWithFallback("stats.tooltip.type.achievement", "Achievement")
                    : Component.translatableWithFallback("stats.tooltip.type.statistic", "Statistic")).withStyle(net.minecraft.ChatFormatting.ITALIC));
            if (stat instanceof legacyconnector.v1_7_10.net.minecraft.stats.Achievement a) shown.append("\n").append(a.mcc$description());
            return mcc$text(shown);
        }
        return null; // one a mod added
    }

    /** The NBT an item's tooltip is written as, read by 1.7.10's rules (a list has its places in it); null for any other text. */
    private static legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound mcc$tag(String text) {
        try {
            return legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT.func_150315_a(text) instanceof legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag ? tag : null;
        } catch (Exception e) {
            return null; // the caller says so, as 1.7.10 did
        }
    }

    /**
     * 1.7.10 drew the tooltip whatever the count was, and a command often left it out. In the present game a stack of none is no item, and one of more than
     * 99 cannot be sent to a player.
     */
    private static net.minecraft.world.item.ItemStack mcc$stack(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (tag.hasKey("id", 99)) {
            int count = tag.getByte("Count");
            if (count < 1 || count > 99) tag.setByte("Count", (byte) (count < 1 ? 1 : 99));
        }
        try {
            ItemStack stack = ItemStack.loadItemStackFromNBT(tag);
            return stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack.mcc$modern();
        } catch (RuntimeException e) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    /** The stack of an item's tooltip in 1.7.10's form, the text of its NBT with the item's number; null for any other text and for a number nothing has. */
    public static net.minecraft.world.item.ItemStack mcc$shown(String nbt) {
        var tag = mcc$tag(nbt);
        if (tag == null || !tag.hasKey("id", 99)) return null;
        var modern = mcc$stack(tag);
        return modern.isEmpty() ? null : modern.copy();
    }

    private static com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> mcc$json() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
    }

    private static boolean mcc$showsItem(com.google.gson.JsonObject event) {
        return event.get("action") instanceof com.google.gson.JsonPrimitive a && a.getAsString().equals("show_item");
    }

    /** The modern JSON of an item's tooltip in 1.7.10's form, the text of the stack's NBT as {@code value}; null for any other event and an item without a number. */
    public static com.google.gson.JsonObject mcc$itemWritten(com.google.gson.JsonObject modern) {
        if (!modern.has("contents") || !mcc$showsItem(modern)) return null;
        var event = net.minecraft.network.chat.HoverEvent.CODEC.parse(mcc$json(), modern).result().orElse(null);
        HoverEvent old = event == null ? null : mcc$of(event);
        if (old == null || old.getAction() != Action.SHOW_ITEM) return null;
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        out.add("action", modern.get("action"));
        out.addProperty("value", old.getValue().getUnformattedText());
        return out;
    }

    /** The modern JSON of an item's tooltip written with the item's number; null for any other event (the modern game reads one with a name itself). */
    public static com.google.gson.JsonObject mcc$itemRead(com.google.gson.JsonObject event) {
        if (!event.has("value") || !mcc$showsItem(event)) return null;
        try {
            IChatComponent text = IChatComponent.Serializer.jsonToComponent(event.get("value").toString());
            if (text == null || !(legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT.func_150315_a(text.getUnformattedText()) instanceof legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag)
                    || !tag.hasKey("id", 99)) return null;
            var modern = new HoverEvent(Action.SHOW_ITEM, text).mcc$modern();
            var json = org.kylebeep.legacyconnector.v1_20_1.migrate.TextJson1201.json(net.minecraft.network.chat.HoverEvent.CODEC, modern,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
            return json != null && json.isJsonObject() ? json.getAsJsonObject() : null;
        } catch (Exception e) {
            return null; // no NBT: left to the reader of the whole text
        }
    }

    private static net.minecraft.network.chat.HoverEvent mcc$text(Component text) {
        return new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, text);
    }
}
