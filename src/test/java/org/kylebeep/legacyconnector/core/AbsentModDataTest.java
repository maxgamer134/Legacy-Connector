package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class AbsentModDataTest {
    private static CompoundTag tag(String key, String value) {
        CompoundTag t = new CompoundTag();
        t.putString(key, value);
        return t;
    }

    @Test
    void capabilitiesOfAMissingModComeBack() {
        CompoundTag persistent = new CompoundTag();
        CompoundTag saved = new CompoundTag();
        saved.put("gone:magic", tag("level", "7"));
        saved.put("here:bag", tag("size", "9"));
        AbsentModData.caps(persistent, saved, Set.of("here:bag"), "here"::equals);
        // the session without the mod writes only its own part; the player dies on the way
        CompoundTag rewritten = new CompoundTag();
        rewritten.put("here:bag", tag("size", "9"));
        AbsentModData.caps(persistent, rewritten, Set.of("here:bag"), "here"::equals);
        CompoundTag respawned = new CompoundTag();
        AbsentModData.carry(persistent, respawned);
        CompoundTag read = AbsentModData.caps(respawned, rewritten, Set.of("here:bag", "gone:magic"), id -> true);
        assertEquals("7", read.getCompoundOrEmpty("gone:magic").getStringOr("level", ""));
        assertFalse(rewritten.contains("gone:magic"), "the given tag is not changed");
        assertFalse(AbsentModData.any(respawned));
    }

    @Test
    void anUnattachedCapabilityOfAnInstalledModIsNotKept() {
        CompoundTag persistent = new CompoundTag();
        CompoundTag saved = new CompoundTag();
        saved.put("here:sometimes", tag("a", "b"));
        saved.put("Parent", tag("a", "b"));
        AbsentModData.caps(persistent, saved, Set.of(), "here"::equals);
        assertFalse(AbsentModData.any(persistent));
    }

    @Test
    void extendedPropertiesOfAMissingModComeBack() {
        CompoundTag persistent = new CompoundTag();
        AbsentModData.wrote(persistent, "magic", List.of("MagicData"));
        AbsentModData.wrote(persistent, "bag", List.of("Bag"));
        CompoundTag saved = new CompoundTag();
        saved.put("MagicData", tag("level", "7"));
        saved.put("Bag", tag("size", "9"));
        AbsentModData.extended(persistent, saved, Set.of("bag"));
        CompoundTag rewritten = new CompoundTag();
        rewritten.put("Bag", tag("size", "3"));
        AbsentModData.extended(persistent, rewritten, Set.of("bag"));
        CompoundTag read = AbsentModData.extended(persistent, rewritten, Set.of("bag", "magic"));
        assertEquals("7", read.getCompoundOrEmpty("MagicData").getStringOr("level", ""));
        assertEquals("3", read.getCompoundOrEmpty("Bag").getStringOr("size", ""));
    }

    @Test
    void anOldCopyNeverComesBackOverALaterSave() {
        CompoundTag persistent = new CompoundTag();
        AbsentModData.wrote(persistent, "magic", List.of("Cursed"));
        // a property registered on join: not there at the load, so its data is put aside
        AbsentModData.extended(persistent, tag("Cursed", "yes"), Set.of());
        assertTrue(AbsentModData.any(persistent));
        // then there, reset by the mod: it writes nothing any more
        AbsentModData.wrote(persistent, "magic", List.of());
        assertFalse(AbsentModData.any(persistent));
        // another mod version registers it at the load
        CompoundTag read = AbsentModData.extended(persistent, new CompoundTag(), Set.of("magic"));
        assertFalse(read.contains("Cursed"));
    }

    @Test
    void onlyEntriesWithNoProviderAreCountedAsUnattached() {
        CompoundTag saved = new CompoundTag();
        saved.put("here:bag", tag("a", "b"));
        saved.put("Parent", tag("a", "b"));
        assertTrue(AbsentModData.unattached(saved, Set.of("here:bag")).isEmpty());
    }

    @Test
    void whatThePropertyWritesNowWins() {
        CompoundTag persistent = new CompoundTag();
        AbsentModData.wrote(persistent, "magic", List.of("MagicData"));
        AbsentModData.extended(persistent, tag("MagicData", "old"), Set.of());
        assertTrue(AbsentModData.any(persistent));
        CompoundTag read = AbsentModData.extended(persistent, tag("MagicData", "new"), Set.of("magic"));
        assertEquals("new", read.getStringOr("MagicData", ""));
    }
}
