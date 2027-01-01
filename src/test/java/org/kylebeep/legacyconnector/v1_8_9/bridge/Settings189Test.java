package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import legacyconnector.v1_12_2.net.minecraftforge.common.config.Property;
import org.junit.jupiter.api.Test;

/** {@code Property.getInt()} as Forge for 1.8.9 answers it. */
class Settings189Test {
    private static int ask(String value, String usual) {
        return Redirects189.settingNumber(new Property("a", value, Property.Type.STRING).setDefaultValue(usual));
    }

    @Test
    void theValueThenTheDefault() {
        assertEquals(5, ask("5", "1.0"), "the default is not read for a whole number");
        assertEquals(7, ask("2.0", "7"));
        assertThrows(NumberFormatException.class, () -> ask("2.0", "1.0"));
        assertThrows(NumberFormatException.class, () -> new Property("a", "5", Property.Type.STRING).setDefaultValue("1.0").getInt(), "1.9 and later");
    }

    @Test
    void aSettingWithoutACommentHasAnEmptyOne() {
        assertEquals("", Redirects189.settingComment(new Property("a", "5", Property.Type.INTEGER)));
        assertEquals("", Redirects189.settingComment(new Property("a", new String[] {"5"}, Property.Type.INTEGER)));
        Property given = new Property("a", "5", Property.Type.INTEGER);
        given.setComment("how many");
        assertEquals("how many", Redirects189.settingComment(given));
        var settings = new legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration();
        assertNull(Redirects189.settingComment(settings.get("general", "a", "5")), "a configuration writes what it was given, null too");
    }
}
