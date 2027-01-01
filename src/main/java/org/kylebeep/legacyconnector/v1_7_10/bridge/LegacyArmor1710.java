package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.OwnWear1710;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost;
import org.slf4j.LoggerFactory;

/**
 * Worn 1.7.10 armor keeps its own damage rule. Forge 1.7.10 took a flat 4% of the damage per armor point from each worn piece
 * ({@code ISpecialArmor.ArmorProperties.ApplyArmor}: pieces add up, 25 points absorb everything, a piece absorbs at most what its durability
 * allows) while the current game caps the armor attribute at 30 and lets big hits through
 * ({@code damage * (1 - clamp(armor - damage / (2 + toughness / 4), armor / 5, 20) / 25)}). A boss hitting for 350 against a set of 42
 * points was survivable in 1.7.10 and kills in one hit under the current formula.
 * <p>
 * All of it runs at the game's armor step, behind the hurt cooldown and the shield, where {@code EntityPlayer.damageEntity} had it: a hit that
 * does nothing (lava every tick, a second mob) asks no piece and wears none, and a stronger one inside the cooldown counts for what it adds.
 * The game keeps the raw amount for that cooldown, as {@code attackEntityFrom} stored it.
 * <p>
 * Only players had this. {@code EntityLivingBase.damageEntity} took the worn pieces' points ({@code applyArmorCalculations}), asked no
 * {@code ISpecialArmor}, and its {@code damageArmor} is empty: the armor of a mob does not wear.
 * <p>
 * The modern formula only sees the armor the legacy pieces did not bring (a modern piece in a mixed set, modifiers of other mods). Native armor
 * and entities without legacy armor are not touched.
 */
public final class LegacyArmor1710 {
    private LegacyArmor1710() {}

    /** Damage left after plain 1.7.10 armor of {@code points} (the vanilla 1.7.10 rule, {@code EntityLivingBase.applyArmorCalculations}). */
    public static float afterPoints(float damage, int points) {
        return damage * (25 - Math.min(25, Math.max(0, points))) / 25.0F;
    }

    /** The id prefix of the armor modifier a legacy armor item gives its wearer (ItemBridge). */
    private static final String LEGACY_MODIFIER = "legacy_armor_";

    /** 1.7.10's order of the worn pieces: 0 boots .. 3 helmet. */
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    private static int failures;

