package legacyconnector.v1_12_2.net.minecraft.tileentity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.BlockStainedGlass;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own beacon finds its pyramid and the colours of its beam by itself. The expected numbers follow 1.12.2's bytecode (updateSegmentColors, shouldBeamRender). */
class BeaconBeam1122Test {
    private static final BlockPos AT = new BlockPos(0, 64, 0);

    private final Map<BlockPos, IBlockState> blocks = new HashMap<>();
    private long time;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private final World world = new World((LevelAccessor) null) {
        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(new BlockPos(pos.getX(), pos.getY(), pos.getZ()), Blocks.AIR.getDefaultState());
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        @SuppressWarnings("rawtypes")
        public List getEntitiesWithinAABB(Class type, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB bb) {
            return List.of();
        }
    };

    private void layers(int count) {
        for (int l = 1; l <= count; l++) {
            for (int x = -l; x <= l; x++) for (int z = -l; z <= l; z++) blocks.put(new BlockPos(x, 64 - l, z), Blocks.IRON_BLOCK.getDefaultState());
        }
    }

    private static IBlockState glass(EnumDyeColor color) {
        return Blocks.STAINED_GLASS.getDefaultState().withProperty(BlockStainedGlass.COLOR, color);
    }

    private TileEntityBeacon beacon() {
        var beacon = new TileEntityBeacon();
        beacon.setWorld(world);
        beacon.setPos(AT);
        beacon.updateBeacon();
        return beacon;
    }

    @Test
    void withoutAPyramidThereIsNoBeam() {
        var beacon = beacon();
        assertEquals(0, beacon.getLevels());
        assertEquals(0.0F, beacon.shouldBeamRender());
    }

    @Test
    void theLevelsAreTheWholeLayers() {
        layers(3);
        assertEquals(3, beacon().getLevels());
        blocks.remove(new BlockPos(2, 62, 2));
        assertEquals(1, beacon().getLevels());
    }

    /** updateBeacon of the game's own beacon works at once too, and the game knows the level it found. */
    @Test
    void theGamesBeaconLooksAtOnce() {
        layers(2);
        var game = new net.minecraft.world.level.block.entity.BeaconBlockEntity(new net.minecraft.core.BlockPos(0, 64, 0),
                net.minecraft.world.level.block.Blocks.BEACON.defaultBlockState());
        var beacon = new TileEntityBeacon(game);
        beacon.setWorld(world);
        beacon.setPos(AT);
        assertEquals(0, game.levels);
        beacon.updateBeacon();
        assertEquals(2, beacon.getLevels());
        assertEquals(2, game.levels);
        blocks.remove(new BlockPos(1, 63, 1));
        beacon.updateBeacon();
        assertEquals(0, game.levels);
    }

    @Test
    void aClearBeamIsOneWhitePartToTheTop() {
        layers(1);
        var segments = beacon().getBeamSegments();
        assertEquals(1, segments.size());
        assertArrayEquals(EnumDyeColor.WHITE.getColorComponentValues(), segments.get(0).getColors());
        assertEquals(256 - 65 + 1, segments.get(0).getHeight());
    }

    @Test
    void glassColoursTheBeamAndMixesWithTheGlassBelow() {
        layers(1);
        blocks.put(AT.up(2), glass(EnumDyeColor.RED));
        blocks.put(AT.up(4), glass(EnumDyeColor.BLUE));
        var segments = beacon().getBeamSegments();
        assertEquals(3, segments.size());
        float[] red = EnumDyeColor.RED.getColorComponentValues(), blue = EnumDyeColor.BLUE.getColorComponentValues();
        assertArrayEquals(red, segments.get(1).getColors());
        assertEquals(2, segments.get(1).getHeight());
        assertArrayEquals(new float[] {(red[0] + blue[0]) / 2, (red[1] + blue[1]) / 2, (red[2] + blue[2]) / 2}, segments.get(2).getColors());
    }

    @Test
    void stoneStopsTheBeamAndBedrockDoesNot() {
        layers(1);
        blocks.put(AT.up(9), Blocks.BEDROCK.getDefaultState());
        assertEquals(1, beacon().getLevels());
        blocks.put(AT.up(5), Blocks.STONE.getDefaultState());
        var beacon = beacon();
        assertEquals(0, beacon.getLevels());
        assertTrue(beacon.getBeamSegments().isEmpty());
    }

    @Test
    void theBeamGrowsInTickByTick() {
        layers(1);
        time = 1000;
        var beacon = beacon();
        assertEquals(0.025F, beacon.shouldBeamRender());
        for (int i = 0; i < 60; i++) {
            time++;
            beacon.shouldBeamRender();
        }
        assertEquals(1.0F, beacon.shouldBeamRender());
        time += 20;
        assertEquals(0.525F, beacon.shouldBeamRender(), 1.0E-5F);
    }

    @Test
    void itLooksEveryEightyTicks() {
        layers(1);
        var beacon = new TileEntityBeacon();
        beacon.setWorld(world);
        beacon.setPos(AT);
        time = 81;
        beacon.update();
        assertEquals(-1, beacon.getLevels());
        time = 160;
        beacon.update();
        assertEquals(1, beacon.getLevels());
    }

    /** The payment slot of a view of the game's beacon belongs to nobody; a mod's beacon offers its own, as 1.12.2 did. */
    @Test
    void onlyAModsOwnBeaconTakesItemsFromPipes() {
        var handler = legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        org.junit.jupiter.api.Assertions.assertNotNull(handler);
        var view = new TileEntityBeacon(new net.minecraft.world.level.block.entity.BeaconBlockEntity(net.minecraft.core.BlockPos.ZERO,
                net.minecraft.world.level.block.Blocks.BEACON.defaultBlockState()));
        org.junit.jupiter.api.Assertions.assertFalse(view.hasCapability(handler, null));
        org.junit.jupiter.api.Assertions.assertNull(view.getCapability(handler, null));
        assertTrue(new TileEntityBeacon().hasCapability(handler, null));
    }

    @Test
    void itKeepsItsEffectsAndTakesNoOthers() {
        var beacon = beacon();
        int speed = Potion.getIdFromPotion(MobEffects.SPEED), regeneration = Potion.getIdFromPotion(MobEffects.REGENERATION);
        beacon.setField(1, speed);
        beacon.setField(2, regeneration);
        var tag = beacon.writeToNBT(new NBTTagCompound());
        var read = new TileEntityBeacon();
        read.readFromNBT(tag);
        assertEquals(speed, read.getField(1));
        assertEquals(regeneration, read.getField(2));
        read.setField(1, Potion.getIdFromPotion(MobEffects.POISON));
        assertEquals(new TileEntityBeacon().getField(1), read.getField(1));
    }
}
