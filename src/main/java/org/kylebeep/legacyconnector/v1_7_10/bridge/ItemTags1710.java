package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import org.kylebeep.legacyconnector.core.LegacyText;
import org.kylebeep.legacyconnector.core.itemdata.ItemTagParts;
import org.kylebeep.legacyconnector.core.itemdata.PlainItemData;
import org.kylebeep.legacyconnector.core.itemdata.TagPart;

/** The keys of a 1.7.10 stack's tag (and of the older versions on the same stack) that the game keeps in components. */
public final class ItemTags1710 {
    public static final ItemTagParts PARTS = new ItemTagParts(new Enchantments("ench"), new Enchantments("StoredEnchantments"),
            // the text stays as the mod wrote it, codes included: the game's font reads them, and mods hide data in them
            PlainItemData.name(LegacyText::text), PlainItemData.lore(LegacyText::text), PlainItemData.colour(),
            PlainItemData.plainSignedBook(), PlainItemData.quill(), PlainItemData.star(), PlainItemData.rocket(),
            PlainItemData.repairCost(), PlainItemData.unbreakable(), PlainItemData.modifiers(attributes(), false), PlainItemData.head(), new Effects(),
            PlainItemData.mapScale("map_is_scaling"));

    private ItemTags1710() {}

    /** Values in a stack's custom data become components (stacks saved before the layer knew a key, lists written before a world existed). */
    public static void adopt(ItemStack stack) {
        EnchantmentTags.adopt(stack);
        PARTS.adopt(stack);
    }

    private static Map<String, Holder<Attribute>> attributes() {
        Map<String, Holder<Attribute>> out = new HashMap<>();
        for (var attribute : SharedMonsterAttributes.mcc$vanilla()) out.put(attribute.getAttributeUnlocalizedName(), SharedMonsterAttributes.mcc$modern(attribute));
        return out;
    }

    /** {@code CustomPotionEffects}, by numeric id; the potion itself is the stack's damage. */
    private static final class Effects extends TagPart {
        Effects() {
            super(DataComponents.POTION_CONTENTS, null, "CustomPotionEffects");
        }

        @Override
        protected boolean on(ItemStack stack) {
            return stack.getItem() instanceof PotionItem;
        }

        private static List<MobEffectInstance> effects(ItemStack stack) {
            return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).customEffects();
        }

        @Override
        protected Tag read(ItemStack stack) {
            // the effects of some damage values are custom ones to the game
            if (effects(stack).isEmpty() || ComponentCarrier.expressedByDamage(stack, stack.get(DataComponents.POTION_CONTENTS))) return null;
            ListTag out = new ListTag();
            for (MobEffectInstance e : effects(stack)) {
                int id = PotionBridge.idOf(e.getEffect());
                if (id < 0) continue;
                CompoundTag c = new CompoundTag();
                boolean wide = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wide(id);
                if (wide) c.putInt("IdExtended", id);
                c.putByte("Id", wide ? -1 : (byte) id);
                c.putByte("Amplifier", (byte) e.getAmplifier());
                c.putInt("Duration", org.kylebeep.legacyconnector.core.EndlessEffects.toOld(e));
                c.putBoolean("Ambient", e.isAmbient());
                out.add(c);
            }
            return out;
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            if (!(value instanceof ListTag list) || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) return false;
            List<MobEffectInstance> effects = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                CompoundTag c = list.getCompound(i);
                var effect = PotionBridge.effectOrNull(c.contains("IdExtended") ? c.getInt("IdExtended") : c.getByte("Id") & 0xFF);
                if (effect != null) effects.add(new MobEffectInstance(effect, org.kylebeep.legacyconnector.core.EndlessEffects.toModern(c.getInt("Duration")), c.getByte("Amplifier"), c.getBoolean("Ambient"), true));
            }
            Brewing1710.customEffects(stack, effects);
            return true;
        }

        @Override
        protected void clear(ItemStack stack) {
            if (effects(stack).isEmpty()) return;
            Brewing1710.withoutCustomEffects(stack);
        }

        /** All of the custom effects; the potion they are on is the damage's to say. */
        @Override
        public boolean saysAll(ItemStack stack) {
            Tag now = read(stack);
            ItemStack fresh = new ItemStack(stack.getItemHolder());
            return now != null && write(fresh, now) && effects(fresh).equals(effects(stack));
        }
    }

    /** The enchantment lists: {@link EnchantmentTags} merges what the game has with the entries it has no place for. */
    private static final class Enchantments extends TagPart {
        private final String key;

        Enchantments(String key) {
            super(EnchantmentTags.type(key), null, key);
            this.key = key;
        }

        @Override
        protected Tag read(ItemStack stack) {
            return EnchantmentTags.list(stack, key, null);
        }

        @Override
        protected boolean write(ItemStack stack, Tag value) {
            EnchantmentTags.write(stack, key, value);
            return value instanceof ListTag;
        }

        @Override
        protected Tag show(ItemStack stack, Tag kept) {
            if (kept == null) return read(stack);
            CompoundTag data = new CompoundTag();
            data.put(key, kept);
            ListTag list = EnchantmentTags.list(stack, key, data);
            return list != null || kept instanceof ListTag ? list : kept;
        }

        @Override
        protected Tag apply(ItemStack stack, Tag value) {
            return EnchantmentTags.write(stack, key, value);
        }

        @Override
        protected Tag settle(ItemStack stack, Tag kept) {
            return kept; // EnchantmentTags.adopt
        }
    }
}
