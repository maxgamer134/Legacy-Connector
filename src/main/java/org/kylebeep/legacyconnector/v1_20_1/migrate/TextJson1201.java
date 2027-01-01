package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.BlockDataSource;
import net.minecraft.network.chat.contents.EntityDataSource;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.NbtContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.ScoreContents;
import net.minecraft.network.chat.contents.SelectorContents;
import net.minecraft.network.chat.contents.StorageDataSource;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;

/**
 * Text components as 1.20.1's {@code Component.Serializer} and {@code Style.Serializer} wrote them (1.16 to 1.20.2 alike). 1.21.1's codec writes the same
 * text shorter or in another shape: a plain text as {@code "Blade"} for {@code {"text":"Blade"}}, a translation's arguments as numbers or bare strings for
 * objects and strings, the item of a hover event with components for its {@code tag}, an entity's id as four numbers. A mod that compares, searches or
 * parses the text (a name in an item's {@code display} tag, a recipe's NBT) found another one. Both games read both forms;
 * the item's {@code tag}, which 1.21.1 passes over, is read by {@link org.kylebeep.legacyconnector.core.OldHoverItems}.
 */
public final class TextJson1201 {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private TextJson1201() {}

    /** {@code Component.Serializer.toJson(text)}; no text is {@code null}. */
    public static String toJson(Component text, HolderLookup.Provider provider) {
        return GSON.toJson(toTree(text, provider));
    }

