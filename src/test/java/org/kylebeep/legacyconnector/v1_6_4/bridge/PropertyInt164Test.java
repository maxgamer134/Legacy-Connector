package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraftforge.common.config.Property;
import org.junit.jupiter.api.Test;

class PropertyInt164Test {
    @Test
    void aSettingThatIsNoWholeNumberIsMinusOne() {
        assertEquals(-1, Redirects164.propertyInt(new Property("a", "0.25", Property.Type.DOUBLE)));
        assertEquals(-1, Redirects164.propertyInt(new Property("a", "x", Property.Type.INTEGER).setDefaultValue("7")));
        assertEquals(5, Redirects164.propertyInt(new Property("a", "5", Property.Type.INTEGER)));
    }
}
