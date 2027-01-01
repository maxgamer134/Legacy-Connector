package org.kylebeep.legacyconnector.v1_13_2.client;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The models a 1.13.2 armor layer made itself are the ones worn: one for the legs, one for the rest. */
class ArmorLayer1132Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void theModelOfASlot() {
        var roots = LayerDefinitions.createRoots();
        var inner = new HumanoidModel<>(roots.get(ModelLayers.PLAYER_INNER_ARMOR).bakeRoot());
        var outer = new HumanoidModel<>(roots.get(ModelLayers.PLAYER_OUTER_ARMOR).bakeRoot());
        var own = new HumanoidModel<>(roots.get(ModelLayers.PLAYER_OUTER_ARMOR).bakeRoot());
        assertSame(inner, ArmorLayer1132.pick(EquipmentSlot.LEGS, inner, outer, own));
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.FEET}) {
            assertSame(outer, ArmorLayer1132.pick(slot, inner, outer, own));
        }
        assertSame(own, ArmorLayer1132.pick(EquipmentSlot.HEAD, inner, null, own));
        assertSame(own, ArmorLayer1132.pick(EquipmentSlot.HEAD, inner, new CreeperModel<>(roots.get(ModelLayers.CREEPER).bakeRoot()), own));
    }
}
