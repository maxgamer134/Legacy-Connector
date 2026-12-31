package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** 1.20.1 saved a banner's layer under the hash name its mod gave the pattern, not under the pattern's registry id. */
class BannerCodes1201Test {
    private static final ResourceLocation WAVE = ResourceLocation.fromNamespaceAndPath("bannercodes", "long_wave");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        DataDrivenEntries1201.record(Registries.BANNER_PATTERN, WAVE, () -> RoundCompat.newBannerPattern("bcw"));
    }

    @AfterEach
    void leaveTheWorld() {
        WorldStateReset.serverStopped();
    }

    @Test
    void theModsNameIsWrittenAndReadBack() {
        var patterns = new MappedRegistry<BannerPattern>(Registries.BANNER_PATTERN, Lifecycle.stable());
        BannerPattern pattern = (BannerPattern) DataDrivenEntries1201.adapt(Registries.BANNER_PATTERN, WAVE, RoundCompat.newBannerPattern("bcw"));
        var holder = patterns.register(ResourceKey.create(Registries.BANNER_PATTERN, WAVE), pattern, RegistrationInfo.BUILT_IN);
        patterns.freeze();
        // every world has dimension types: an access without them does not count as a world's
        var dimensions = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        dimensions.freeze();
        MigrateContext.remember(new RegistryAccess.ImmutableRegistryAccess(List.of(patterns, dimensions)).freeze());

        ListTag tag = Round9Compat.layersTag(new BannerPatternLayers.Builder().add(holder, DyeColor.RED).build());
        assertEquals("bcw", ((CompoundTag) tag.get(0)).getString("Pattern"));
        assertEquals(holder, Round9Compat.pattern("bcw"));
        assertEquals(holder, Round9Compat.pattern(WAVE.toString()), "as an earlier version of the layer wrote it");
        assertEquals(holder, MemberGaps1201.bannerByHash("bcw"));
        assertEquals("bcw", Round9Compat.hashname(pattern));
    }

    @Test
    void theNameIsKnownBeforeThePatternIsRegistered() {
        assertEquals("Odd:Name", Round9Compat.hashname(RoundCompat.newBannerPattern("Odd:Name")));
        assertEquals(WAVE, BannerCodes1201.id("bcw"), "what a saved banner of an old world names");
        assertNull(BannerCodes1201.id("bs"), "the game's own codes are not here");
        assertNull(BannerCodes1201.id(null));
    }
}
