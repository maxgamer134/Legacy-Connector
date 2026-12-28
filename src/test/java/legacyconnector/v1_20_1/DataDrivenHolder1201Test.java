package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DataEntryKeys1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyBannerPatternBuilder;

/** A holder of a registry that is data-driven in 1.21.1, read while the mod loads (no world, so no registry to bind to). */
class DataDrivenHolder1201Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void beforeAWorldTheModsOwnValueAnswersAndKeepsItsKey() {
        BannerPattern own = new BannerPattern(Identifier.fromNamespaceAndPath("legacyconnector", "mymod_dread"), "block.legacyconnector.banner.mymod_dread");
        ResourceKey<BannerPattern> key = ResourceKey.create(Registries.BANNER_PATTERN, Identifier.fromNamespaceAndPath("mymod", "dread"));
        EarlyHolder1201<BannerPattern, BannerPattern> holder = new EarlyHolder1201<>(key, new EarlyHolder1201.Entry<>(() -> own));

        assertSame(own, holder.value());
        assertSame(own, holder.get());
        assertEquals(key, DataEntryKeys1201.<BannerPattern>keyOf(own).orElseThrow());

        // the 1.20.1 code wraps it in a direct holder and writes the pattern into NBT: the id it was registered under
        CompoundTag tag = new LegacyBannerPatternBuilder().addPattern(Holder.direct(holder.value()), DyeColor.WHITE).toListTag().getCompoundOrEmpty(0);
        assertEquals("mymod:dread", tag.getStringOr("Pattern", ""));
        assertEquals(DyeColor.WHITE.getId(), tag.getIntOr("Color", 0));
    }

    @Test
    void aDirectPatternNobodyRegisteredUsesItsAssetId() {
        BannerPattern loose = new BannerPattern(Identifier.fromNamespaceAndPath("mymod", "loose"), "x");
        CompoundTag tag = new LegacyBannerPatternBuilder().addPattern(Holder.direct(loose), DyeColor.RED).toListTag().getCompoundOrEmpty(0);
        assertEquals("mymod:loose", tag.getStringOr("Pattern", ""));
    }
}
