package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.BeforeAll;
import org.kylebeep.legacyconnector.core.HitSide;
import org.junit.jupiter.api.Test;

/** Protection and after-hit effects of 1.14.4 to 1.20.1 mods' own enchantments (#717). */
class EnchantmentCombat1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static <T> T bare(Class<T> type) throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (T) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type); // an entity without a world
    }

    private static final List<String> LOG = new ArrayList<>();

    private static final class Ench extends LegacyEnchantment {
        Ench() {
            super(Rarity.COMMON, LegacyEnchantmentCategory.WEAPON, new EquipmentSlot[] {EquipmentSlot.MAINHAND});
        }

        @Override
        public int getDamageProtection(int level, DamageSource source) {
            return level * 2;
        }

        @Override
        public void doPostHurt(LivingEntity victim, Entity attacker, int level) {
            LOG.add("hurt " + level);
        }

        @Override
        public void doPostAttack(LivingEntity attacker, Entity target, int level) {
            LOG.add("hits " + level);
        }
    }

    private static final class Mob extends Zombie {
        Map<EquipmentSlot, ItemStack> gear;

        Mob() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override
        public ItemStack getItemBySlot(EquipmentSlot slot) {
            return gear.getOrDefault(slot, ItemStack.EMPTY);
        }
    }

    private static ItemStack with(String id, int level) {
        var registry = new net.minecraft.core.MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        var definition = Enchantment.definition(net.minecraft.core.HolderSet.empty(), 1, 5, Enchantment.constantCost(1), Enchantment.constantCost(2), 1);
        var holder = registry.register(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(id)), new Enchantment(net.minecraft.network.chat.Component.literal(id),
                definition, net.minecraft.core.HolderSet.empty(), net.minecraft.core.component.DataComponentMap.EMPTY), net.minecraft.core.RegistrationInfo.BUILT_IN);
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.enchant(holder, level);
        return stack;
    }

    @Test
    void aModsEnchantmentsProtectAndAnswerAHit() throws Exception {
        net.minecraft.core.Registry.register(LegacyEnchantments.REGISTRY, Identifier.fromNamespaceAndPath("combattest", "ward"), new Ench());
        Mob hurt = bare(Mob.class), attacker = bare(Mob.class);
        hurt.gear = Map.of(EquipmentSlot.MAINHAND, with("combattest:ward", 1), EquipmentSlot.CHEST, with("combattest:ward", 2), EquipmentSlot.HEAD, with("minecraft:protection", 4));
        attacker.gear = Map.of(EquipmentSlot.MAINHAND, with("combattest:ward", 3), EquipmentSlot.FEET, with("othermod:modern", 3));
        assertEquals(4.0F, LegacyEnchantmentViews.ownProtection(hurt, null), "the armour's, not the held sword's nor vanilla's");
        LOG.clear();
        LegacyEnchantmentViews.ownAfterHit(hurt, attacker);
        assertEquals(List.of("hurt 1", "hurt 2", "hits 3"), LOG);
        // a mod may make one of 1.20.1's two calls: only the hit with its damage source is one-sided
        Object source = new Object();
        for (HitSide side : HitSide.values()) {
            LOG.clear();
            side.only(source, () -> LegacyEnchantmentViews.ownAfterHit(hurt, attacker, HitSide.VICTIM.asked(source), HitSide.ATTACKER.asked(source)));
            assertEquals(side == HitSide.VICTIM ? List.of("hurt 1", "hurt 2") : List.of("hits 3"), LOG);
            side.only(source, () -> assertTrue(HitSide.VICTIM.asked(attacker) && HitSide.ATTACKER.asked(attacker), "another hit inside it"));
        }
        assertTrue(HitSide.VICTIM.asked(source) && HitSide.ATTACKER.asked(source));
        // a mod's own doPostHurtEffects takes any attacker, or none
        LOG.clear();
        LegacyEnchantmentViews.ownAfterHit(hurt, null, true, true);
        assertEquals(List.of("hurt 1", "hurt 2"), LOG);
        assertTrue(!HitSide.VICTIM.alone(source));
        HitSide.VICTIM.only(source, () -> assertTrue(HitSide.VICTIM.alone(source) && !HitSide.ATTACKER.alone(source) && !HitSide.VICTIM.alone(attacker)));
    }
}
