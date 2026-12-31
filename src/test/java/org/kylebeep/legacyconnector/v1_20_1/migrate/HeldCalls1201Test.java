package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorMaterials;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Hooks of a call whose registry object is in a holder now: the handler sees the object, the call gets a holder. */
class HeldCalls1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theObjectKeepsItsHolderAndAnotherGetsItsOwn() {
        assertSame(Attributes.ARMOR.value(), HeldCalls1201.value(Attributes.ARMOR));
        assertSame(Attributes.ARMOR, HeldCalls1201.replaced(Attributes.ARMOR, Attributes.ARMOR.value()));
        assertEquals(Attributes.LUCK, HeldCalls1201.replaced(Attributes.ARMOR, Attributes.LUCK.value()));
        assertEquals(MobEffects.POISON, HeldCalls1201.answered(MobEffects.POISON.value(), null));
        assertEquals(SoundEvents.ARMOR_EQUIP_IRON.value(), HeldCalls1201.replaced(null, SoundEvents.ARMOR_EQUIP_IRON.value()).value());
        assertSame(LegacyArmorMaterials.IRON, HeldCalls1201.value(ArmorMaterials.IRON));
        assertEquals(ArmorMaterials.GOLD, HeldCalls1201.replaced(ArmorMaterials.IRON, LegacyArmorMaterials.GOLD));
        assertNull(HeldCalls1201.value(null));
        assertNull(HeldCalls1201.replaced(Attributes.ARMOR, null));
    }

    @Test
    void theOperationTakesAndAnswersObjects() {
        Object[] got = new Object[1];
        Operation<Object> call = a -> {
            got[0] = a[1];
            return MobEffects.POISON;
        };
        Object[] given = {"entity", Attributes.ARMOR, 3};
        Operation<Object> old = HeldCalls1201.operation(call, given, "0,h1,2>h");
        assertSame(MobEffects.POISON.value(), old.call("entity", Attributes.LUCK.value(), 3));
        assertEquals(Attributes.LUCK, (Holder<?>) got[0]);
        assertSame(MobEffects.POISON, HeldCalls1201.operation(call, given, "0,h1,2").call("entity", Attributes.ARMOR.value(), 3));
        assertSame(Attributes.ARMOR, got[0]);
    }
}
