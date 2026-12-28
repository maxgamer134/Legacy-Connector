package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** How the range of the game and the answer of Forge's method go together, and the range an old mod reads in creative mode. */
class ForgeReach1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theModsAnswerIsTheRange() {
        assertEquals(4.5D, ForgeReach1201.with(4.5D, 4.5D, 4.5D));
        assertEquals(13.5D, ForgeReach1201.with(4.5D, 4.5D, 13.5D));
        assertEquals(6.5D, ForgeReach1201.with(6.5D, 4.5D, 4.5D)); // a modern mod's hook alone
        assertEquals(15.5D, ForgeReach1201.with(6.5D, 4.5D, 13.5D));
    }

    @Test
    void theCreativeBonusIsLeftOut() {
        AttributeInstance range = new AttributeInstance(Attributes.ENTITY_INTERACTION_RANGE, i -> {});
        range.setBaseValue(3.0D);
        range.addTransientModifier(new AttributeModifier(ForgeReach1201.CREATIVE_ENTITY, 2.0D, AttributeModifier.Operation.ADD_VALUE));
        assertEquals(5.0D, range.getValue());
        assertEquals(3.0D, ForgeReach1201.without(range, ForgeReach1201.CREATIVE_ENTITY));
        range.addTransientModifier(new AttributeModifier(Identifier.parse("test:one"), 1.0D, AttributeModifier.Operation.ADD_VALUE));
        range.addTransientModifier(new AttributeModifier(Identifier.parse("test:half"), 0.5D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        range.addTransientModifier(new AttributeModifier(Identifier.parse("test:twice"), 1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        assertEquals(12.0D, ForgeReach1201.without(range, ForgeReach1201.CREATIVE_ENTITY));
        assertEquals(range.getValue(), ForgeReach1201.without(range, Identifier.parse("test:none")));
    }
}
