package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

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
                var tag = TagParser.parseCompoundFully(value.getString());
                var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                var lookup = server != null ? server.registryAccess() : net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
                // 1.15's {id, Count, tag} form: the 1.21.1 parser reads id and count; a stack it cannot read shows as the text it was
                ItemStack stack = tag instanceof net.minecraft.nbt.CompoundTag ct ? org.kylebeep.legacyconnector.core.OldStacks.parseOptional(lookup, ct) : ItemStack.EMPTY;
                if (stack.isEmpty()) return new HoverEvent(HoverEvent.Action.SHOW_TEXT, value);
                return new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack));
            } catch (Exception e) {
                return new HoverEvent(HoverEvent.Action.SHOW_TEXT, value);
            }
        }
        if (action != HoverEvent.Action.SHOW_TEXT) return new HoverEvent(HoverEvent.Action.SHOW_TEXT, value);
        return new HoverEvent((HoverEvent.Action) action, value);
    }

    /** Bridge result: a 1.15 creative tab's own title key as the title 1.16 asks for. */
    public static net.minecraft.network.chat.Component tabTitle(String key) {
        return net.minecraft.network.chat.Component.translatable(key == null ? "" : key);
    }
}
