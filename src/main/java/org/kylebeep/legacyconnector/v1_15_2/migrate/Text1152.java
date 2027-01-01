package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyComponentSerializer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/**
 * Text components of Minecraft 1.15.2 ({@code ITextComponent}) on 1.21.1 ({@code forward/1.15.2/mc-calls.tsv}). In 1.15 every component was mutable
 * through its interface ({@code append}, {@code setStyle}, {@code applyTextStyle} answered the component itself); in 1.21.1 only
 * {@link MutableComponent} is. A component that is not mutable (a literal constant, another mod's immutable one) is copied first, which is what 1.16's
 * {@code IFormattableTextComponent} callers had to do. Styles are {@link LegacyStyle1152} (mutable, bound to their component).
 */
public final class Text1152 {
    private Text1152() {}

    private static MutableComponent mutable(Component c) {
        return c instanceof MutableComponent m ? m : c.copy();
    }

    public static Component append(Component self, String text) {
        return mutable(self).append(text);
    }

    public static Component append(Component self, Component sibling) {
        return mutable(self).append(sibling);
    }

    public static Component setStyle(Component self, LegacyStyle1152 style) {
        return mutable(self).setStyle(LegacyStyle1152.toHost(style));
    }

    /** {@code getStyle()}: a 1.15 style bound to the component (changes to it change the component), or an unbound copy for an immutable one. */
    public static LegacyStyle1152 getStyle(Component self) {
        return self instanceof MutableComponent m ? LegacyStyle1152.bound(m) : LegacyStyle1152.of(self.getStyle());
    }

    /** {@code applyTextStyle(Consumer<Style>)}: the consumer changes the component's bound style. */
    public static Component withStyle(Component self, Consumer<LegacyStyle1152> change) {
        MutableComponent m = mutable(self);
        change.accept(LegacyStyle1152.bound(m));
        return m;
    }

    public static Component withStyle(Component self, ChatFormatting format) {
        return mutable(self).withStyle(format);
    }

    public static Component withStyle(Component self, ChatFormatting... formats) {
        return mutable(self).withStyle(formats);
    }

    /** 1.15's {@code copy()}: this component's own content, without style or siblings (1.21.1: {@code plainCopy}). */
    public static Component copy(Component self) {
        return self.plainCopy();
    }

    /** 1.15's {@code deepCopy()} (1.21.1's {@code copy()}). */
    public static Component deepCopy(Component self) {
        return self.copy();
    }

    /** 1.15's {@code stream()}: the component and all its siblings, depth first. */
    public static Stream<Component> stream(Component self) {
        List<Component> out = new ArrayList<>();
        collect(self, out);
        return out.stream();
    }

    private static void collect(Component c, List<Component> out) {
        out.add(c);
        for (Component s : c.getSiblings()) collect(s, out);
    }

    public static Iterator<Component> iterator(Component self) {
        return stream(self).iterator();
    }

    /** A text where old code holds the {@code Iterable} of its parts that it was ({@code ValueAdapters1201}); an iterable stays itself, null stays null. */
    public static Iterable<?> iterable(Object value) {
        return value instanceof Component text && !(value instanceof Iterable<?>) ? (Iterable<Component>) () -> iterator(text) : (Iterable<?>) value;
    }

    /** 1.15's {@code getFormattedText()}/{@code getColoredString()}: the text with section-sign codes per part. */
    public static String getColoredString(Component self) {
        StringBuilder sb = new StringBuilder();
        self.visit((style, text) -> {
            if (!text.isEmpty()) {
                sb.append(LegacyStyle1152.of(style).getLegacyFormatCodes()).append(text);
                if (!style.isEmpty()) sb.append(ChatFormatting.RESET);
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return sb.toString();
    }

    /**
     * {@code new HoverEvent(action, component)}: 1.16 made the value typed. A text tooltip keeps its component; 1.15's item and entity tooltips carried
     * their data as SNBT text: an item is parsed back into a stack, an entity tooltip becomes text.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static HoverEvent hoverEvent(HoverEvent.Action action, Component value) {
        if (action == HoverEvent.Action.SHOW_ITEM && value != null) {
            try {
                // 1.15's {id, Count, tag} form; a stack that cannot be read shows as the text it was
                ItemStack stack = ItemStackNbt.of(TagParser.parseTag(value.getString()));
                if (stack.isEmpty()) return new HoverEvent(HoverEvent.Action.SHOW_TEXT, value);
                return new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack));
            } catch (Exception e) {
                return new HoverEvent(HoverEvent.Action.SHOW_TEXT, value);
            }
        }
        if (action == HoverEvent.Action.SHOW_ENTITY && value != null) {
            var entity = HoverEvent.EntityTooltipInfo.legacyCreate(value, null).result().orElse(null);
            if (entity != null) return new HoverEvent(HoverEvent.Action.SHOW_ENTITY, entity);
        }
        if (action != HoverEvent.Action.SHOW_TEXT) return new HoverEvent(HoverEvent.Action.SHOW_TEXT, value);
        return new HoverEvent((HoverEvent.Action) action, value);
    }

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** {@code ITextComponent.Serializer.toJson}: a hover event has a {@code value} text, for an item and an entity their NBT; {@code contents} came in 1.16. */
    public static String toJson(Component text) {
        return GSON.toJson(toJsonTree(text));
    }

    public static JsonElement toJsonTree(Component text) {
        return oldHovers(RoundCompat.toJsonTree(text));
    }

    /** {@code new Component.Serializer()} on a mod's own Gson. */
    public static LegacyComponentSerializer serializer() {
        return new LegacyComponentSerializer() {
            @Override
            public JsonElement serialize(Component component, java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
                return Text1152.toJsonTree(component);
            }
        };
    }

    private static JsonElement oldHovers(JsonElement json) {
        if (json instanceof JsonArray array) {
            for (JsonElement e : array) oldHovers(e);
        } else if (json instanceof JsonObject o) {
            for (var e : o.entrySet()) {
                if (e.getKey().equals("hoverEvent") && e.getValue() instanceof JsonObject hover && hover.has("contents")) oldHover(hover);
                else oldHovers(e.getValue());
            }
        }
        return json;
    }

    private static void oldHover(JsonObject hover) {
        JsonElement shown = hover.remove("contents");
        String action = hover.get("action").getAsString();
        if (action.equals("show_text") || !(shown instanceof JsonObject o) || !o.has("id")) {
            hover.add("value", oldHovers(shown));
            return;
        }
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", o.get("id").getAsString());
        if (action.equals("show_item")) {
            nbt.putByte("Count", o.has("count") ? o.get("count").getAsByte() : 1);
            if (o.has("tag")) {
                try {
                    nbt.put("tag", TagParser.parseTag(o.get("tag").getAsString()));
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    throw new IllegalStateException("a tag the game wrote cannot be read", e);
                }
            }
        } else {
            nbt.putString("type", o.get("type").getAsString());
            if (o.has("name")) nbt.putString("name", GSON.toJson(oldHovers(o.get("name"))));
        }
        JsonObject value = new JsonObject();
        value.addProperty("text", nbt.toString());
        hover.add("value", value);
    }

    /** Bridge result: a 1.15 creative tab's own title key as the title 1.16 asks for. */
    public static net.minecraft.network.chat.Component tabTitle(String key) {
        return net.minecraft.network.chat.Component.translatable(key == null ? "" : key);
    }
}
