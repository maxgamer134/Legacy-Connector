package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.SurfaceWaterDepthFilter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.world.DimensionTypes1165;
import org.kylebeep.legacyconnector.v1_17_1.world.FeaturesDecorators1171;
import org.kylebeep.legacyconnector.v1_17_1.world.FuzzyOffsetBiomeZoomer1171;
import org.kylebeep.legacyconnector.v1_18_2.client.CycleOptions1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.FenceGateModels1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.FolderSource1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Cures1201;

class GameMembers1171Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static DimensionType type(int minY, int height, int logical) {
        return DimensionTypes1165.create(OptionalLong.empty(), true, false, false, true, 2.0, true, true, false, false, true, minY, height, logical,
                FuzzyOffsetBiomeZoomer1171.INSTANCE, Identifier.withDefaultNamespace("infiniburn_end"), Identifier.withDefaultNamespace("overworld"), 0.25F);
    }

    @Test
    void aDimensionTypeKeepsItsHeightsAndRefusesBadOnes() {
        DimensionType made = type(-32, 384, 300);
        assertEquals(List.of(-32, 384, 300), List.of(made.minY(), made.height(), made.logicalHeight()));
        assertSame(BlockTags.INFINIBURN_END, made.infiniburn());
        assertTrue(DimensionTypes1165.createDragonFight(made));
        assertEquals("height has to be multiple of 16", assertThrows(IllegalStateException.class, () -> type(0, 100, 50)).getMessage());
        assertEquals("logical_height cannot be higher than height", assertThrows(IllegalStateException.class, () -> type(0, 128, 200)).getMessage());
    }

    @Test
    void theTreeHeightmapSkipsWater() {
        var steps = FeaturesDecorators1171.HEIGHTMAP_WITH_TREE_THRESHOLD_SQUARED.modifiers();
        assertEquals(3, steps.size());
        assertInstanceOf(InSquarePlacement.class, steps.get(0));
        assertInstanceOf(SurfaceWaterDepthFilter.class, steps.get(1));
        assertInstanceOf(HeightmapPlacement.class, steps.get(2));
    }

    @Test
    void aFolderSourceFindsFoldersWithAPackFile(@TempDir Path dir) throws Exception {
        Files.createDirectories(dir.resolve("packs/good/data"));
        Files.writeString(dir.resolve("packs/good/pack.mcmeta"), "{\"pack\":{\"pack_format\":7,\"description\":\"x\"}}");
        Files.createDirectories(dir.resolve("packs/none"));
        List<Pack> found = new ArrayList<>();
        FolderSource1192.of(dir.resolve("packs").toFile(), PackSource.BUILT_IN).loadPacks(found::add);
        assertEquals(List.of("file/good"), found.stream().map(Pack::getId).toList());
        assertSame(PackSource.BUILT_IN, found.get(0).getPackSource());
        File missing = dir.resolve("made").toFile();
        FolderSource1192.of(missing, PackSource.DEFAULT).loadPacks(found::add);
        assertTrue(missing.isDirectory());
    }

    @Test
    void fenceGatesLockTheirTextures() {
        Identifier open = Identifier.parse("t:open"), closed = Identifier.parse("t:closed"), wallOpen = Identifier.parse("t:wall_open"),
                wallClosed = Identifier.parse("t:wall");
        var variants = FenceGateModels1192.createFenceGate(Blocks.OAK_FENCE_GATE, open, closed, wallOpen, wallClosed).get().getAsJsonObject().getAsJsonObject("variants");
        assertEquals(16, variants.size());
        for (var e : variants.entrySet()) {
            String key = e.getKey();
            var v = e.getValue().getAsJsonObject();
            assertTrue(v.get("uvlock").getAsBoolean(), key);
            Identifier model = key.contains("in_wall=true") ? key.contains("open=true") ? wallOpen : wallClosed : key.contains("open=true") ? open : closed;
            assertEquals(model.toString(), v.get("model").getAsString(), key);
        }
    }

    @Test
    void curesAreWrittenAsItems() {
        MobEffectInstance poison = new MobEffectInstance(MobEffects.POISON, 100);
        Cures1201.set(poison, List.of(new ItemStack(Items.MILK_BUCKET)));
        CompoundTag tag = new CompoundTag();
        Cures1201.write(poison, tag);
        assertEquals("minecraft:milk_bucket", org.kylebeep.legacyconnector.core.OldNbt.list(tag, "CurativeItems", 10).getCompoundOrEmpty(0).getStringOr("id", ""));
        assertEquals(1, org.kylebeep.legacyconnector.core.OldNbt.list(tag, "CurativeItems", 10).size());
    }

    @Test
    void anOptionIsOneObject() {
        assertSame(CycleOptions1182.toggleCrouch(), CycleOptions1182.toggleCrouch());
        assertEquals("options.fullscreen", ((net.minecraft.network.chat.contents.TranslatableContents) CycleOptions1182.useFullscreen().getCaption().getContents()).getKey());
    }

    @Test
    void tagHelpersAreFoundByTheirRegistry() {
        assertSame(StaticTagHelper1171.BLOCKS, StaticTagHelper1171.All.get(Identifier.parse("minecraft:block")));
        assertEquals("tags/entity_types", StaticTagHelper1171.ENTITY_TYPES.getDirectory());
        assertEquals("tags/enchantments", StaticTagHelper1171.All.get(Identifier.parse("minecraft:enchantment")).getDirectory());
        assertEquals(null, StaticTagHelper1171.All.get(Identifier.parse("minecraft:sound_event")));
    }

    @Test
    void theBrandChannelKeepsItsName() {
        assertEquals("minecraft:brand", org.kylebeep.legacyconnector.v1_20_1.migrate.GameMembers1201.brandChannel().toString());
    }

    @Test
    void anEffectsOwnRendererDecidesWhetherItIsListed() {
        assertTrue(org.kylebeep.legacyconnector.v1_18_2.client.EffectRenderer1182.listed(new MobEffectInstance(MobEffects.POISON, 100)));
    }
}