    static void register(IEventBus bus) {
        bus.addListener((LivingIncomingDamageEvent e) -> {
            var living = e.getEntity();
            var source = e.getSource();
            e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> step(living, source, container.getNewDamage(), reduction));
        });
        bus.addListener(EventPriority.LOWEST, (LivingIncomingDamageEvent e) -> underAnvil(e));
    }

    private static Object worn(LivingEntity living, int slot) {
        var stack = living.getItemBySlot(SLOTS[slot]);
        return !stack.isEmpty() && stack.getItem() instanceof LegacyItemAdapter adapter ? adapter.legacyItem() : null;
    }

    /**
     * The armor step of one hit.
     *
     * @param hit what is left of it after the hurt cooldown and the shield
     * @param reduction what the game's own armor step takes off it
     * @return what is taken off it
     */
    static float step(LivingEntity living, DamageSource source, float hit, float reduction) {
        if (hit <= 0.0F || failures > 20) return reduction;
        try {
            return living instanceof Player player ? player(player, source, hit, reduction) : mob(living, source, hit, reduction);
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) LoggerFactory.getLogger("LegacyConnector/Events").error("The legacy armor of {} failed", living, e);
            return reduction;
        }
    }

    /** Forge 1.7.10's {@code EntityPlayer.damageEntity} after {@code LivingHurtEvent}: blocking with a sword, then {@code ApplyArmor} over the worn pieces. */
    private static float player(Player player, DamageSource source, float hit, float reduction) {
        boolean formula = LegacyConfig.legacyArmor(), plain = false;
        ItemStack[] worn = null;
        for (int i = 0; i < SLOTS.length; i++) {
            Object legacy = worn(player, i);
            boolean special = legacy instanceof ISpecialArmor;
            if (!special && !(legacy instanceof ItemArmor)) continue;
            plain |= !special;
            if (!special && !formula) continue;
            if (worn == null) worn = new ItemStack[SLOTS.length];
            worn[i] = ItemStack.mcc$wrap(player.getItemBySlot(SLOTS[i]));
        }
        boolean blocking = EventBridge1710.legacyBlocking(player);
        if (worn == null && !plain && !blocking) return reduction;
        var legacySource = EventBridge1710.legacySource(source);
        float left = hit;
        if (blocking && !legacySource.isUnblockable()) left = (1.0F + left) * 0.5F;
        if (!formula && plain && !source.is(DamageTypeTags.BYPASSES_ARMOR)) wear(player, source, left);
        if (worn != null) left = ISpecialArmor.ArmorProperties.ApplyArmor((EntityLivingBase) EntityBridge.wrap(player), worn, legacySource, left);
        return hit - modern(player, source, left, formula);
    }

    /** {@code EntityLivingBase.applyArmorCalculations} for the legacy pieces of a mob of the game; a hosted legacy mob's own host does it. */
    private static float mob(LivingEntity living, DamageSource source, float hit, float reduction) {
        if (living instanceof LegacyLivingHost || source.is(DamageTypeTags.BYPASSES_ARMOR) || !LegacyConfig.legacyArmor()) return reduction;
        int points = 0;
        for (int i = 0; i < SLOTS.length; i++) {
            if (worn(living, i) instanceof ItemArmor armor) points += armor.damageReduceAmount;
        }
        return points <= 0 ? reduction : hit - modern(living, source, afterPoints(hit, points), true);
    }

    /** What the game's own formula leaves of {@code damage}; {@code others}: for the armor the legacy pieces did not bring. */
    private static float modern(LivingEntity living, DamageSource source, float damage, boolean others) {
        if (damage <= 0.0F) return 0.0F;
        AttributeInstance armor = living.getAttribute(Attributes.ARMOR);
        if (armor == null || source.is(DamageTypeTags.BYPASSES_ARMOR)) return damage;
        return CombatRules.getDamageAfterAbsorb(living, damage, source, others ? modernPoints(armor) : (float) armor.getValue(),
                (float) living.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
    }

    /**
     * Under the modern rule ({@code combat.legacyArmor} false) a hit wears plain legacy pieces as the game wears its own, which are
     * {@code ArmorItem}s: a quarter of the hit, one at least. Under the legacy rule {@code ApplyArmor} wears a piece by the share it took; Forge
     * 1.7.10 never ran {@code InventoryPlayer.damageArmor} for a hit, so a piece without points does not wear at all.
     */
    private static void wear(Player player, DamageSource source, float damage) {
        for (int i = 0; i < SLOTS.length; i++) {
            Object legacy = worn(player, i);
            var stack = player.getItemBySlot(SLOTS[i]);
            if (!(legacy instanceof ItemArmor) || legacy instanceof ISpecialArmor || !stack.isDamageableItem() && OwnWear1710.view(stack) == null
                    || !stack.canBeHurtBy(source)) continue;
            stack.hurtAndBreak(Math.max(1, (int) (damage / 4.0F)), player, SLOTS[i]);
        }
    }

    /**
     * {@code EntityLivingBase.attackEntityFrom}: an anvil or block that falls on a head wears what is worn there by four to six times the damage, for
     * every living thing and ahead of the hurt cooldown. The game does that to a player's {@code ArmorItem}, which a legacy helmet is not.
     */
    private static void underAnvil(LivingIncomingDamageEvent e) {
        if (!e.getSource().is(DamageTypeTags.DAMAGES_HELMET) || worn(e.getEntity(), 3) == null) return;
        var living = e.getEntity();
        float damage = e.getOriginalAmount();
        try {
            ItemStack.mcc$wrap(living.getItemBySlot(EquipmentSlot.HEAD))
                    .damageItem((int) (damage * 4.0F + living.getRandom().nextFloat() * damage * 2.0F), (EntityLivingBase) EntityBridge.wrap(living));
        } catch (RuntimeException | LinkageError ex) {
            if (failures++ < 3) LoggerFactory.getLogger("LegacyConnector/Events").error("The legacy helmet of {} failed", living, ex);
        }
        // the game takes its quarter off only while there is a helmet; the one that broke here held this time
        if (living.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) e.setAmount(e.getAmount() * 0.75F);
    }

    /** The armor attribute's value without the legacy pieces' modifiers, clamped as the attribute itself is. */
    static float modernPoints(AttributeInstance armor) {
        double base = armor.getBaseValue();
        double add = base, mulBase = 0;
        double mulTotal = 1;
        for (AttributeModifier m : armor.getModifiers()) {
            if (m.id().getNamespace().equals("legacyconnector") && m.id().getPath().startsWith(LEGACY_MODIFIER)) continue;
            switch (m.operation()) {
                case ADD_VALUE -> add += m.amount();
                case ADD_MULTIPLIED_BASE -> mulBase += m.amount();
                case ADD_MULTIPLIED_TOTAL -> mulTotal *= 1.0 + m.amount();
            }
        }
        double value = (add + base * mulBase) * mulTotal;
        return (float) Math.max(0.0, Math.min(30.0, value));
    }
}
