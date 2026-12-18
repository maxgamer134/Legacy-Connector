package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Forge's registry create callbacks (NeoForge has none) run once when the registry is declared. Mods keep side maps there with setSlaveMap and
 * read them back with getSlaveMap on the public handle. Before, the callbacks were dropped, so a data pack registry's side maps stayed null.
 */
class RegistryCreateCallback1201Test {
    @Test
    void createCallbackSlaveMapsAreReadableOnThePublicHandle() {
        ResourceKey<Registry<String>> key = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lctest", "soft_things"));
        ResourceLocation mapName = ResourceLocation.fromNamespaceAndPath("lctest", "by_item");
        Map<String, String> side = new java.util.IdentityHashMap<>();
        AtomicInteger runs = new AtomicInteger();
        RegistryBuilder<String> builder = new RegistryBuilder<String>().onCreate((owner, stage) -> {
            runs.incrementAndGet();
            owner.setSlaveMap(mapName, side);
        });

        builder.mcc$runCreate(key);
        builder.mcc$runCreate(key);

        assertEquals(1, runs.get(), "create callbacks run once");
        IForgeRegistry<String> handle = new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper<>(key);
        // stored as an IdentityHashMap and asked for as a HashMap, as Moonlight does: Forge does not check the class
        Object read = handle.getSlaveMap(mapName, HashMap.class);
        assertNotNull(read, "another handle of the same registry key sees the map");
        assertSame(side, read);
    }
}
