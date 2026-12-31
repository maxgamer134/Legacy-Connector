package org.kylebeep.legacyconnector.core.problems;

import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.degraded.Ledgers;

/** Calls of unfinished API from outside the ledgers' package, whose own frames are left out of every stack ({@code LedgerStageTest}). */
public final class UnfinishedApiUser {
    private UnfinishedApiUser() {}

    public static void whileLoading(String key) {
        Ledgers.stub(key);
    }

    public static void whilePlaying(String key) {
        Ledgers.stub(key);
    }

    public static void missingMember(String key) {
        Degraded.note(Degraded.Category.SOFT_LINK, Degraded.OTHER, key, "m");
    }
}
