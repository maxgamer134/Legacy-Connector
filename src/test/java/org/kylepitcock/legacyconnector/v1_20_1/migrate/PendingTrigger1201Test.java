package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Two 1.20.1 registrations whose order or ids 1.21.1 depends on: a criterion built before its trigger is registered (Create's advancements are built in a
 * static initializer that runs before {@code AllTriggers.register()}), and a banner pattern made by the legacy constructor, which only knows its hash name.
 */
class PendingTrigger1201Test {
    @BeforeAll
    static void boot() throws Exception {
        // the FML state Bootstrap needs (FeatureFlags reads the loading mod list): without it this class only passed after another test had set it up
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Condition extends LegacyCriterionInstance {
        Condition(ResourceLocation id) {
            super(id, null);
        }
    }

    @Test
    void aCriterionOfATriggerNotYetRegisteredIsBuiltAndNamesItsId() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "later_builtin");
        Criterion<?> criterion = Round6Compat.newCriterion(new Condition(id));
        LegacyPendingTrigger<?> pending = assertInstanceOf(LegacyPendingTrigger.class, criterion.trigger());
        assertEquals(id, pending.id());
        assertNull(pending.registered());
        assertThrows(IllegalStateException.class, pending::codec, "used before the mod registered it: said plainly");
        pending.removePlayerListeners(null);   // nothing to remove from: no error
    }

    @Test
    void aRegisteredTriggerIsUsedAsBefore() {
        ResourceLocation tick = ResourceLocation.withDefaultNamespace("tick");
        Criterion<?> criterion = Round6Compat.newCriterion(new Condition(tick));
        assertSame(CriteriaTriggers.TICK, criterion.trigger());
        assertInstanceOf(PlayerTrigger.class, criterion.trigger());
    }

    @Test
    void aLegacyBannerPatternIsWrittenUnderItsRegistryId() {
        BannerPattern made = RoundCompat.newBannerPattern("supplementaries:dragon");
        assertEquals("legacyconnector", made.assetId().getNamespace(), "a hash name with a colon no longer fails");
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("supplementaries", "dragon");
        BannerPattern written = (BannerPattern) DataDrivenEntries1201.adapt(Registries.BANNER_PATTERN, id, made);
        assertEquals(id, written.assetId(), "1.20.1 drew textures/entity/banner/<path>.png of the registry id");
        assertEquals("block.minecraft.banner.supplementaries.dragon", written.translationKey());
        BannerPattern own = new BannerPattern(ResourceLocation.fromNamespaceAndPath("lctest", "own"), "lctest.own");
        assertSame(own, DataDrivenEntries1201.adapt(Registries.BANNER_PATTERN, id, own), "a pattern built the 1.21.1 way stays");
        assertSame(made, DataDrivenEntries1201.adapt(ResourceKey.createRegistryKey(id), id, made), "other registries stay");
    }
}
