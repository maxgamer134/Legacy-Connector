package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testentries.HiddenTriggers1201;

/** A trigger registers under what its {@code getId()} answers, whether or not its class is public: the game called it through the interface. */
class OwnTriggerId1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.TRIGGER_TYPES).unfreeze();
    }

    @Test
    void aTriggerOfAClassThatIsNotPublicKeepsItsId() {
        PlayerTrigger trigger = HiddenTriggers1201.make();
        MiscCompat.registerTrigger(trigger);
        assertEquals(ResourceLocation.parse("triggertest:rang"), BuiltInRegistries.TRIGGER_TYPES.getKey(trigger));
    }
}