    public static JsonElement toTree(Component text, HolderLookup.Provider provider) {
        if (text == null) return JsonNull.INSTANCE;
        JsonObject out = new JsonObject();
        style(text.getStyle(), out, provider);
        if (!text.getSiblings().isEmpty()) {
            JsonArray extra = new JsonArray();
            for (Component sibling : text.getSiblings()) extra.add(toTree(sibling, provider));
            out.add("extra", extra);
        }
        switch (text.getContents()) {
            case PlainTextContents plain -> out.addProperty("text", plain.text());
            case TranslatableContents translated -> {
                out.addProperty("translate", translated.getKey());
                if (translated.getFallback() != null) out.addProperty("fallback", translated.getFallback());
                if (translated.getArgs().length > 0) {
                    JsonArray with = new JsonArray();
                    for (Object arg : translated.getArgs()) with.add(arg instanceof Component c ? toTree(c, provider) : new JsonPrimitive(String.valueOf(arg)));
                    out.add("with", with);
                }
            }
            case ScoreContents score -> {
                JsonObject o = new JsonObject();
                o.addProperty("name", score.getName());
                o.addProperty("objective", score.getObjective());
                out.add("score", o);
            }
            case SelectorContents selector -> {
                out.addProperty("selector", selector.getPattern());
                selector.getSeparator().ifPresent(s -> out.add("separator", toTree(s, provider)));
            }
            case KeybindContents key -> out.addProperty("keybind", key.getName());
            case NbtContents nbt when source(nbt) != null -> {
                out.addProperty("nbt", nbt.getNbtPath());
                out.addProperty("interpret", nbt.isInterpreting());
                nbt.getSeparator().ifPresent(s -> out.add("separator", toTree(s, provider)));
                String[] from = source(nbt);
                out.addProperty(from[0], from[1]);
            }
            // contents of a mod: 1.21.1's codec knows how they are written
            default -> {
                JsonElement own = ComponentSerialization.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE),
                        net.minecraft.network.chat.MutableComponent.create(text.getContents())).getOrThrow(JsonParseException::new);
                if (own instanceof JsonObject o) for (var e : o.entrySet()) out.add(e.getKey(), e.getValue());
                else if (own.isJsonPrimitive()) out.addProperty("text", own.getAsString());
            }
        }
        return out;
    }

    private static String[] source(NbtContents nbt) {
        return switch (nbt.getDataSource()) {
            case BlockDataSource block -> new String[] {"block", block.posPattern()};
            case EntityDataSource entity -> new String[] {"entity", entity.selectorPattern()};
            case StorageDataSource storage -> new String[] {"storage", storage.id().toString()};
            default -> null;
        };
    }

    /** {@code Style.Serializer}: null for an empty style. */
    public static JsonElement styleTree(Style style, HolderLookup.Provider provider) {
        if (style == null || style.isEmpty()) return null;
        JsonObject out = new JsonObject();
        style(style, out, provider);
        return out;
    }

    private static void style(Style style, JsonObject out, HolderLookup.Provider provider) {
        if (style.isEmpty()) return;
        // the plain members are written alike, only in another order; the events below are not (and an event the codec refuses would lose the whole text)
        Style plain = style.withClickEvent(null).withHoverEvent(null);
        JsonObject members = plain.isEmpty() ? new JsonObject()
                : Style.Serializer.CODEC.encodeStart(JsonOps.INSTANCE, plain).getOrThrow(JsonParseException::new).getAsJsonObject();
        for (String key : new String[] {"bold", "italic", "underlined", "strikethrough", "obfuscated", "color", "insertion"}) move(members, key, out);
        ClickEvent click = style.getClickEvent();
        if (click != null) {
            JsonObject o = new JsonObject();
            o.addProperty("action", click.getAction().getSerializedName());
            o.addProperty("value", click.getValue());
            out.add("clickEvent", o);
        }
        if (style.getHoverEvent() != null) out.add("hoverEvent", hover(style.getHoverEvent(), provider));
        move(members, "font", out);
        for (var e : members.entrySet()) out.add(e.getKey(), e.getValue());   // a member a mod added to the style
    }

    private static void move(JsonObject from, String key, JsonObject to) {
        JsonElement value = from.remove(key);
        if (value != null) to.add(key, value);
    }

    private static JsonElement hover(HoverEvent event, HolderLookup.Provider provider) {
        JsonObject out = new JsonObject();
        out.addProperty("action", event.getAction().getSerializedName());
        Component text = event.getValue(HoverEvent.Action.SHOW_TEXT);
        HoverEvent.ItemStackInfo item = event.getValue(HoverEvent.Action.SHOW_ITEM);
        HoverEvent.EntityTooltipInfo entity = event.getValue(HoverEvent.Action.SHOW_ENTITY);
        if (text != null) {
            out.add("contents", toTree(text, provider));
        } else if (item != null) {
            out.add("contents", item(item.getItemStack(), provider));
        } else if (entity != null) {
            JsonObject o = new JsonObject();
            o.addProperty("type", BuiltInRegistries.ENTITY_TYPE.getKey(entity.type).toString());
            o.addProperty("id", entity.id.toString());
            entity.name.ifPresent(name -> o.add("name", toTree(name, provider)));
            out.add("contents", o);
        } else {
            return HoverEvent.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), event).getOrThrow(JsonParseException::new);
        }
        return out;
    }

    /** {@code id}, {@code count} unless 1, {@code tag}; also 1.21.1's {@code components} when the tag alone does not make the same stack again. */
    private static JsonObject item(ItemStack stack, HolderLookup.Provider provider) {
        JsonObject out = new JsonObject();
        out.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (stack.getCount() != 1) out.addProperty("count", stack.getCount());
        CompoundTag tag = ItemStackNbt.getTagCopy(stack, provider);
        if (tag != null) out.addProperty("tag", tag.toString());
        ItemStack again = new ItemStack(stack.getItem(), stack.getCount());
        CompoundTag said = ItemTagKeys.withoutUnsaid(tag); // a mod of today reads the components, not the layer's key
        if (said != null) ItemStackNbt.setTag(again, said.copy());
        if (!ItemStack.isSameItemSameComponents(again, stack)) {
            JsonElement components = json(net.minecraft.core.component.DataComponentPatch.CODEC, stack.getComponentsPatch(), provider);
            if (components != null) out.add("components", components);
        }
        return out;
    }

    /**
     * The item of a 1.20.1 {@code show_item} event ({@code id}, {@code count}, {@code tag}) with the components 1.21.1 reads; {@code shown} itself when it has
     * no tag, has components already, or names no item.
     */
    static JsonElement readItem(JsonElement shown) {
        if (!(shown instanceof JsonObject o) || o.has("components") || !(o.get("tag") instanceof JsonPrimitive text) || !(o.get("id") instanceof JsonPrimitive id)) return shown;
        try {
            CompoundTag old = new CompoundTag();
            old.putString("id", id.getAsString());
            old.putInt("count", o.get("count") instanceof JsonPrimitive n ? n.getAsInt() : 1);
            old.put("tag", TagParser.parseTag(text.getAsString()));
            JsonElement made = written(old);
            return made != null ? made : shown;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException e) {
            return shown; // 1.20.1 passed over a tag it could not read
        }
    }

    /** The item of the older {@code value} form, a text holding the stack's NBT; null when it is none. */
    static JsonElement readItemText(String nbt) {
        try {
            CompoundTag old = TagParser.parseTag(nbt);
            return old.contains("components") || !old.contains("Count", Tag.TAG_ANY_NUMERIC) && !old.contains("tag") ? null : written(old);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    private static JsonElement written(CompoundTag old) {
        ItemStack stack = ItemStackNbt.of(old);
        if (stack.isEmpty()) return null;
        return json(ItemStack.CODEC, stack, MigrateContext.provider());
    }

    /** The components that hold a tag of any shape. */
    private static final java.util.Set<String> TAGS = java.util.Set.of("minecraft:custom_data", "minecraft:entity_data", "minecraft:bucket_entity_data", "minecraft:block_entity_data");

    /** {@code value} as JSON with its tags as text: JSON has one kind of number, and a tag read from it comes back with other ones. Null when it cannot be written. */
    public static <T> JsonElement json(com.mojang.serialization.Codec<T> codec, T value, HolderLookup.Provider provider) {
        JsonElement json = codec.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), value).result().orElse(null);
        if (json != null) codec.encodeStart(provider.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), value).result().ifPresent(tag -> tagsAsText(json, tag));
        return json;
    }

    /** {@code nbt} is the same value: the two are walked side by side (stacks lie in the components of others). */
    private static void tagsAsText(JsonElement json, Tag nbt) {
        if (json instanceof JsonObject o && nbt instanceof CompoundTag tag) {
            for (String key : java.util.List.copyOf(o.keySet())) {
                Tag same = tag.get(key);
                if (same instanceof CompoundTag && TAGS.contains(key)) o.addProperty(key, same.toString());
                else if (same != null) tagsAsText(o.get(key), same);
            }
        } else if (json instanceof JsonArray a && nbt instanceof net.minecraft.nbt.ListTag list && a.size() == list.size()) {
            for (int i = 0; i < a.size(); i++) tagsAsText(a.get(i), list.get(i));
        }
    }
}
