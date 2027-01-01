package legacyconnector.v1_6_4.forward;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraftforge.common.config.Property;
import org.junit.jupiter.api.Test;

/** {@code Property.getInt()} as Forge had it up to 1.6.4. */
class Settings164Test {
    @Test
    void aSettingThatIsNoWholeNumberIsMinusOne() {
        assertEquals(-1, Forward164.settingNumber(new Property("a", "-1.0", Property.Type.DOUBLE)), "the value and the default are decimals");
        assertEquals(-1, Forward164.settingNumber(new Property("a", "x", Property.Type.INTEGER).setDefaultValue("7")), "the default was not asked");
        assertEquals(-1, Forward164.settingNumber(new Property("a", "", Property.Type.STRING)));
        assertEquals(12, Forward164.settingNumber(new Property("a", "12", Property.Type.INTEGER)));
    }
}
