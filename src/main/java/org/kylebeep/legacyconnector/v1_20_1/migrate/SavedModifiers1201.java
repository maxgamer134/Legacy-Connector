package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * {@code AttributeModifier.save()} and {@code load(tag)} of a translated mod (to 1.20.1): {@code Name}, {@code Amount}, {@code Operation} as a number and
 * {@code UUID}. 1.21.1 writes {@code id}, {@code amount} and {@code operation} as a word: a mod that reads a key of the stored tag found nothing, and what it
 * had stored in a world of its own version was not read.
 */
public final class SavedModifiers1201 {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private SavedModifiers1201() {}

    public static CompoundTag save(AttributeModifier modifier) {
        UUID uuid = MiddleCompat.modifierUuid(modifier);
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", HolderCompat.modifierName(modifier));
        tag.putDouble("Amount", LegacyAttributeModifier1201.amount(modifier));
        tag.putInt("Operation", modifier.operation().id());
        tag.putUUID("UUID", uuid);
        // a modifier of 1.21.1's or of another mod is only known by the UUID made from its id
        if (!HolderCompat.modifierId(uuid).equals(modifier.id())) tag.putString("id", modifier.id().toString());
        return tag;
    }

    /** Null, as the original answered, for a tag that holds no modifier. */
    public static AttributeModifier load(CompoundTag tag) {
        UUID uuid = ItemTagKeys.uuid(tag, "UUID");
        ResourceLocation id = tag.contains("id", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("id")) : null;
        // stored by the game itself, or by an earlier version of the layer
        if (uuid == null && id != null) return AttributeModifier.load(tag);
        int operation = tag.getInt("Operation");
        if (uuid == null || operation < 0 || operation > 2) {
            LOG.warn("Unable to create attribute: {}", tag);
            return null;
        }
        return new AttributeModifier(id != null ? id : HolderCompat.modifierId(uuid), tag.getDouble("Amount"), AttributeModifier.Operation.BY_ID.apply(operation));
    }
}
