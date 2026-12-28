package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge kept enchantments in a static registry that {@code RegistryManager.ACTIVE.getRegistry(minecraft:enchantment)} answered; 1.21.1 made them
 * data-driven, so the name found nothing and libraries that resolve registries by name (script mods' registry helpers) threw "does not exist". The name
 * answers the legacy enchantment registry, the one ForgeRegistries.ENCHANTMENTS reads.
 */
class EnchantmentRegistryByName1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theEnchantmentRegistryIsFoundByName() {
        assertSame(ForgeRegistries.ENCHANTMENTS, RegistryManager.ACTIVE.getRegistry(Identifier.withDefaultNamespace("enchantment")));
        assertSame(ForgeRegistries.ENCHANTMENTS, RegistryManager.ACTIVE.getRegistry(Registries.ENCHANTMENT.identifier()));
        assertNotNull(RegistryManager.ACTIVE.getRegistry(Identifier.withDefaultNamespace("item")));
        assertNull(RegistryManager.ACTIVE.getRegistry(Identifier.withDefaultNamespace("no_such_registry")));
    }

    /**
     * Biomes too: a Forge registry up to 1.20.1, data-driven now. A 1.16 mod's config reload asked {@code RegistryManager.ACTIVE.getRegistry(Biome.class)}
     * for the biome names in its spawn config and got null (Pixelmon 9's config manager, so its spawn and NPC data never loaded).
     */
    @Test
    void theBiomeRegistryIsFoundByName() {
        assertSame(ForgeRegistries.BIOMES, RegistryManager.ACTIVE.getRegistry(Registries.BIOME.identifier()));
        assertSame(ForgeRegistries.BIOMES, RegistryManager.ACTIVE.getRegistry(Registries.BIOME));
    }
}
