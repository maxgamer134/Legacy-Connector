package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.degraded.Degraded;

/** A read of a field 1.21.1 lacks goes on with a default: it is counted and named in the report, and never throws. */
class ReadOfMissingField1201Test {
    @AfterEach
    void back() {
        SoftLink1201Runtime.setStrictForTests(null);
    }

    @Test
    void eachReadIsCountedUnderTheField() {
        String site = "net/minecraft/util/Mth.lcMissingField:J @ tick";
        for (int i = 0; i < 3; i++) SoftLink1201Runtime.fieldDefaulted(site);
        Degraded.flushForReport();
        assertArrayEquals(new long[] {1, 3}, Degraded.totals(Degraded.Category.SOFT_LINK, key -> key.contains("lcMissingField")));
        SoftLink1201Runtime.setStrictForTests(true);
        assertDoesNotThrow(() -> SoftLink1201Runtime.fieldDefaulted(site));
    }
}
