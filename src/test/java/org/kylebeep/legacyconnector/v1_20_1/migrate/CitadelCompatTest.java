package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.util.TriState;
import org.junit.jupiter.api.Test;

/** Citadel 1.20.1 API the 2.7 build (1.21.1) lost ({@link CitadelCompat}). */
class CitadelCompatTest {
    /** A Citadel 2.7 event with a TriState result. */
    public static final class WithResult {
        private TriState result = TriState.DEFAULT;

        public void setResult(TriState result) {
            this.result = result;
        }

        public TriState getResult() {
            return result;
        }
    }

    /** A Citadel 2.7 event without a result. */
    public static final class WithoutResult {
    }

    @Test
    void aResultReachesTheEventThatHasOne() {
        WithResult event = new WithResult();
        CitadelCompat.setResult(event, Event$Result.DENY);
        assertEquals(TriState.FALSE, event.getResult());
        assertEquals(Event$Result.DENY, CitadelCompat.getResult(event));
        CitadelCompat.setResult(event, Event$Result.ALLOW);
        assertEquals(Event$Result.ALLOW, CitadelCompat.getResult(event));
    }

    @Test
    void anEventWithoutAResultIgnoresOneAsForgeEventsDid() {
        WithoutResult event = new WithoutResult();
        CitadelCompat.setResult(event, Event$Result.ALLOW);
        assertEquals(Event$Result.DEFAULT, CitadelCompat.getResult(event));
    }

    @Test
    void theArmorMaterialStandInKeepsCitadelsNumbers() {
        CitadelCompat.CustomArmorMaterial m = new CitadelCompat.CustomArmorMaterial("example", 40, new int[] {3, 8, 6, 3}, 12, null, 2.5F, 0.1F);
        // durability is the same for every piece; protection is indexed by the piece (helmet first, as ArmorItem.Type lists them)
        assertEquals(40, m.getDurabilityForType(ArmorItem.Type.HELMET));
        assertEquals(40, m.getDurabilityForType(ArmorItem.Type.BOOTS));
        assertEquals(3, m.getDefenseForType(ArmorItem.Type.HELMET));
        assertEquals(8, m.getDefenseForType(ArmorItem.Type.CHESTPLATE));
        assertEquals(6, m.getDefenseForType(ArmorItem.Type.LEGGINGS));
        assertEquals(3, m.getDefenseForType(ArmorItem.Type.BOOTS));
        assertEquals(12, m.getEnchantmentValue());
        assertEquals(2.5F, m.getToughness());
        assertEquals(0.1F, m.getKnockbackResistance());
        assertEquals("example", m.getName());
    }
}
