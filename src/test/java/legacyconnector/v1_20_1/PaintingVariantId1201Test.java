package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.RoundCompat;

/**
 * {@code new PaintingVariant(16, 16)} made in a deferred register's supplier gets the entry's id as its asset id (1.20.1 drew
 * {@code textures/painting/<id path>.png}), so two same-size variants are not equal records (Handcrafted's renderer map failed with "Duplicate key").
 */
class PaintingVariantId1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aVariantMadeByADeferredRegisterHasItsIdAsAssetId() throws Exception {
        MappedRegistry<PaintingVariant> registry = new MappedRegistry<>(Registries.PAINTING_VARIANT, Lifecycle.stable());
        DeferredRegister<PaintingVariant> register = DeferredRegister.create(Registries.PAINTING_VARIANT, "m");
        ForgeApi1201.drRegister(register, "sunrise", () -> RoundCompat.newPaintingVariant(16, 16));
        ForgeApi1201.drRegister(register, "pride", () -> RoundCompat.newPaintingVariant(16, 16));

        var ctor = RegisterEvent.class.getDeclaredConstructor(net.minecraft.resources.ResourceKey.class, net.minecraft.core.Registry.class);
        ctor.setAccessible(true);
        RegisterEvent event = ctor.newInstance(Registries.PAINTING_VARIANT, registry);
        var addEntries = DeferredRegister.class.getDeclaredMethod("addEntries", RegisterEvent.class);
        addEntries.setAccessible(true);
        addEntries.invoke(register, event);

        PaintingVariant sunrise = registry.get(ResourceLocation.fromNamespaceAndPath("m", "sunrise"));
        PaintingVariant pride = registry.get(ResourceLocation.fromNamespaceAndPath("m", "pride"));
        assertEquals(ResourceLocation.fromNamespaceAndPath("m", "sunrise"), sunrise.assetId());
        assertEquals(ResourceLocation.fromNamespaceAndPath("m", "pride"), pride.assetId());
        assertNotEquals(sunrise, pride);
    }

    @Test
    void aVariantMadeElsewhereKeepsThePlaceholder() {
        assertEquals(ResourceLocation.withDefaultNamespace("kebab"), RoundCompat.newPaintingVariant(32, 16).assetId());
    }
}
