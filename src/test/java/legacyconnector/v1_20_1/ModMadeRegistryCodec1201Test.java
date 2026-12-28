package legacyconnector.v1_20_1;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A codec registered into a registry a mod created keeps its identity (the mod's dispatch codecs encode that object as the key); only Minecraft's and
 * NeoForge's registries of map codecs get the MapCodec inside it.
 */
class ModMadeRegistryCodec1201Test {
    private static ResourceKey<?> key(String id) {
        return ResourceKey.createRegistryKey(Identifier.parse(id));
    }

    @Test
    void hostRegistriesAreNeverATranslatedModsOwn() {
        assertFalse(ForgeApi1201.ownRegistryOfTranslatedMod(key("minecraft:worldgen/biome_source")));
        assertFalse(ForgeApi1201.ownRegistryOfTranslatedMod(key("neoforge:global_loot_modifier_serializers")));
        // a namespace no translated mod has (no mods loaded in a unit test): not a translated mod's registry
        assertFalse(ForgeApi1201.ownRegistryOfTranslatedMod(key("somenativemod:codecs")));
    }
}
