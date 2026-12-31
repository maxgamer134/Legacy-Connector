package legacyconnector.v1_7_10.net.minecraft.potion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10: field_77925_n is the colour HashMap, field_77926_o (potionPrefixes) the names. */
class PotionHelperFields1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theTwoFieldsAreTheOriginals() throws Exception {
        assertEquals(java.util.HashMap.class, PotionHelper.class.getField("field_77925_n").getType());
        assertEquals(32, PotionHelper.potionPrefixes.length);
        assertEquals("potion.prefix.awkward", PotionHelper.func_77905_c(16));
        PotionHelper.field_77925_n.clear();
        int color = PotionHelper.func_77915_a(8193, false);
        assertTrue(PotionHelper.field_77925_n.containsKey(8193));
        assertEquals(color, PotionHelper.field_77925_n.get(8193));
    }
}
