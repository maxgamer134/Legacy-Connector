package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.16 to 1.20.1 let a second object under a name already taken override the first; NeoForge throws "Adding duplicate key", which ended the
 * registering mod's whole handler (Immersive Engineering registers the items its add-ons' blocks build through its classes, Immersive Petroleum
 * registers its own item under the same name: IE lost every item). The entry already there stays and the mod goes on with the rest.
 */
class DuplicateName1165Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void anotherObjectUnderATakenNameLeavesTheFirstAndGoesOn() {
        MappedRegistry<Identifier> raw = new MappedRegistry<>(Registries.CUSTOM_STAT, Lifecycle.stable());
        @SuppressWarnings("unchecked")
        ForgeRegistry<Identifier> registry = (ForgeRegistry<Identifier>) (Object) ForgeRegistryWrapper.of(raw);
        Identifier name = Identifier.fromNamespaceAndPath("legacytest", "tower");
        Identifier first = Identifier.fromNamespaceAndPath("legacytest", "first");
        Identifier second = Identifier.fromNamespaceAndPath("legacytest", "second");
        Identifier next = Identifier.fromNamespaceAndPath("legacytest", "next");
        registry.register(name, first);
        registry.register(name, second);   // threw before
        registry.register(Identifier.fromNamespaceAndPath("legacytest", "other"), next);
        assertSame(first, raw.getValue(name), "the first entry stays");
        assertSame(next, raw.getValue(Identifier.fromNamespaceAndPath("legacytest", "other")), "the mod's next entry registers");
    }
}
