package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What the finished chunk may still shape: what connects to its neighbours, not what falls when nothing holds it (1.12.2 left that alone). */
class GeneratedShapes1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void whatHangsOrStandsOnSomethingIsLeftAlone() {
        for (var b : List.of(Blocks.VINE, Blocks.POPPY, Blocks.SHORT_GRASS, Blocks.OAK_SAPLING, Blocks.LILY_PAD, Blocks.TORCH, Blocks.WALL_TORCH, Blocks.REDSTONE_TORCH,
                Blocks.LADDER, Blocks.LEVER, Blocks.STONE_BUTTON, Blocks.COCOA, Blocks.SNOW, Blocks.WHITE_CARPET, Blocks.OAK_SIGN, Blocks.OAK_WALL_SIGN,
                Blocks.STONE_PRESSURE_PLATE, Blocks.REPEATER, Blocks.ROSE_BUSH, Blocks.WHITE_WALL_BANNER, Blocks.TRIPWIRE_HOOK, Blocks.OAK_DOOR,
                Blocks.RED_BED, Blocks.RAIL, Blocks.CACTUS, Blocks.SUGAR_CANE, Blocks.NETHER_PORTAL, Blocks.OAK_LEAVES, Blocks.CHEST, Blocks.STONE)) {
            assertFalse(World.mcc$shapedByNeighbours(b.defaultBlockState()), b.toString());
        }
    }

    @Test
    void whatConnectsIsStillShaped() {
        for (var b : List.of(Blocks.OAK_FENCE, Blocks.GLASS_PANE, Blocks.IRON_BARS, Blocks.COBBLESTONE_WALL, Blocks.OAK_STAIRS, Blocks.REDSTONE_WIRE, Blocks.CHORUS_PLANT,
                Blocks.OAK_FENCE_GATE, Blocks.TRIPWIRE, Blocks.GRASS_BLOCK, Blocks.NOTE_BLOCK, Blocks.SAND, Blocks.GRAVEL,
                Blocks.RED_SAND, Blocks.WHITE_CONCRETE_POWDER, Blocks.ANVIL, Blocks.FIRE, Blocks.WATER, Blocks.LAVA)) {
            assertTrue(World.mcc$shapedByNeighbours(b.defaultBlockState()), b.toString());
        }
    }

    /** A chunk that notes what it is asked to shape when it is finished. */
    private static class Noted extends net.minecraft.world.level.chunk.ProtoChunk {
        Set<net.minecraft.core.BlockPos> marked;

        Noted() {
            super(null, null, null, null, null);
        }

        @Override public void markPosForPostprocessing(net.minecraft.core.BlockPos pos) { marked.add(pos.immutable()); }
        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) { return null; }
        @Override public void removeBlockEntity(net.minecraft.core.BlockPos pos) { }
        @Override public void setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity tile) { }
    }

    private static class Region extends net.minecraft.server.level.WorldGenRegion {
        Map<net.minecraft.core.BlockPos, BlockState> blocks;
        Noted chunk;
        net.minecraft.server.level.ServerLevel level;
        Set<net.minecraft.core.BlockPos> ticks;
        boolean tiles; // whether the region is asked for block entities as the game's is; without, there are none

        Region() {
            super(null, null, null, null);
        }

        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) { return tiles ? super.getBlockEntity(pos) : null; }
        @Override public net.minecraft.world.level.ChunkPos getCenter() { return new net.minecraft.world.level.ChunkPos(0, 0); }
        @Override public boolean hasChunk(int x, int z) { return true; }
        @Override public net.minecraft.server.level.ServerLevel getLevel() { return level; }
        @Override public void scheduleTick(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.Block block, int delay) { ticks.add(pos.immutable()); }
        @Override public int getMinBuildHeight() { return 0; }
        @Override public int getMaxBuildHeight() { return 256; }
        @Override public int getHeight() { return 256; }
        @Override public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z) { return chunk; }
        @Override public net.minecraft.world.level.chunk.ChunkAccess getChunk(net.minecraft.core.BlockPos pos) { return chunk; }
        @Override public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean must) { return chunk; }
        @Override public BlockState getBlockState(net.minecraft.core.BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public boolean setBlock(net.minecraft.core.BlockPos pos, BlockState state, int flags, int limit) { return blocks.put(pos.immutable(), state) != state; }
        @Override public boolean setBlock(net.minecraft.core.BlockPos pos, BlockState state, int flags) { return setBlock(pos, state, flags, 512); }
    }

    private static Region region() throws ReflectiveOperationException {
        var region = Allocated.of(Region.class);
        region.blocks = new HashMap<>();
        region.tiles = true;
        region.ticks = new HashSet<>();
        region.chunk = Allocated.of(Noted.class);
        region.chunk.marked = new HashSet<>();
        region.level = Allocated.of(net.minecraft.server.level.ServerLevel.class);
        Allocated.set(region.level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END); // its sea level needs no generator
        return region;
    }

    private static World over(Region region) {
        return new World(region);
    }

    /** A vine from y 52 down to 44 crosses the section border at 48; the update began under the border and took the rest of the vine away above it. */
    @Test
    void aLongVineAcrossASectionBorderIsNotTouchedAgain() throws ReflectiveOperationException {
        var region = region();
        var world = over(region);
        for (int y = 52; y >= 44; y--) {
            assertTrue(world.setBlockState(new BlockPos(3, y, 5), legacyconnector.v1_12_2.net.minecraft.init.Blocks.VINE.getStateFromMeta(8), 2));
            assertTrue(world.mcc$setModernState(new BlockPos(4, y, 5), Blocks.VINE.defaultBlockState(), 2));
        }
        assertEquals(18, region.blocks.values().stream().filter(s -> s.is(Blocks.VINE)).count());
        assertEquals(Set.of(), region.chunk.marked);
    }

    /** A leaf beside no wood goes at its first random tick when its distance is 7: a generator's leaves must not start that way (metadata: 4 never decays, 8 looks for wood). */
    @Test
    void writtenLeavesStayUnlessTheyWereToLookForWood() throws ReflectiveOperationException {
        var region = region();
        var world = over(region);
        var leaves = legacyconnector.v1_12_2.net.minecraft.init.Blocks.LEAVES;
        var birch = Blocks.BIRCH_LEAVES.defaultBlockState();
        var distance = net.minecraft.world.level.block.LeavesBlock.DISTANCE;
        var persistent = net.minecraft.world.level.block.LeavesBlock.PERSISTENT;
        for (int mark : new int[] {0, 4, 8, 12}) assertTrue(world.setBlockState(new BlockPos(mark, 60, 5), leaves.getStateFromMeta(2 | mark), 2));
        assertTrue(world.setBlockState(new BlockPos(14, 60, 5), leaves.getDefaultState(), 2));
        assertTrue(world.setBlockState(new BlockPos(15, 60, 5), legacyconnector.v1_12_2.net.minecraft.init.Blocks.LEAVES2.getStateFromMeta(1), 2));
        assertEquals(birch.setValue(distance, 1), region.blocks.get(new net.minecraft.core.BlockPos(0, 60, 5)));
        assertEquals(birch.setValue(persistent, true), region.blocks.get(new net.minecraft.core.BlockPos(4, 60, 5)));
        assertEquals(birch.setValue(distance, 1), region.blocks.get(new net.minecraft.core.BlockPos(8, 60, 5)));
        assertEquals(birch.setValue(persistent, true), region.blocks.get(new net.minecraft.core.BlockPos(12, 60, 5)));
        assertEquals(Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(distance, 1), region.blocks.get(new net.minecraft.core.BlockPos(15, 60, 5)));
        assertEquals(Set.of(new net.minecraft.core.BlockPos(8, 60, 5), new net.minecraft.core.BlockPos(14, 60, 5)), region.ticks);
        assertEquals(Set.of(), region.chunk.marked);
    }

    /** beginLeavesDecay: the mark on a leaf that stands there already. */
    @Test
    void theMarkOnAStandingLeafHasItLookForWood() throws ReflectiveOperationException {
        var region = region();
        var world = over(region);
        var leaves = legacyconnector.v1_12_2.net.minecraft.init.Blocks.LEAVES;
        var pos = new BlockPos(3, 60, 5);
        world.setBlockState(pos, leaves.getStateFromMeta(2), 2);
        assertEquals(Set.of(), region.ticks);
        world.setBlockState(pos, leaves.getStateFromMeta(2 | 8), 4);
        assertEquals(Set.of(new net.minecraft.core.BlockPos(3, 60, 5)), region.ticks);
    }

    /** The same marks in a structure file of 1.12.2. */
    @Test
    void leavesOfATemplateKeepTheirMarks() throws Exception {
        var region = region();
        var world = over(region);
        var tag = net.minecraft.nbt.TagParser.parseTag("{DataVersion:1343,size:[3,1,1],entities:[],blocks:[{pos:[0,0,0],state:0},{pos:[1,0,0],state:1},{pos:[2,0,0],state:2}],palette:["
                + "{Name:\"minecraft:leaves\",Properties:{check_decay:\"false\",decayable:\"false\",variant:\"birch\"}},"
                + "{Name:\"minecraft:leaves\",Properties:{check_decay:\"true\",decayable:\"true\",variant:\"birch\"}},"
                + "{Name:\"minecraft:leaves\",Properties:{check_decay:\"false\",decayable:\"true\",variant:\"birch\"}}]}");
        var template = new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.Template();
        template.read(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
        template.addBlocksToWorld(world, new BlockPos(3, 60, 5), new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.PlacementSettings(), 2 | 16);
        var birch = Blocks.BIRCH_LEAVES.defaultBlockState();
        var distance = net.minecraft.world.level.block.LeavesBlock.DISTANCE;
        assertEquals(birch.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), region.blocks.get(new net.minecraft.core.BlockPos(3, 60, 5)));
        assertEquals(birch.setValue(distance, 1), region.blocks.get(new net.minecraft.core.BlockPos(4, 60, 5)));
        assertEquals(birch.setValue(distance, 1), region.blocks.get(new net.minecraft.core.BlockPos(5, 60, 5)));
        assertEquals(Set.of(new net.minecraft.core.BlockPos(4, 60, 5)), region.ticks);
    }

    private static void place(World world, int x, int y, int z, String size, String blocks, String palette) throws Exception {
        var template = new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.Template();
        template.read(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(net.minecraft.nbt.TagParser.parseTag(
                "{DataVersion:1343,size:" + size + ",entities:[],blocks:[" + blocks + "],palette:[" + palette + "]}")));
        template.addBlocksToWorld(world, new BlockPos(x, y, z), new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.PlacementSettings(), 2);
    }

    /** A structure file of 1.12.2 calls every upper half a sunflower. */
    @Test
    void aTallPlantOfATemplateIsOnePlant() throws Exception {
        var region = region();
        region.blocks.put(new net.minecraft.core.BlockPos(3, 59, 5), Blocks.FARMLAND.defaultBlockState()); // on nothing it goes; tests have no tag that says what dirt is
        place(over(region), 3, 60, 5, "[1,2,1]", "{pos:[0,0,0],state:0},{pos:[0,1,0],state:1}",
                "{Name:\"minecraft:double_plant\",Properties:{facing:\"north\",half:\"lower\",variant:\"double_grass\"}},"
                        + "{Name:\"minecraft:double_plant\",Properties:{facing:\"north\",half:\"upper\",variant:\"sunflower\"}}");
        var half = net.minecraft.world.level.block.DoublePlantBlock.HALF;
        var low = new net.minecraft.core.BlockPos(3, 60, 5);
        assertTrue(region.getBlockState(low).is(Blocks.TALL_GRASS));
        assertEquals(Blocks.TALL_GRASS.defaultBlockState().setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), region.getBlockState(low.above()));
    }

    private static final String DOOR = "{Name:\"minecraft:wooden_door\",Properties:{facing:\"north\",half:\"lower\",hinge:\"left\",open:\"false\",powered:\"false\"}},"
            + "{Name:\"minecraft:wooden_door\",Properties:{facing:\"north\",half:\"upper\",hinge:\"left\",open:\"false\",powered:\"false\"}},{Name:\"minecraft:stone\"},{Name:\"minecraft:air\"}";

    /** The upgrade of the block list alone made heads air, every bed red and put a cactus into every pot. */
    @Test
    void headsBedsAndPotsOfATemplateAreWhatTheirTilesSay() throws Exception {
        var region = region();
        region.tiles = false;
        place(over(region), 3, 60, 5, "[4,2,1]", "{pos:[0,0,0],state:4},{pos:[1,0,0],state:4},{pos:[2,0,0],state:4},{pos:[3,0,0],state:4},"
                        + "{pos:[0,1,0],state:0,nbt:{id:\"minecraft:skull\",SkullType:4b,Rot:6b}},{pos:[1,1,0],state:1,nbt:{id:\"minecraft:flower_pot\",Item:\"minecraft:red_flower\",Data:1}},"
                        + "{pos:[2,1,0],state:2,nbt:{id:\"minecraft:bed\",color:3}},{pos:[3,1,0],state:3,nbt:{id:\"minecraft:bed\",color:3}}",
                "{Name:\"minecraft:skull\",Properties:{facing:\"up\",nodrop:\"false\"}},{Name:\"minecraft:flower_pot\",Properties:{contents:\"empty\",legacy_data:\"0\"}},"
                        + "{Name:\"minecraft:bed\",Properties:{facing:\"east\",occupied:\"false\",part:\"foot\"}},{Name:\"minecraft:bed\",Properties:{facing:\"east\",occupied:\"false\",part:\"head\"}},{Name:\"minecraft:stone\"}");
        var at = new net.minecraft.core.BlockPos(3, 61, 5);
        assertEquals(Blocks.CREEPER_HEAD.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, 6), region.getBlockState(at));
        assertEquals(Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), region.getBlockState(at.east()));
        assertTrue(region.getBlockState(at.east(2)).is(Blocks.LIGHT_BLUE_BED));
        assertTrue(region.getBlockState(at.east(3)).is(Blocks.LIGHT_BLUE_BED));
    }

    /** The second pass of 1.12.2 ran while a chunk was generated too: what has no ground, half a bed and a vine's loose side went. */
    @Test
    void whatATemplateLeavesInTheAirGoes() throws Exception {
        var region = region();
        place(over(region), 3, 60, 5, "[4,1,2]", "{pos:[0,0,0],state:0},{pos:[1,0,0],state:1},{pos:[2,0,0],state:2},{pos:[2,0,1],state:3}",
                "{Name:\"minecraft:tallgrass\",Properties:{type:\"tall_grass\"}},{Name:\"minecraft:bed\",Properties:{facing:\"west\",occupied:\"false\",part:\"foot\"}},"
                        + "{Name:\"minecraft:vine\",Properties:{north:\"true\",south:\"true\",east:\"false\",west:\"false\",up:\"false\"}},{Name:\"minecraft:stone\"}");
        var at = new net.minecraft.core.BlockPos(3, 60, 5);
        assertTrue(region.getBlockState(at).isAir(), "grass on nothing");
        assertTrue(region.getBlockState(at.east()).isAir(), "half a bed");
        assertEquals(Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.SOUTH, true), region.getBlockState(at.east(2)));
    }

    /** The second pass of 1.12.2 told the blocks around, and a door with a half or its floor missing went. */
    @Test
    void aDoorThatAnotherPartOfTheBuildingCutsInTwoGoes() throws Exception {
        var region = region();
        var world = over(region);
        var foot = new net.minecraft.core.BlockPos(3, 61, 5);
        String whole = "{pos:[0,0,0],state:2},{pos:[0,1,0],state:0},{pos:[0,2,0],state:1}";
        place(world, 3, 60, 5, "[1,3,1]", whole, DOOR);
        assertTrue(region.getBlockState(foot).is(Blocks.OAK_DOOR));
        assertTrue(region.getBlockState(foot.above()).is(Blocks.OAK_DOOR));
        place(world, 3, 61, 5, "[1,1,1]", "{pos:[0,0,0],state:3}", DOOR); // its lower half
        assertTrue(region.getBlockState(foot.above()).isAir(), "the upper half stayed");
        place(world, 3, 60, 5, "[1,3,1]", whole, DOOR);
        place(world, 3, 62, 5, "[1,1,1]", "{pos:[0,0,0],state:2}", DOOR); // its upper half
        assertTrue(region.getBlockState(foot).isAir(), "the lower half stayed");
        assertTrue(region.getBlockState(foot.above()).is(Blocks.STONE));
        place(world, 3, 60, 5, "[1,3,1]", whole, DOOR);
        place(world, 3, 60, 5, "[1,1,1]", "{pos:[0,0,0],state:3}", DOOR); // its floor
        assertTrue(region.getBlockState(foot).isAir());
        assertTrue(region.getBlockState(foot.above()).isAir());
        place(world, 3, 62, 5, "[1,1,1]", "{pos:[0,0,0],state:1}", DOOR); // an upper half alone, the lower one was in another part
        assertTrue(region.getBlockState(foot.above()).isAir());
    }

    @Test
    void aFencePaneAndStairAtAChunkBorderStillConnect() throws ReflectiveOperationException {
        var region = region();
        var world = over(region);
        var old = List.of(legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_FENCE, legacyconnector.v1_12_2.net.minecraft.init.Blocks.GLASS_PANE,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_STAIRS);
        var now = List.of(Blocks.OAK_FENCE, Blocks.GLASS_PANE, Blocks.OAK_STAIRS);
        for (int i = 0; i < 3; i++) {
            assertTrue(world.setBlockState(new BlockPos(15, 60 + i, 5), old.get(i).getDefaultState(), 2));
            assertTrue(world.mcc$setModernState(new BlockPos(15, 70 + i, 5), now.get(i).defaultBlockState(), 2));
        }
        assertEquals(6, region.chunk.marked.size());
    }
}
