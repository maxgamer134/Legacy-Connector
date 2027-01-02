package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/** A mod that checks usercache.json parses each {@code expiresOn} with the game's date format and deletes the file when one fails. */
class UserCacheDates1710Test {
    @Test
    void theDatesTodaysGameWritesAreRead() throws Exception {
        String written = "2027-02-01 19:47:00 +0100";
        assertNotNull(legacyconnector.v1_7_10.net.minecraft.server.management.PlayerProfileCache.dateFormat.parse(written));
        assertNotNull(legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache.DATE_FORMAT.parse(written));
    }
}
