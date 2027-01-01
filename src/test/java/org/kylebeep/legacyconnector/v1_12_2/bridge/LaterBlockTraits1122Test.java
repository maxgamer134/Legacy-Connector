package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.SoundType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What an old mod reads of a block that came after its game (#751). */
class LaterBlockTraits1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aLaterBlockSoundsAndSlidesAsItDoesToday() {
        Block planks = Vanilla1122.standInBlock(Blocks.CHERRY_PLANKS);
        assertSame(SoundType.WOOD, planks.getSoundType());
        Block ice = Vanilla1122.standInBlock(Blocks.BLUE_ICE);
        assertSame(SoundType.GLASS, ice.getSoundType());
        assertEquals(Blocks.BLUE_ICE.getFriction(), ice.getSlipperiness(ice.getDefaultState(), null, null, null));
    }

    @Test
    void aLaterBlockHasItsName() {
        String name = Vanilla1122.standInBlock(Blocks.CHERRY_PLANKS).getLocalizedName();
        assertEquals(Blocks.CHERRY_PLANKS.getName().getString(), name);
        assertFalse(name.startsWith("tile."), name);
    }

    /** Wireless redstone and sensors of old mods ask the block for its power and its comparator reading. */
    @Test
    void aLaterBlockSaysItGivesRedstone() {
        Block sensor = Vanilla1122.standInBlock(Blocks.SCULK_SENSOR);
        assertTrue(sensor.hasComparatorInputOverride(sensor.getDefaultState()));
        var side = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH;
        assertEquals(0, sensor.getWeakPower(sensor.getDefaultState(), null, null, side));
        assertEquals(15, LaterAnswers1122.power(Blocks.REDSTONE_BLOCK, null, null, side, false));
        assertFalse(Vanilla1122.standInBlock(Blocks.CHERRY_PLANKS).hasComparatorInputOverride(null));
    }

    /** Old mods' movement, ray and room checks ask the block for its box. */
    @Test
    void aLaterBlockHasItsOwnBox() {
        Block lantern = Vanilla1122.standInBlock(Blocks.LANTERN);
        var box = lantern.getCollisionBoundingBox(lantern.getDefaultState(), null, null);
        assertTrue(box.maxX < 1.0 && box.minX > 0.0 && box.maxY < 1.0, box.toString());
        assertTrue(lantern.getBoundingBox(lantern.getDefaultState(), null, null).maxX < 1.0);
        Block planks = Vanilla1122.standInBlock(Blocks.CHERRY_PLANKS);
        assertEquals(1.0, planks.getCollisionBoundingBox(planks.getDefaultState(), null, null).maxY);
        Block roots = Vanilla1122.standInBlock(Blocks.GLOW_LICHEN);
        assertNull(roots.getCollisionBoundingBox(roots.getDefaultState(), null, null));
    }

    /** Hammers, vein miners and tree fellers of old mods ask the block for its tool. */
    @Test
    void aLaterOreNamesItsToolAndLevel() throws Exception {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        var holder = Blocks.DEEPSLATE_IRON_ORE.builtInRegistryHolder();
        var before = holder.tags().toList();
        bind.invoke(holder, List.of(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE, net.minecraft.tags.BlockTags.NEEDS_STONE_TOOL));
        try {
            Block ore = Vanilla1122.standInBlock(Blocks.DEEPSLATE_IRON_ORE);
            assertEquals("pickaxe", ore.getHarvestTool(ore.getDefaultState()));
            assertEquals(1, ore.getHarvestLevel(ore.getDefaultState()));
            assertTrue(ore.isToolEffective("pickaxe", ore.getDefaultState()));
        } finally {
            bind.invoke(holder, before);
        }
    }
}
