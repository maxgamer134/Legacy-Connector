package org.kylebeep.legacyconnector.core;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * What the old versions' {@code writeEntityToNBT}/{@code readEntityFromNBT} of a living entity share. A mod may hand them a tag of the old shape (its
 * own, or one an older version wrote) or one the present game wrote ({@code writeToNBT} of any entity here): both are read.
 */
public final class SavedLiving {
    private SavedLiving() {}

    /** The attributes and effects as the present game writes them, when the tag has them. */
    public static void present(LivingEntity entity, CompoundTag tag) {
        if (tag.contains("attributes", Tag.TAG_LIST) && !entity.level().isClientSide()) entity.getAttributes().load(tag.getList("attributes", Tag.TAG_COMPOUND));
        if (!tag.contains("active_effects", Tag.TAG_LIST)) return;
        for (Tag t : tag.getList("active_effects", Tag.TAG_COMPOUND)) effect(entity, MobEffectInstance.load((CompoundTag) t));
    }

    /** An effect put back as it was saved: neither announced nor asked whether it may be, and its attribute changes are in the saved attributes. */
    public static void effect(LivingEntity entity, MobEffectInstance effect) {
        if (effect != null) entity.getActiveEffectsMap().put(effect.getEffect(), effect);
    }

    /** The stack as the present game writes it, or null for an old one (empty stacks are written alike). */
    public static ItemStack stack(LivingEntity entity, CompoundTag tag) {
        return !older(tag) && (tag.contains("count") || tag.contains("components")) ? ItemStack.parseOptional(entity.registryAccess(), tag) : null;
    }

    /**
     * Whether only an old version's reader can read this stack: {@code Count}, {@code Damage} and {@code tag}. The present game takes such an entry for one
     * undamaged item. An id alone is the present game's short form, and an empty entry is written alike. An entry of a player's file as mods read it has the
     * keys of both, and counts as an old one: its id is the old one, and what the mod changed is in the old keys.
     */
    public static boolean older(CompoundTag tag) {
        return OldPlayerTags.given(tag) || !tag.contains("count") && !tag.contains("components") && (tag.contains("Count") || tag.contains("Damage") || tag.contains("tag"));
    }

    /** Puts a loaded stack into its slot as the originals and the present game do: straight into the list, without a sound and without asking the mob. */
    public static void put(LivingEntity entity, net.minecraft.world.entity.EquipmentSlot slot, ItemStack stack) {
        if (slots(entity, slot) instanceof net.minecraft.core.NonNullList<ItemStack> list && slot.getIndex() < list.size()) list.set(slot.getIndex(), stack);
        else entity.setItemSlot(slot, stack);
    }

    private static Iterable<ItemStack> slots(LivingEntity entity, net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot.getType()) {
            case HAND -> entity.getHandSlots();
            case HUMANOID_ARMOR -> entity.getArmorSlots();
            default -> null;
        };
    }

    /**
     * The id of the present game's own modifier an old one was read from (an effect's, a spawn bonus), or null for a mod's. Its name is that id then and
     * its UUID made from it; under another id the game could not take it off again.
     */
    public static ResourceLocation modifier(UUID id, String name) {
        if (name == null || name.indexOf(':') < 0) return null;
        ResourceLocation origin = ResourceLocation.tryParse(name);
        return origin != null && UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)).equals(id) ? origin : null;
    }

    /** Whether the mob is on a lead, also when the holder is still to be found after loading. */
    public static boolean leashed(Mob mob) {
        return mob.getLeashData() != null;
    }

    /** Ties the mob to the saved holder, which the game looks for in the mob's next ticks; neither given: the lead falls down, as it did. */
    public static void leash(Mob mob, UUID holder, BlockPos knot) {
        if (holder == null && knot == null) {
            mob.dropLeash(false, true);
            return;
        }
        CompoundTag tag = new CompoundTag();
        if (holder != null) {
            CompoundTag id = new CompoundTag();
            id.putUUID("UUID", holder);
            tag.put("leash", id);
        } else {
            tag.put("leash", NbtUtils.writeBlockPos(knot));
        }
        mob.setLeashData(mob.readLeashData(tag));
    }
}
