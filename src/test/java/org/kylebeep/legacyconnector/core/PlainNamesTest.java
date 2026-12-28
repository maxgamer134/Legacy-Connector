package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The plain names of a mod's older copy that runs beside the newer one. */
class PlainNamesTest {
    private static final Map<String, Map<String, String>> UNITS = Map.of("magic", Map.of("1.12.2", "magic_l1122"));

    private static MappedRegistry<String> registry(String... names) {
        MappedRegistry<String> registry = new MappedRegistry<>(ResourceKey.createRegistryKey(Identifier.parse("test:things")), Lifecycle.stable());
        for (String name : names) Registry.register(registry, Identifier.parse(name), name);
        return registry;
    }

    @Test
    void aNameOnlyTheOlderCopyHasLeadsToIt() {
        var registry = registry("magic:altar", "magic_l1122:altar", "magic_l1122:sigil", "other:sigil", "magic_l1710:rune");
        assertNull(registry.getValue(Identifier.parse("magic:sigil")));
        assertEquals(1, PlainNames.addAliases(registry, UNITS));
        assertEquals("magic_l1122:sigil", registry.getValue(Identifier.parse("magic:sigil")));
        assertEquals("magic:altar", registry.getValue(Identifier.parse("magic:altar")), "a name both have is the newer copy's");
        assertEquals("magic_l1122:altar", registry.getValue(Identifier.parse("magic_l1122:altar")));
        assertNull(registry.getValue(Identifier.parse("magic:rune")), "no copy of that version runs");
        assertFalse(registry.keySet().contains(Identifier.parse("magic:sigil")), "not listed twice");
        assertEquals(0, PlainNames.addAliases(registry, UNITS), "once");
    }

    @Test
    void aFormerNameOfTheNewerCopyStaysItsOwn() {
        var registry = registry("magic:orb", "magic_l1122:old_orb");
        registry.addAlias(Identifier.parse("magic:old_orb"), Identifier.parse("magic:orb"));
        assertEquals(0, PlainNames.addAliases(registry, UNITS));
        assertEquals("magic:orb", registry.getValue(Identifier.parse("magic:old_orb")));
    }

    /** An old world's names are changed only where the newer copy does not have them: an alias of ours does not count as having. */
    @Test
    void anAliasIsNotTheNewerCopysName() {
        Identifier plain = Identifier.parse("magic:sigil");
        assertTrue(PlainNames.leads(plain, Identifier.parse("magic_l1122:sigil"), UNITS));
        assertFalse(PlainNames.leads(plain, plain, UNITS));
        assertFalse(PlainNames.leads(plain, Identifier.parse("magic:orb"), UNITS));
        assertFalse(PlainNames.leads(plain, Identifier.parse("other_l1122:sigil"), UNITS));
    }
}
