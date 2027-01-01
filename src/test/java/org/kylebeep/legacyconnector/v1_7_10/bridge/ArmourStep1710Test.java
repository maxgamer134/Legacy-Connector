package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.LegacyEntitySlots;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import testmod1710.SpecialArmour1710.Plate;
import testmod1710.SpecialArmour1710.Wearer;

/**
 * Forge 1.7.10 ran {@code ApplyArmor} in {@code EntityPlayer.damageEntity}: behind the hurt cooldown, with what a stronger hit adds, and for players
 * alone. {@code EntityLivingBase.applyArmorCalculations} takes 4% for each point and its {@code damageArmor} is empty (read from the bytecode).
 */
class ArmourStep1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A player of the game who is nothing but what they wear. */
    private static class Real extends Player implements LegacyEntitySlots {
        private Map<EquipmentSlot, ItemStack> worn;
        private Object view;
        private ServerLevel level;
        private ItemStack held;

        private Real() {
            super(null, null, 0, null);
        }

        @Override public Level level() { return level; }
        @Override public ItemStack getItemBySlot(EquipmentSlot slot) { return worn.getOrDefault(slot, ItemStack.EMPTY); }
        @Override public AttributeInstance getAttribute(Holder<Attribute> attribute) { return new AttributeInstance(attribute, changed -> {}); }
        @Override public double getAttributeValue(Holder<Attribute> attribute) { return 0.0D; }
        @Override public boolean hasInfiniteMaterials() { return false; }
        @Override public boolean isUsingItem() { return held != null; }
        @Override public ItemStack getUseItem() { return held; }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) {}
        @Override public Object legacyconnector$slot1122() { return null; }
        @Override public void legacyconnector$setSlot1122(Object value) {}
    }

    private static class Mob extends Zombie {
        private Map<EquipmentSlot, ItemStack> worn;
        private ServerLevel level;

        private Mob() {
            super(null);
        }

        @Override public Level level() { return level; }
        @Override public ItemStack getItemBySlot(EquipmentSlot slot) { return worn.getOrDefault(slot, ItemStack.EMPTY); }
        @Override public AttributeInstance getAttribute(Holder<Attribute> attribute) { return new AttributeInstance(attribute, changed -> {}); }
        @Override public double getAttributeValue(Holder<Attribute> attribute) { return 0.0D; }
    }

    private static ItemStack stack(legacyconnector.v1_7_10.net.minecraft.item.Item legacy) throws Exception {
        var registry = OpenItemRegistry.open();
        try {
            var properties = new net.minecraft.world.item.Item.Properties();
            if (legacy.isDamageable()) properties.durability(legacy.getMaxDamage() + 1);
            var host = new LegacyItemAdapter(legacy, 0, properties);
            legacy.mcc$variants.put(0, host);
            return new ItemStack(Holder.direct(host));
        } finally {
            registry.restore();
        }
    }

    private static Real player(ItemStack chest) throws Exception {
        var player = Allocated.of(Real.class);
        player.level = Allocated.of(ServerLevel.class);
        player.view = Allocated.of(Wearer.class);
        player.worn = new EnumMap<>(Map.of(EquipmentSlot.CHEST, chest));
        return player;
    }

    /** What the game does with one hit: its event, then, unless the cooldown ends it, the cooldown's share and the armour step. @return what is left */
    private static float hit(LivingEntity victim, float damage, float last, float modern) {
        var bus = BusBuilder.builder().build();
        LegacyArmor1710.register(bus);
        var source = new DamageSource(Holder.direct(new DamageType("cactus", 0.0F)));
        var container = new DamageContainer(source, damage);
        bus.post(new LivingIncomingDamageEvent(victim, container));
        assertEquals(damage, container.getNewDamage(), "the cooldown compares the raw hit");
        if (damage <= last) return 0.0F;
        container.setReduction(DamageContainer.Reduction.INVULNERABILITY, last);
        container.setReduction(DamageContainer.Reduction.ARMOR, modern);
        return container.getNewDamage();
    }

    @Test
    void aHitInsideTheCooldownAsksNoPiece() throws Exception {
        var plate = new Plate(0.5, 1);
        var player = player(stack(plate));
        assertEquals(10.0F, hit(player, 20, 0, 0), 1.0E-4F);
        assertEquals("1 10", plate.asked + " " + plate.paid);
        for (int tick = 0; tick < 9; tick++) hit(player, 20, 20, 0);
        assertEquals("1 10", plate.asked + " " + plate.paid, "nine more, as of lava, do nothing");
        assertEquals(5.0F, hit(player, 30, 20, 0), 1.0E-4F);
        assertEquals("2 15", plate.asked + " " + plate.paid, "a stronger one counts for the 10 it adds");
    }

    @Test
    void aPieceWithoutPointsDoesNotWear() throws Exception {
        var plain = new ItemArmor(ItemArmor.ArmorMaterial.IRON, 0, 1) {};
        var points = ItemArmor.class.getField("damageReduceAmount");
        points.setAccessible(true);
        points.setInt(plain, 0);
        var chest = stack(plain);
        assertEquals(20.0F, hit(player(chest), 20, 0, 0), 1.0E-4F);
        assertEquals(0, chest.getDamageValue());
    }

    /** {@code (1 + damage) / 2}, of what the cooldown left and ahead of the armour. */
    @Test
    void aSwordHeldUp() throws Exception {
        var plate = new Plate(0.5, 1);
        var player = player(stack(plate));
        player.held = stack(new legacyconnector.v1_7_10.net.minecraft.item.ItemSword(legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial.IRON) {});
        assertEquals(2.75F, hit(player, 30, 20, 0), 1.0E-4F);
        assertEquals(2, plate.paid, "half of 5.5");
    }

    @Test
    void aMobsArmourCountsAndDoesNotWear() throws Exception {
        var plate = new Plate(1, 1);
        var mob = Allocated.of(Mob.class);
        mob.level = Allocated.of(ServerLevel.class);
        mob.worn = new EnumMap<>(Map.of(EquipmentSlot.CHEST, stack(plate)));
        assertEquals(20 * (25 - plate.damageReduceAmount) / 25.0F, hit(mob, 20, 0, 3), 1.0E-4F);
        assertEquals("0 0", plate.asked + " " + plate.paid);
        mob.worn.clear();
        assertEquals(17.0F, hit(mob, 20, 0, 3), 1.0E-4F, "without a legacy piece the game's own step stands");
    }
}
