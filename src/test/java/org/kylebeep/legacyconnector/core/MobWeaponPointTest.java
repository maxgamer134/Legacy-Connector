package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mob has the point of an old sword that the attack cooldown costs a player. */
class MobWeaponPointTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static double strength(LivingEntity bearer) {
        return bearer.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    @Test
    void whileItHoldsTheSword() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var bus = BusBuilder.builder().build();
        MobWeaponPoint.listen(bus, "test", stack -> stack.is(Items.STICK));
        MobWeaponPoint.listen(bus, "other", stack -> false); // the other versions' mods say nothing of it
        var zombie = new Zombie(level);
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        double bare = strength(zombie), his = strength(player);
        ItemStack sword = new ItemStack(Items.STICK), none = ItemStack.EMPTY;
        bus.post(new LivingEquipmentChangeEvent(zombie, EquipmentSlot.OFFHAND, none, sword));
        assertEquals(bare, strength(zombie));
        bus.post(new LivingEquipmentChangeEvent(zombie, EquipmentSlot.MAINHAND, none, sword));
        bus.post(new LivingEquipmentChangeEvent(zombie, EquipmentSlot.MAINHAND, sword, sword.copy()));
        assertEquals(bare + 1, strength(zombie));
        bus.post(new LivingEquipmentChangeEvent(zombie, EquipmentSlot.MAINHAND, sword, none));
        assertEquals(bare, strength(zombie));
        bus.post(new LivingEquipmentChangeEvent(player, EquipmentSlot.MAINHAND, none, sword));
        assertEquals(his, strength(player), "a player has the cooldown");
        var id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "held_sword_test");
        MobWeaponPoint.held(zombie, id, true);
        assertEquals(0, zombie.getAttribute(Attributes.ATTACK_DAMAGE).save().getList("modifiers", 10).size(), "saved it would be counted twice");
    }
}
