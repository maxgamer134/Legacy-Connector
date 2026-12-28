package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** A player saved with the copy an older version made of a weapon's modifier is as fast as any other again. */
class StrayWeaponModifiers1122Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static AttributeModifier modifier(String id, double amount) {
        return new AttributeModifier(Identifier.parse(id), amount, Operation.ADD_VALUE);
    }

    @Test
    void onlyTheSavedCopiesGo() throws ReflectiveOperationException {
        var player = Allocated.of(net.minecraft.world.entity.decoration.ArmorStand.class);
        var attributes = new AttributeMap(AttributeSupplier.builder().add(Attributes.ATTACK_SPEED, 4.0).add(Attributes.ATTACK_DAMAGE, 1.0).build());
        Allocated.set(player, LivingEntity.class, "attributes", attributes);
        var speed = attributes.getInstance(Attributes.ATTACK_SPEED);
        // the id and amount of the report
        speed.addPermanentModifier(modifier("legacyconnector:modifier/2b9ec2c2-bf9a-3727-b32d-263c40afbf4b", -2.5));
        speed.addPermanentModifier(modifier("legacyconnector:modifier/fa233e1c-4180-4865-b01b-bcce9785aca3", -2.5));
        speed.addPermanentModifier(modifier("legacyconnector:modifier/00000000-0000-0001-0000-000000000002", 1.0));
        speed.addTransientModifier(new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.4, Operation.ADD_VALUE));
        assertEquals(2, AttributeView1122.removeStrayCopies(player));
        assertEquals(4.0 + 1.0 - 2.4, speed.getValue(), 1.0E-9);
        assertTrue(speed.hasModifier(Item.BASE_ATTACK_SPEED_ID), "the held weapon's own");
        assertFalse(speed.hasModifier(Identifier.parse("legacyconnector:modifier/2b9ec2c2-bf9a-3727-b32d-263c40afbf4b")));
        assertEquals(0, AttributeView1122.removeStrayCopies(player));
    }
}
