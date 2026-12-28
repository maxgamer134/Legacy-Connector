package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Which weighted alternative a submodel of a mod loader's variant belongs to, read from the key its model is made under. */
class LoaderSubKeys1122Test {
    private static Assets1122.LoaderSub sub(String key) {
        var matcher = Assets1122.modelKey(key);
        assertTrue(matcher.matches(), key);
        return Assets1122.loaderSub(matcher, Identifier.parse("test:pile"), 3, "test", "block/part", new JsonObject(), null);
    }

    @Test
    void aPartOfEveryAlternative() {
        assertEquals(-1, sub("meta_3_sub2").alternative());
        assertEquals(2, sub("meta_3_sub2").index());
        assertEquals(-1, sub("state_14_sub0").alternative());
    }

    @Test
    void aPartOfOneAlternative() {
        var third = sub("meta_3_2_c0_sub1");
        assertEquals(2, third.alternative());
        assertEquals(0, third.choice());
        assertEquals(1, third.index());
        var single = sub("state_14_c5_sub0");
        assertEquals(0, single.alternative());
        assertEquals(5, single.choice());
    }

    @Test
    void otherModelsAreNotOfAVariant() {
        assertFalse(Assets1122.modelKey("meta_3_LCutout0").matches());
        assertFalse(Assets1122.modelKey("inventory").matches());
        assertEquals(null, matched("meta_3_2").group("sub"));
        assertEquals("2", matched("meta_3_2").group("alt"));
    }

    private static java.util.regex.Matcher matched(String key) {
        var matcher = Assets1122.modelKey(key);
        assertTrue(matcher.matches());
        return matcher;
    }
}
