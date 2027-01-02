package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.common.ISpecialArmor;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.slf4j.LoggerFactory;

/**
 * What 1.12.2 and Forge did with worn mod armor and the modern game does not: {@code Item.onArmorTick} every player tick (jetpacks, night
 * vision, hazmat suits, quantum armor), {@code ISpecialArmor}'s own damage absorption, and durability loss of armor that is not a modern
 * {@code ArmorItem}.
 */
public final class ArmorBridge1122 {
    /** Forge's armor inventory order: 0 boots .. 3 helmet. */
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    private static int failures;

    private ArmorBridge1122() {}

    static void register(IEventBus bus) {
        bus.addListener((PlayerTickEvent.Post e) -> tick(e.getEntity()));
        bus.addListener((LivingIncomingDamageEvent e) -> {
            var entity = e.getEntity();
            int old = oldPoints(entity);
            if (old > 0 && !e.getSource().is(DamageTypeTags.BYPASSES_ARMOR)) {
                var source = e.getSource();
                e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> oldArmor(entity, source, container, old));
                return;
            }
            for (var slot : SLOTS) {
                if (legacy(entity, slot) instanceof ISpecialArmor) {
                    var source = e.getSource();
                    e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> absorb(entity, source, container, reduction));
                    return;
                }
            }
        });
        bus.addListener((LivingDamageEvent.Post e) -> wear(e));
        EnchantmentGetters1122.register(bus);
    }

    private static Item legacy(LivingEntity entity, EquipmentSlot slot) {
        var stack = entity.getItemBySlot(slot);
        return !stack.isEmpty() && stack.getItem() instanceof Legacy1122Item i ? i.legacy() : null;
    }

    /**
     * The armour points of the worn plain pieces of 1.8 mods, which keep 1.8's rule as 1.7.10's do ({@code combat.legacyArmor}); 0 with none, or beside a
     * special piece, whose own absorption then stands.
     */
    private static int oldPoints(LivingEntity entity) {
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.legacyArmor()) return 0;
        int points = 0;
        for (var slot : SLOTS) {
            Item item = legacy(entity, slot);
            if (item instanceof ISpecialArmor) return 0;
            if (item instanceof ItemArmor armor && org.kylebeep.legacyconnector.v1_12_2.adapter.OldCombat189.of189(item)) points += armor.damageReduceAmount;
        }
        return points;
    }

    /** What the armour step takes: the other armour by the game's formula, then 4% of the rest for each point of the old pieces. */
    private static float oldArmor(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, DamageContainer container, int old) {
        float before = container.getNewDamage();
        float others = Math.max(0, entity.getArmorValue() - old);
        float toughness = (float) entity.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
        float left = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(entity, before, source, others, toughness);
        return before - org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyArmor1710.afterPoints(left, old);
    }

    /**
     * The points of the armour bar: Forge added {@code getArmorDisplay} of every worn {@code ISpecialArmor} to the player's armour, for the picture alone
     * (such armour does its own absorption, so the attribute must not hold it). The slots count from the boots.
     */
    public static int displayed(net.minecraft.world.entity.player.Player player, int armor) {
        EntityPlayer view = null;
        for (int i = 0; i < SLOTS.length; i++) {
            if (!(legacy(player, SLOTS[i]) instanceof ISpecialArmor special)) continue;
            try {
                if (view == null && EntityBridge1122.wrap(player) instanceof EntityPlayer p) view = p;
                if (view == null) return armor;
                armor += special.getArmorDisplay(view, Stacks1122.view(player.getItemBySlot(SLOTS[i])), i);
            } catch (RuntimeException | LinkageError e) {
                failed("getArmorDisplay of " + special.getClass().getName(), e);
            }
        }
        return armor;
    }

    private static void failed(String what, Throwable e) {
        if (failures++ < 5 || failures % 2000 == 0) LoggerFactory.getLogger("LegacyConnector/Events").error("1.12.2 {} failed ({} so far)", what, failures, e);
    }

    private static void tick(net.minecraft.world.entity.player.Player player) {
        EntityPlayer view = null;
        for (var slot : SLOTS) {
            Item item = legacy(player, slot);
            if (item == null) continue;
            try {
                if (view == null) view = EventBridge1122.player(player);
                if (view == null) return;
                legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$ignoreFieldMoves.set(view);
                item.onArmorTick(WorldBridge1122.wrap(player.level()), view, Stacks1122.view(player.getItemBySlot(slot)));
            } catch (RuntimeException | LinkageError e) {
                failed("onArmorTick of " + item.getClass().getName(), e);
            } finally {
                legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$ignoreFieldMoves.remove();
            }
        }
        if (view != null) Stacks1122.flushViews();
    }

    /** One hit of the game on an entity in special armour, from its absorption to the wear of the other pieces. */
    public static final class Hit {
        private final java.lang.ref.WeakReference<LivingEntity> entity;
        private final java.lang.ref.WeakReference<net.minecraft.world.damagesource.DamageSource> source;
        private EntityLivingBase asked;
        /** What every worn {@code ItemArmor} loses; 0 when the special pieces left nothing of the hit or no armour counts against it. */
        public int wear;

        private Hit(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, EntityLivingBase asked) {
            this.entity = new java.lang.ref.WeakReference<>(entity);
            this.source = new java.lang.ref.WeakReference<>(source);
            this.asked = asked;
        }
    }

    private static final ThreadLocal<Hit> HIT = new ThreadLocal<>();

    /** For {@code applyArmor}: the hit the game is asking about for this entity, once; null for a mod's own call. */
    public static Hit takeHit(EntityLivingBase entity) {
        Hit hit = HIT.get();
        if (hit == null || hit.asked == null || hit.asked != entity) return null;
        hit.asked = null;
        return hit;
    }

    private static float absorb(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, DamageContainer container, float reduction) {
        float before = container.getNewDamage();
        if (before <= 0.0F) return reduction;
        try {
            if (!(EntityBridge1122.wrap(entity) instanceof EntityLivingBase victim)) return reduction;
            NonNullList<ItemStack> worn = NonNullList.withSize(4, ItemStack.EMPTY);
            for (int i = 0; i < SLOTS.length; i++) {
                if (legacy(entity, SLOTS[i]) instanceof ISpecialArmor) worn.set(i, Stacks1122.view(entity.getItemBySlot(SLOTS[i])));
            }
            Hit hit = new Hit(entity, source, victim);
            HIT.set(hit);
            float left;
            try {
                left = ISpecialArmor.ArmorProperties.applyArmor(victim, worn, DamageSource.mcc$of(source), before);
            } finally {
                hit.asked = null;
                // hits that a piece's own code dealt meanwhile are over
                HIT.set(hit);
            }
            Stacks1122.flushViews();
            if (left >= before) return reduction;
            if (left <= 0.0F) return before;
            container.setNewDamage(left);
            return reduction * (left / before);
        } catch (RuntimeException | LinkageError e) {
            HIT.remove();
            failed("ISpecialArmor", e);
            return reduction;
        }
    }

    /**
     * Every worn {@code ItemArmor} of a player loses max(1, damage / 4) durability for a hit armor counts against; beside special armour, a quarter of what
     * that left of the hit. The special pieces themselves have worn in {@code applyArmor}.
     */
    private static void wear(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player player) || player.level().isClientSide()) return;
        Hit hit = HIT.get();
        int amount;
        if (hit != null && hit.entity.get() == player && hit.source.get() == e.getSource()) {
            HIT.remove();
            if (hit.wear <= 0) return;
            amount = hit.wear;
        } else {
            if (e.getSource().is(DamageTypeTags.BYPASSES_ARMOR) || e.getOriginalDamage() <= 0.0F) return;
            amount = Math.max(1, (int) (e.getOriginalDamage() / 4.0F));
        }
        for (var slot : SLOTS) {
            Item item = legacy(player, slot);
            var stack = player.getItemBySlot(slot);
            if (item instanceof ItemArmor && !(item instanceof ISpecialArmor) && stack.isDamageableItem())
                stack.hurtAndBreak(org.kylebeep.legacyconnector.v1_12_2.adapter.OwnWear1122.hit(stack, amount), player, slot);
        }
    }
}
