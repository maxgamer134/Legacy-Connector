package org.kylebeep.legacyconnector.core;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;

/**
 * The item in a text's {@code show_item} event as the old versions wrote it, for the present game's reader. Mods get the text of their own version, character for
 * character (they compare, store and search it), and hand it on to the game: to {@code /tellraw}, a sign, a book. The game takes no item number, which loses the whole
 * text, and passes over {@code tag}, which leaves the plain item.
 */
public final class OldHoverItems {
    /** A number as an {@code id}, somewhere in the text (an enchantment's too): up to 1.7.10 the item's. */
    private static final Pattern NUMBERED = Pattern.compile("[{,]\\s*\"?id\"?\\s*:\\s*-?\\d");

    private OldHoverItems() {}

    /**
     * The stack of a {@code value}, the text of its NBT: up to 1.7.10 with the item's number, up to 1.12.2 with {@code Damage} beside the name, later with
     * {@code Count} and {@code tag}. Null when it is none of these.
     */
    public static ItemStack ofText(String nbt) {
        try {
            if (NUMBERED.matcher(nbt).find()) {
                ItemStack numbered = legacyconnector.v1_7_10.net.minecraft.event.HoverEvent.mcc$shown(nbt);
                if (numbered != null) return numbered;
            }
            CompoundTag tag = TagParser.parseTag(nbt);
            if (tag.contains("components") || !tag.contains("id", Tag.TAG_STRING)) return null;
            ItemStack stack = ItemStack.EMPTY;
            if (tag.contains("Damage", Tag.TAG_ANY_NUMERIC) && LegacyMods.hasFamily("1.12.2")) {
                stack = withDamage(tag);
            } else if (tag.contains("Count", Tag.TAG_ANY_NUMERIC) || tag.contains("tag", Tag.TAG_COMPOUND)) {
                stack = ItemStackNbt.of(tag);
            }
            return writable(stack);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException | LinkageError e) {
            return null; // the game's reader says what is wrong with it
        }
    }

    /** Up to 1.12.2 a kind of the item (a colour of dye) was its {@code Damage}, today it is an item of its own. */
    static ItemStack withDamage(CompoundTag tag) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(
                new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag)));
    }

    /** The stack of 1.16 to 1.20.1's {@code contents}: {@code id}, {@code count} and the {@code tag} as text. Null without a tag, or with today's components. */
    public static <T> ItemStack ofContents(DynamicOps<T> ops, T contents) {
        try {
            String text = ops.get(contents, "tag").flatMap(ops::getStringValue).result().orElse(null);
            String id = text == null ? null : ops.get(contents, "id").flatMap(ops::getStringValue).result().orElse(null);
            if (id == null || ops.get(contents, "components").result().isPresent()) return null;
            CompoundTag old = new CompoundTag();
            old.putString("id", id);
            old.putInt("count", ops.get(contents, "count").flatMap(ops::getNumberValue).result().map(Number::intValue).orElse(1));
            old.put("tag", TagParser.parseTag(text));
            return writable(ItemStackNbt.of(old));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException | LinkageError e) {
            return null; // 1.20.1 passed over a tag it could not read
        }
    }

    /** An old stack held up to 127, the game writes no more than 99 (and the tooltip names no count); null for no item. */
    private static ItemStack writable(ItemStack stack) {
        if (stack.isEmpty()) return null;
        stack.limitSize(net.minecraft.world.item.Item.ABSOLUTE_MAX_STACK_SIZE);
        return stack;
    }

    /** Whether the game can write the stack: a text with one it cannot would cost every player it is sent to the connection. */
    public static boolean sendable(ItemStack stack, DynamicOps<?> ops) {
        DynamicOps<Tag> nbt = ops instanceof RegistryOps<?> registries ? registries.withParent(NbtOps.INSTANCE) : NbtOps.INSTANCE;
        try {
            return !ItemStack.CODEC.encodeStart(nbt, stack).isError();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** {@code codec}, which also reads {@link #ofContents}; it writes as before. */
    public static Codec<HoverEvent.ItemStackInfo> alsoOld(Codec<HoverEvent.ItemStackInfo> codec) {
        return Codec.of(codec, new Decoder<>() {
            @Override
            public <T> DataResult<Pair<HoverEvent.ItemStackInfo, T>> decode(DynamicOps<T> ops, T input) {
                ItemStack old = ofContents(ops, input);
                return old != null && sendable(old, ops) ? DataResult.success(Pair.of(new HoverEvent.ItemStackInfo(old), input)) : codec.decode(ops, input);
            }
        });
    }
}
