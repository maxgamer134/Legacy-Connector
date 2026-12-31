package legacyconnector.v1_7_10.net.minecraft.util;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.event.HoverEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public interface IChatComponent extends Iterable<IChatComponent> {
    IChatComponent setChatStyle(ChatStyle style);

    ChatStyle getChatStyle();

    IChatComponent appendText(String text);

    IChatComponent appendSibling(IChatComponent component);

    String getUnformattedTextForChat();

    String getUnformattedText();

    String getFormattedText();

    List<IChatComponent> getSiblings();

    IChatComponent createCopy();

    /** Converts the whole legacy component tree to a modern component. A mod's own kind of component shows its text, as 1.7.10 drew it. */
    default MutableComponent mcc$toModern() {
        ChatStyle style = getChatStyle();
        MutableComponent out = ChatComponentStyle.mcc$words(getUnformattedTextForChat(), style);
        if (style != null) out = out.withStyle(style.mcc$ownModern());
        List<IChatComponent> siblings = getSiblings();
        if (siblings != null) for (IChatComponent sibling : siblings) out.append(sibling.mcc$toModern());
        return out;
    }

    static IChatComponent mcc$fromModern(Component component) {
        // a text or translation as 1.7.10's own class (a translation resolves when read: the language may not be loaded yet), anything else (a key's name,
        // a score) inside a wrapper; the style and the siblings of all of them are the component's
        IChatComponent out;
        if (component.getContents() instanceof net.minecraft.network.chat.contents.PlainTextContents text) {
            out = new ChatComponentText(text.text());
        } else if (component.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents line && line.getFallback() == null) {
            // an array of any object: the modern game passes a player's line as Component[], which takes no old text (nor what a mod puts in)
            Object[] args = java.util.Arrays.copyOf(line.getArgs(), line.getArgs().length, Object[].class);
            for (int i = 0; i < args.length; i++) if (args[i] instanceof Component c) args[i] = mcc$fromModern(c);
            out = new ChatComponentTranslation(line.getKey(), args);
        } else {
            out = new ChatComponentModern(MutableComponent.create(component.getContents()));
        }
        out.setChatStyle(ChatStyle.mcc$of(component.getStyle()));
        for (Component sibling : component.getSiblings()) out.appendSibling(mcc$fromModern(sibling));
        return out;
    }

    /**
     * The JSON form of components (commands, books, packets); also the Gson adapter mods register for components
     * (the conversion goes through the modern component codec).
     */
    class Serializer implements com.google.gson.JsonDeserializer<IChatComponent>, com.google.gson.JsonSerializer<IChatComponent> {
        @Override
        public IChatComponent deserialize(com.google.gson.JsonElement json, java.lang.reflect.Type type, com.google.gson.JsonDeserializationContext context) {
            if (json == null || json.isJsonNull()) return null;
            return mcc$read(json, org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
        }

        @Override
        public com.google.gson.JsonElement serialize(IChatComponent component, java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
            return com.google.gson.JsonParser.parseString(componentToJson(component));
        }

        public static IChatComponent jsonToComponent(String json) {
            var tree = com.google.gson.JsonParser.parseString(json);
            // nothing, and a list of nothing, is no component
            if (tree.isJsonNull() || tree.isJsonArray() && tree.getAsJsonArray().isEmpty()) return null;
            return mcc$read(tree, org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
        }

        /**
         * 1.7.10's reader passed over what a style could not use (a colour name nobody knows, such as "none", a click or hover event without a known
         * action or its value) and took numbers as text; the modern codec refuses the whole component for any of it.
         */
        static IChatComponent mcc$read(com.google.gson.JsonElement json, net.minecraft.core.HolderLookup.Provider registries) {
            var read = org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.legacyText(mcc$asRead(json));
            Component c;
            try {
                c = Component.Serializer.fromJson(read, registries);
            } catch (com.google.gson.JsonParseException e) {
                // a hover or click of 1.7.10's form the modern game cannot take (an item by its number): the words without it
                if (!mcc$dropEvents(read)) throw e;
                c = Component.Serializer.fromJson(read, registries);
            }
            return mcc$fromModern(c == null ? Component.empty() : c);
        }

        /** A copy with colour names in the case the modern game knows them (1.7.10 ignored the case) and a null text as none. */
        private static com.google.gson.JsonElement mcc$asRead(com.google.gson.JsonElement json) {
            if (json.isJsonArray()) {
                com.google.gson.JsonArray out = new com.google.gson.JsonArray();
                for (var e : json.getAsJsonArray()) out.add(mcc$asRead(e));
                return out;
            }
            if (!json.isJsonObject()) return json;
            com.google.gson.JsonObject out = new com.google.gson.JsonObject();
            for (var e : json.getAsJsonObject().entrySet()) {
                var v = e.getValue();
                var item = e.getKey().equals("hoverEvent") && v.isJsonObject() ? HoverEvent.mcc$itemRead(v.getAsJsonObject()) : null;
                if (item != null) v = item;
                else if (e.getKey().equals("text") && v.isJsonNull()) v = new com.google.gson.JsonPrimitive("");
                else if (e.getKey().equals("color") && v.isJsonPrimitive()) v = new com.google.gson.JsonPrimitive(v.getAsString().toLowerCase(java.util.Locale.ROOT));
                else if (v.isJsonNull()) continue;
                else v = mcc$asRead(v);
                out.add(e.getKey(), v);
            }
            return out;
        }

        private static boolean mcc$dropEvents(com.google.gson.JsonElement json) {
            boolean dropped = false;
            if (json.isJsonArray()) for (var e : json.getAsJsonArray()) dropped |= mcc$dropEvents(e);
            if (!json.isJsonObject()) return dropped;
            var o = json.getAsJsonObject();
            dropped |= o.remove("hoverEvent") != null;
            dropped |= o.remove("clickEvent") != null;
            for (var e : o.entrySet()) dropped |= mcc$dropEvents(e.getValue());
            return dropped;
        }

        public static String componentToJson(IChatComponent component) {
            String json = Component.Serializer.toJson(component.mcc$toModern(), org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
            if (!json.contains("\"hoverEvent\"")) return json;
            com.google.gson.JsonElement tree = null;
            // an item's tag keeps the kinds of its numbers
            if (json.contains("\"show_item\"")) tree = org.kylebeep.legacyconnector.v1_20_1.migrate.TextJson1201.json(net.minecraft.network.chat.ComponentSerialization.CODEC,
                    component.mcc$toModern(), org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries());
            if (tree == null) tree = com.google.gson.JsonParser.parseString(json);
            return new com.google.gson.GsonBuilder().disableHtmlEscaping().create().toJson(mcc$asWritten(tree));
        }

        /**
         * 1.7.10 wrote the text of a hover event as its {@code value}; the modern game calls it {@code contents} (and reads both). An item's was the text of
         * the stack's NBT, with the item's number.
         */
        private static com.google.gson.JsonElement mcc$asWritten(com.google.gson.JsonElement json) {
            if (json.isJsonArray()) {
                com.google.gson.JsonArray out = new com.google.gson.JsonArray();
                for (var e : json.getAsJsonArray()) out.add(mcc$asWritten(e));
                return out;
            }
            if (!json.isJsonObject()) return json;
            com.google.gson.JsonObject from = json.getAsJsonObject(), out = new com.google.gson.JsonObject();
            var item = HoverEvent.mcc$itemWritten(from);
            if (item != null) return item;
            boolean text = from.has("contents") && from.get("action") instanceof com.google.gson.JsonPrimitive a && a.getAsString().equals("show_text");
            if (text) out.add("action", from.get("action"));
            for (var e : from.entrySet()) out.add(text && e.getKey().equals("contents") ? "value" : e.getKey(), mcc$asWritten(e.getValue()));
            return out;
        }
    }
}
