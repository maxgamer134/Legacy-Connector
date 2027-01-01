package legacyconnector.v1_12_2.net.minecraft.util.text.event;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/**
 * What hovering a text shows: a text, an item or an entity. 1.12 kept items and entities as their NBT written into the text
 * value; they are turned into the modern item and entity tooltips.
 */
public class HoverEvent {
    private final Action action;
    private final ITextComponent value;

    public HoverEvent(Action actionIn, ITextComponent valueIn) {
        this.action = actionIn;
        this.value = valueIn;
    }

    public Action getAction() {
        return action;
    }

    public ITextComponent getValue() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof HoverEvent h && action == h.action && java.util.Objects.equals(value, h.value);
    }

    @Override
    public int hashCode() {
        return 31 * action.hashCode() + (value == null ? 0 : value.hashCode());
    }

    @Override
    public String toString() {
        return "HoverEvent{action=" + action + ", value='" + value + "'}";
    }

    public net.minecraft.network.chat.HoverEvent mcc$modern() {
        String text = value == null ? "" : value.getUnformattedText();
        try {
            if (action == Action.SHOW_ITEM) {
                var tag = net.minecraft.nbt.TagParser.parseTag(text);
                var legacy = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
                var stack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(legacy);
                if (stack.isEmpty()) throw new IllegalArgumentException("no item"); // a message with an empty one could not be sent
                return new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM,
                        new net.minecraft.network.chat.HoverEvent.ItemStackInfo(stack));
            }
            if (action == Action.SHOW_ENTITY) {
                var tag = net.minecraft.nbt.TagParser.parseTag(text);
                var type = type(tag);
                java.util.UUID id;
                try {
                    id = java.util.UUID.fromString(tag.getString("id"));
                } catch (IllegalArgumentException e) {
                    id = new java.util.UUID(0, 0);
                }
                net.minecraft.network.chat.Component name = tag.contains("name") ? net.minecraft.network.chat.Component.literal(tag.getString("name")) : null;
                return new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_ENTITY,
                        new net.minecraft.network.chat.HoverEvent.EntityTooltipInfo(type, id, name));
            }
        } catch (Exception | LinkageError e) {
            // shown as text below
            if (action == Action.SHOW_ITEM) return new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                    net.minecraft.network.chat.Component.literal("Invalid Item!").withStyle(net.minecraft.ChatFormatting.RED));
        }
        return new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                value == null ? net.minecraft.network.chat.Component.empty() : value.mcc$modern());
    }

    /** What an entity's data name as its type, by 1.12.2's names; those of a player named none. */
    private static net.minecraft.world.entity.EntityType<?> type(net.minecraft.nbt.CompoundTag entity) {
        if (!entity.contains("type")) return net.minecraft.world.entity.EntityType.PLAYER;
        String name = entity.getString("type");
        var type = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.mcc$modernType(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
        return type != null ? type : net.minecraft.world.entity.EntityType.byString(name).orElse(net.minecraft.world.entity.EntityType.PIG);
    }

    /** The value of a hover text in the modern form, whose {@code contents} are no text for items and entities: 1.12 had their data as text. */
    public static ITextComponent mcc$value(Action action, com.google.gson.JsonObject event) {
        return mcc$value(action, event, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.registries()); // the world's: an enchanted item names enchantments, which are data
    }

    static ITextComponent mcc$value(Action action, com.google.gson.JsonObject event, net.minecraft.core.HolderLookup.Provider registries) {
        if (action == Action.SHOW_TEXT) return ITextComponent.Serializer.mcc$fromTree(event.get("contents"));
        try {
            var ops = registries.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            var modern = net.minecraft.network.chat.HoverEvent.CODEC.parse(ops, event).result().orElse(null);
            if (modern == null) return null;
            var item = modern.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM);
            if (item != null) {
                return new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(item.getItemStack())
                        .writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).toString());
            }
            var entity = modern.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ENTITY);
            if (entity == null) return null;
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("id", entity.id.toString());
            if (entity.type != net.minecraft.world.entity.EntityType.PLAYER) tag.putString("type", org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.legacyEntityKey(entity.type).toString());
            entity.name.ifPresent(name -> tag.putString("name", name.getString()));
            return new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(tag.toString());
        } catch (RuntimeException | LinkageError e) {
            return null; // no hover text
        }
    }

    public enum Action {
        SHOW_TEXT("show_text", true),
        SHOW_ACHIEVEMENT("show_achievement", true),
        SHOW_ITEM("show_item", true),
        SHOW_ENTITY("show_entity", true);

        private static final Map<String, Action> NAME_MAPPING = new java.util.HashMap<>();
        private final boolean allowedInChat;
        private final String canonicalName;

        static {
            for (Action a : values()) NAME_MAPPING.put(a.canonicalName, a);
        }

        Action(String canonicalNameIn, boolean allowedInChatIn) {
            this.canonicalName = canonicalNameIn;
            this.allowedInChat = allowedInChatIn;
        }

        public boolean shouldAllowInChat() {
            return allowedInChat;
        }

        public String getCanonicalName() {
            return canonicalName;
        }

        public static Action getValueByCanonicalName(String canonicalNameIn) {
            return NAME_MAPPING.get(canonicalNameIn);
        }
    }
}
