package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's {@code getTotalArmorValue} adds up what is worn when it is asked, not what was worn at the last tick. */
class WornArmour1710Test {
    public static class Bare extends EntityMob {
        public Bare(World world) {
            super(world);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** What the game's tick does with the armour: the old pieces' modifiers off the attribute, the new ones' on it, and the pieces remembered. */
    @SuppressWarnings("unchecked")
    private static void tick(LivingEntity mob) throws ReflectiveOperationException {
        var field = LivingEntity.class.getDeclaredField("lastArmorItemStacks");
        field.setAccessible(true);
        var last = (List<net.minecraft.world.item.ItemStack>) field.get(mob);
        var armour = mob.getAttribute(Attributes.ARMOR);
        for (var slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            var worn = mob.getItemBySlot(slot);
            last.get(slot.getIndex()).forEachModifier(slot, (a, m) -> { if (a.equals(Attributes.ARMOR)) armour.removeModifier(m.id()); });
            worn.forEachModifier(slot, (a, m) -> { if (a.equals(Attributes.ARMOR)) armour.addOrUpdateTransientModifier(m); });
            last.set(slot.getIndex(), worn.copy());
        }
    }

    @Test
    void whatIsPutOnCountsAtOnceAndOnlyOnce() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        try (var events = new GameEvents().running(level.getServer())) {
            check(HostedMob1710.in(Bare.class, level));
        }
    }

    private static void check(Bare mob) throws ReflectiveOperationException {
        var host = HostedMob1710.host(mob);
        int none = mob.getTotalArmorValue();
        mob.setCurrentItemOrArmor(3, new ItemStack(Items.diamond_chestplate));
        mob.setCurrentItemOrArmor(1, new ItemStack(Items.iron_boots));
        assertEquals(none + 8 + 2, mob.getTotalArmorValue(), "before the tick");
        assertEquals(none + 8 + 2, host.getArmorValue(), "a hit counts it too");
        tick(host);
        assertEquals(none + 8 + 2, mob.getTotalArmorValue(), "after the tick");
        mob.setCurrentItemOrArmor(3, new ItemStack(Items.iron_chestplate));
        assertEquals(none + 6 + 2, mob.getTotalArmorValue(), "changed");
        mob.setCurrentItemOrArmor(3, null);
        assertEquals(none + 2, mob.getTotalArmorValue(), "taken off");
        tick(host);
        assertEquals(none + 2, mob.getTotalArmorValue(), "after the next tick");
    }
}
