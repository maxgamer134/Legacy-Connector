package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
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
        assertSame(ForgeRegistries.ENCHANTMENTS, RegistryManager.ACTIVE.getRegistry(ResourceLocation.withDefaultNamespace("enchantment")));
        assertSame(ForgeRegistries.ENCHANTMENTS, RegistryManager.ACTIVE.getRegistry(Registries.ENCHANTMENT.location()));
        assertNotNull(RegistryManager.ACTIVE.getRegistry(ResourceLocation.withDefaultNamespace("item")));
        assertNull(RegistryManager.ACTIVE.getRegistry(ResourceLocation.withDefaultNamespace("no_such_registry")));
    }
}
