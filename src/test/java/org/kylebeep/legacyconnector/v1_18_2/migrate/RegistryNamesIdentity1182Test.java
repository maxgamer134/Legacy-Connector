package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Registry entries whose {@code hashCode}/{@code equals} use their registry name (Astral Sorcery 1.16's {@code Constellation}): the layer's per-entry
 * maps are keyed by identity, so asking for the name never calls back into the entry's {@code hashCode} (it used to recurse until a StackOverflowError).
 */
class RegistryNamesIdentity1182Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** An entry as a 1.16 mod writes it: equal by registry name, hashed by it. */
    static final class NamedByRegistry {
        @Override
        public int hashCode() {
            Identifier name = RegistryNames1182.getRegistryName(this);
            return name == null ? 0 : name.hashCode();
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof NamedByRegistry other)) return false;
            Identifier name = RegistryNames1182.getRegistryName(this);
            return name != null && name.equals(RegistryNames1182.getRegistryName(other));
        }
    }

    @Test
    void aNameSetByTheModIsReadWithoutCallingTheEntrysHashCode() {
        NamedByRegistry entry = new NamedByRegistry();
        Identifier name = Identifier.fromNamespaceAndPath("astralsorcery", "discidia");
        RegistryNames1182.setRegistryName(entry, name);
        assertEquals(name, RegistryNames1182.getRegistryName(entry));
        assertEquals(name.hashCode(), entry.hashCode());
    }

    @Test
    void twoEntriesEqualByNameKeepTheirOwnNamesAndDelegates() {
        NamedByRegistry a = new NamedByRegistry();
        NamedByRegistry b = new NamedByRegistry();
        Identifier name = Identifier.fromNamespaceAndPath("test", "same");
        RegistryNames1182.setRegistryName(a, name);
        RegistryNames1182.setRegistryName(b, Identifier.fromNamespaceAndPath("test", "other"));
        assertEquals(name, RegistryNames1182.getRegistryName(a));
        RegistryNames1182.setRegistryName(b, name);
        assertEquals(a, b);
        assertSame(RegistryNames1182.delegate(a), RegistryNames1182.delegate(a));
        assertNotSame(RegistryNames1182.delegate(a), RegistryNames1182.delegate(b));
        assertSame(a, RegistryNames1182.delegate(a).get());
        assertSame(b, RegistryNames1182.delegate(b).get());
    }

    /** A serializer of a mod on the layer's stand-in base class, as the loot modifier registry reads it before anything named it. */
    static final class UnnamedSerializer extends org.kylebeep.legacyconnector.v1_18_2.loot.GlobalLootModifierSerializer1182<
            net.neoforged.neoforge.common.loot.IGlobalLootModifier> {
        @Override
        public net.neoforged.neoforge.common.loot.IGlobalLootModifier read(Identifier location, com.google.gson.JsonObject object,
                net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] conditions) {
            return null;
        }

        @Override
        public com.google.gson.JsonObject write(net.neoforged.neoforge.common.loot.IGlobalLootModifier instance) {
            return new com.google.gson.JsonObject();
        }
    }

    @Test
    void theLayersOwnBaseClassMethodDoesNotAskBackForever() {
        UnnamedSerializer serializer = new UnnamedSerializer();
        assertNull(serializer.getRegistryName());
        Identifier name = Identifier.fromNamespaceAndPath("test", "modifier");
        serializer.setRegistryName(name);
        assertEquals(name, serializer.getRegistryName());
    }
}
