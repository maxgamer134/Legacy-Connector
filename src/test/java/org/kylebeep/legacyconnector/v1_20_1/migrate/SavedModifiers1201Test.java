package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The tag 1.20.1's {@code AttributeModifier.save()} wrote. */
class SavedModifiers1201Test {
    private static final UUID ID = UUID.fromString("0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theFourKeysOfTheOldTag() {
        AttributeModifier modifier = HolderCompat.newModifier(ID, "speed", 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        CompoundTag tag = SavedModifiers1201.save(modifier);
        assertEquals(Set.of("Name", "Amount", "Operation", "UUID"), tag.getAllKeys());
        assertEquals(0.25, tag.getDouble("Amount"));
        assertEquals(2, tag.getInt("Operation"));
        assertEquals(ID, tag.getUUID("UUID"));
        assertEquals(modifier, SavedModifiers1201.load(tag));
    }

    @Test
    void aModifierOfTheGameKeepsItsId() {
        AttributeModifier modifier = new AttributeModifier(ResourceLocation.withDefaultNamespace("sprinting"), 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        assertEquals(modifier, SavedModifiers1201.load(SavedModifiers1201.save(modifier)));
        assertEquals(modifier, SavedModifiers1201.load(modifier.save()), "the game's own form");
    }

    @Test
    void whatIsNoModifierIsNone() {
        assertNull(SavedModifiers1201.load(new CompoundTag()));
        CompoundTag tag = SavedModifiers1201.save(HolderCompat.newModifier(ID, "speed", 1, AttributeModifier.Operation.ADD_VALUE));
        tag.putInt("Operation", 7);
        assertNull(SavedModifiers1201.load(tag));
    }
}
