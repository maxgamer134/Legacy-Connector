package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * The shown item of a hover event in the forms up to 1.20.4: {@code contents} {@code {id, count, tag: "<NBT>"}}, and the older {@code value} text with the
 * stack's NBT {@code {id, Count, tag}}. 1.21.1's codec reads {@code id}, {@code count} and {@code components} only, so the item lost its tag (and, from
 * {@code value}, its count). Old mods write these forms ({@link TextJson1201}) and the game reads them by itself from signs, commands, saved names and data
 * files, so the game's codec reads them here ({@code HoverItemOldTagMixin}); what has {@code components} stays the game's.
 */
public final class HoverItem1201 {
    private HoverItem1201() {}

    /** {@code game}, reading the {@code contents} form with a {@code tag} first. */
    public static Codec<HoverEvent.ItemStackInfo> codec(Codec<HoverEvent.ItemStackInfo> game) {
        return Codec.of(game, new Decoder<HoverEvent.ItemStackInfo>() {
            @Override
            public <T> DataResult<Pair<HoverEvent.ItemStackInfo, T>> decode(DynamicOps<T> ops, T input) {
                HoverEvent.ItemStackInfo old = ofContents(ops, input);
                return old != null ? DataResult.success(Pair.of(old, ops.empty())) : game.decode(ops, input);
            }
        });
    }

    private static <T> HoverEvent.ItemStackInfo ofContents(DynamicOps<T> ops, T input) {
        MapLike<T> map = ops.getMap(input).result().orElse(null);
        if (map == null || map.get("components") != null) return null;
        T id = map.get("id"), tag = map.get("tag"), count = map.get("count");
        if (id == null || tag == null) return null;
        String name = ops.getStringValue(id).result().orElse(null), text = ops.getStringValue(tag).result().orElse(null);
        if (name == null || text == null) return null;
        try {
            CompoundTag old = new CompoundTag();
            old.putString("id", name);
            old.putInt("count", count == null ? 1 : ops.getNumberValue(count).result().map(Number::intValue).orElse(1));
            old.put("tag", TagParser.parseTag(text));
            return of(old);
        } catch (CommandSyntaxException | RuntimeException e) {
            return null; // 1.20.1 passed over a tag it could not read: so does the game
        }
    }

    /** The item of the {@code value} form; null when the text is none, or is 1.21.1's own. */
    public static HoverEvent.ItemStackInfo ofText(String nbt) {
        try {
            CompoundTag old = TagParser.parseTag(nbt);
            return old.contains("components") || !old.contains("Count", Tag.TAG_ANY_NUMERIC) && !old.contains("tag") ? null : of(old);
        } catch (CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    private static HoverEvent.ItemStackInfo of(CompoundTag old) {
        ItemStack stack = ItemStackNbt.of(old);
        return stack.isEmpty() ? null : new HoverEvent.ItemStackInfo(stack);
    }
}
