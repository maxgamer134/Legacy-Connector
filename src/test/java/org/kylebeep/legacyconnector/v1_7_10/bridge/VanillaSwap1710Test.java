package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.ExistingSubstitutionException;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IncompatibleSubstitutionException;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFalling;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTNT;
import legacyconnector.v1_7_10.net.minecraft.block.ITileEntityProvider;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's block written over a vanilla one in the 1.7.10 block registry runs in the world's vanilla block. */
class VanillaSwap1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final List<Runnable> UNDO = new ArrayList<>();

    /** Puts the vanilla blocks back for the other tests of this JVM. */
    @AfterEach
    void restore() {
        for (int i = UNDO.size() - 1; i >= 0; i--) UNDO.get(i).run();
        UNDO.clear();
    }

    private static Block vanilla(String name, net.minecraft.world.level.block.Block modern) {
        Block block = (Block) Block.blockRegistry.getObject("minecraft:" + name);
        assertNotNull(block);
        UNDO.add(() -> {
            Object now = Block.blockRegistry.getObject("minecraft:" + name);
            VanillaSwap1710.forget(modern);
            if (now != block) BlockBridge.adoptVanilla(block, (Block) now);
            try {
                var f = RegistryNamespaced.class.getDeclaredField("REPLACEMENT_BY_NAME");
                f.setAccessible(true);
                ((Map<?, ?>) f.get(Block.blockRegistry)).remove("minecraft:" + name);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            Block.blockRegistry.putObject("minecraft:" + name, block);
        });
        return block;
    }

    /** Counts its calls; some pass on to super, some do not. */
    static class Counting extends Block {
        int added, broken, ticks, clicks;

        Counting() {
            super(Material.rock);
        }

        @Override
        public void onBlockAdded(World world, int x, int y, int z) {
            added++;
            super.onBlockAdded(world, x, y, z);
        }

        @Override
        public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
            broken++;
            super.onBlockAdded(world, x, y, z); // another hook's base default: not the call being forwarded
        }

        @Override
        public void updateTick(World world, int x, int y, int z, Random random) {
            ticks++;
        }

        @Override
        public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
            clicks++;
            return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        }
    }

    @Test
    void theWorldsBlockRunsTheReplacement() {
        var modern = Blocks.LAPIS_BLOCK;
        Block old = vanilla("lapis_block", modern);
        int id = Block.getIdFromBlock(old);
        var mine = new Counting();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);

        assertSame(mine, Block.blockRegistry.getObject("minecraft:lapis_block"));
        assertEquals(id, Block.getIdFromBlock(mine));
        assertSame(mine, BlockBridge.rawLegacyBlock(modern.defaultBlockState()));
        var swap = VanillaSwap1710.swapOf(modern, modern.defaultBlockState());
        assertNotNull(swap, "the world's block does not run it");
        assertSame(mine, swap.replacement());
        assertTrue(swap.added && swap.broken && swap.tick && swap.activated);
        assertFalse(swap.walk || swap.collision || swap.clicked || swap.neighbor || swap.harvest || swap.ownDrops, "hooks its class does not declare stay vanilla's");
        assertFalse(swap.ticksRandomly(), "it never asked for random ticks");
        assertNull(VanillaSwap1710.swapOf(Blocks.STONE, Blocks.STONE.defaultBlockState()));

        // the next replacement takes its place
        var next = new Counting();
        Block.blockRegistry.putObject("minecraft:lapis_block", next);
        assertSame(next, VanillaSwap1710.swapOf(modern, modern.defaultBlockState()).replacement());
    }

    /** A mod's block without a tile entity that a comparator reads. */
    static class Measured extends Counting {
        @Override
        public boolean hasComparatorInputOverride() {
            return true;
        }

        @Override
        public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
            return world.getBlock(x, y, z) == this ? y - 60 + super.getComparatorInputOverride(world, x, y, z, side) : 0;
        }
    }

    @Test
    void aComparatorReadsWhatTheReplacementSays() throws Exception {
        var modern = Blocks.LAPIS_BLOCK;
        var state = modern.defaultBlockState();
        var at = new BlockPos(5, 64, 5);
        var level = BlocksLevel.withTiles(Map.of(at, state), false);
        vanilla("lapis_block", modern);
        Block.blockRegistry.putObject("minecraft:lapis_block", new Counting());
        assertFalse(org.kylebeep.legacyconnector.core.SwappedSignals.has(state, false), "it says nothing about a comparator");
        assertTrue(org.kylebeep.legacyconnector.core.SwappedSignals.has(state, true));
        assertEquals(5, org.kylebeep.legacyconnector.core.SwappedSignals.value(state, level, at, 5));
        Block.blockRegistry.putObject("minecraft:lapis_block", new Measured());
        assertTrue(org.kylebeep.legacyconnector.core.SwappedSignals.has(state, false));
        assertEquals(4, org.kylebeep.legacyconnector.core.SwappedSignals.value(state, level, at, 0));
        assertFalse(org.kylebeep.legacyconnector.core.SwappedSignals.has(Blocks.STONE.defaultBlockState(), false));
    }

    @Test
    void superRunsVanillasPartOfTheSameCallOnce() {
        var modern = Blocks.LAPIS_BLOCK;
        vanilla("lapis_block", modern);
        var mine = new Counting();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);
        var swap = VanillaSwap1710.swapOf(modern, modern.defaultBlockState());
        int[] ran = {0};
        Supplier<Object> vanilla = () -> {
            ran[0]++;
            return true;
        };
        VanillaSwap1710.forward("onBlockAdded", swap, vanilla, () -> {
            mine.onBlockAdded(null, 0, 0, 0);
            return null;
        });
        assertEquals(1, mine.added);
        assertEquals(1, ran[0]);
        VanillaSwap1710.forward("breakBlock", swap, vanilla, () -> {
            mine.breakBlock(null, 0, 0, 0, mine, 0);
            return null;
        });
        assertEquals(1, mine.broken);
        assertEquals(1, ran[0], "the base default of another hook ran the forwarded call");
        VanillaSwap1710.forward("updateTick", swap, vanilla, () -> {
            mine.updateTick(null, 0, 0, 0, new Random());
            return null;
        });
        assertEquals(1, ran[0], "a hook without a super call leaves vanilla's out");
        var click = VanillaSwap1710.forward("onBlockActivated", swap, vanilla, () -> mine.onBlockActivated(null, 0, 0, 0, null, 0, 0, 0, 0));
        assertEquals(1, mine.clicks);
        assertEquals(2, ran[0]);
        assertEquals(true, click.answer, "vanilla's answer");
        // outside a forwarded call the base class does what it always did
        mine.onBlockAdded(null, 0, 0, 0);
        assertFalse(mine.onBlockActivated(null, 0, 0, 0, null, 0, 0, 0, 0));
        assertEquals(2, ran[0]);
        // a hook that throws leaves the call to vanilla
        VanillaSwap1710.forward("updateTick", swap, vanilla, () -> {
            throw new IllegalStateException("test");
        });
        assertEquals(3, ran[0]);
    }

    /** Another mod's machine clicks the replacement itself: its super call is the click on the game's block. */
    @Test
    void superOutsideTheWorldsCallRunsTheGamesBlock() throws ReflectiveOperationException {
        GameForTests.living();
        var modern = Blocks.REPEATER;
        vanilla("unpowered_repeater", modern);
        var mine = new Counting();
        Block.blockRegistry.putObject("minecraft:unpowered_repeater", mine);
        var pos = new BlockPos(5, 70, 5);
        var level = BlocksLevel.of(Map.of(pos, modern.defaultBlockState(), pos.below(), Blocks.STONE.defaultBlockState())).withWorldData().withServer().writable();
        var world = World.mcc$wrap(level);
        assertSame(mine, world.getBlock(5, 70, 5));
        var clicker = (EntityPlayer) EntityBridge.wrap(org.kylebeep.legacyconnector.AServerPlayer.source(level));
        assertTrue(mine.onBlockActivated(world, 5, 70, 5, clicker, 1, 0.5F, 0.1F, 0.5F));
        assertEquals(1, mine.clicks);
        assertEquals(2, level.getBlockState(pos).getValue(net.minecraft.world.level.block.RepeaterBlock.DELAY));
    }

    /** That click goes through the world's block, whose calls are forwarded to the replacement: this one is not, or it would never end. */
    @Test
    void aPlainCallDoesNotComeBackToTheMod() {
        var modern = Blocks.LAPIS_BLOCK;
        vanilla("lapis_block", modern);
        var mine = new Counting();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);
        var swap = VanillaSwap1710.swapOf(modern, modern.defaultBlockState());
        VanillaSwap1710.plain(mine, "onBlockActivated", () -> {
            var state = modern.defaultBlockState();
            // both modern halves of one old click
            assertNull(VanillaSwap1710.useItemOn(swap, state, null, null, null, net.minecraft.world.InteractionHand.MAIN_HAND, null, () -> null));
            assertNull(VanillaSwap1710.useWithoutItem(swap, null, null, null, null, () -> null));
        });
        VanillaSwap1710.plain(mine, "updateTick", () -> assertFalse(VanillaSwap1710.tick(swap, null, null, () -> {})));
        assertEquals(0, mine.clicks);
        assertEquals(0, mine.ticks);
    }

    /** A replacement of a block with code of its own: the shim's class between it and Block passes the call on too. */
    static class Loose extends BlockFalling {
        int added;

        Loose() {
            super(Material.sand);
        }

        @Override
        public void onBlockAdded(World world, int x, int y, int z) {
            added++;
            super.onBlockAdded(world, x, y, z);
        }
    }

    @Test
    void aSubclassOfTheVanillaClassReachesVanillaToo() {
        var modern = Blocks.GRAVEL;
        vanilla("gravel", modern);
        var mine = new Loose();
        Block.blockRegistry.putObject("minecraft:gravel", mine);
        var swap = VanillaSwap1710.swapOf(modern, modern.defaultBlockState());
        assertNotNull(swap);
        int[] ran = {0};
        VanillaSwap1710.forward("onBlockAdded", swap, () -> ran[0]++, () -> {
            mine.onBlockAdded(null, 0, 0, 0);
            return null;
        });
        assertEquals(1, mine.added);
        assertEquals(1, ran[0]);
    }

    static class Placed extends Counting {
        boolean tile;

        @Override
        public boolean hasTileEntity(int metadata) {
            return tile;
        }

        @Override
        public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        }
    }

    /** ForgeHooks.onPlaceItemIntoWorld called onBlockAdded once more after the placement, unless the block has a tile entity. */
    @Test
    void theReplayAfterAPlacementIsLeftOutOnlyForABlockWithATileEntity() throws ReflectiveOperationException {
        var modern = Blocks.LAPIS_BLOCK;
        vanilla("lapis_block", modern);
        var mine = new Placed();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);
        var state = modern.defaultBlockState();
        var swap = VanillaSwap1710.swapOf(modern, state);
        assertTrue(swap.added && swap.placedBy);
        var pos = new BlockPos(3, 64, 5);
        var air = Blocks.AIR.defaultBlockState();
        var level = BlocksLevel.of(Map.of(pos, state)).withServer();
        Allocated.set(level, Level.class, "levelData", Allocated.of(PrimaryLevelData.class));
        var before = Allocated.of(BlockSnapshot.class);
        Allocated.set(before, BlockSnapshot.class, "pos", pos);
        Allocated.set(before, BlockSnapshot.class, "state", air);
        level.capturedBlockSnapshots = new ArrayList<>(List.of(before));
        for (boolean tile : new boolean[] {true, false}) {
            mine.tile = tile;
            mine.added = 0;
            level.captureBlockSnapshots = true;
            VanillaSwap1710.addedFirst(swap, level, pos, state); // the world's own onPlace is not mixed in here: only the replay is counted
            level.captureBlockSnapshots = false;
            assertTrue(VanillaSwap1710.onPlace(swap, level, pos, air, () -> {}));
            assertEquals(tile ? 0 : 1, mine.added, "tile entity: " + tile);
        }
        mine.tile = true;
        assertTrue(VanillaSwap1710.onPlace(swap, level, pos, air, () -> {}));
        assertEquals(2, mine.added, "a placement of its own is heard");
    }

    static class OwnTile extends TileEntity {
    }

    static class Vault extends Block implements ITileEntityProvider {
        Vault() {
            super(Material.rock);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new OwnTile();
        }
    }

    @Test
    void aBlockWithATileOfItsOwnRunsInAVanillaBlockWithoutOne() throws Exception {
        var modern = Blocks.LAPIS_BLOCK;
        vanilla("lapis_block", modern);
        var mine = new Vault();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);
        var state = modern.defaultBlockState();
        assertSame(mine, VanillaSwap1710.swapOf(modern, state).replacement());
        var maker = org.kylebeep.legacyconnector.core.SwappedTiles.of(state);
        assertNotNull(maker);
        assertNull(maker.shape(state, null, net.minecraft.core.BlockPos.ZERO), "it looks as the vanilla block does");
        assertEquals(List.of(modern), VanillaSwap1710.tileBlocks());
        assertTrue(VanillaSwap1710.ownLooks().isEmpty());
    }

    static class SwingTile extends TileEntity {
        int ticks;

        @Override
        public void updateEntity() {
            ticks++;
        }
    }

    /** A door its tile entity's renderer moves, half as thick as the game's. */
    static class Swing extends legacyconnector.v1_7_10.net.minecraft.block.BlockDoor implements ITileEntityProvider {
        int broken;

        Swing() {
            super(Material.wood);
        }

        @Override
        public int getRenderType() {
            return -1;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new SwingTile();
        }

        @Override
        public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            setBlockBounds(0, 0, 0, 1, 1, 0.125F);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
            return legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 0.125);
        }

        @Override
        public void addCollisionBoxesToList(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mask, List list,
                legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
            list.add(getSelectedBoundingBoxFromPool(world, x, y, z));
        }

        @Override
        public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
            broken++;
        }
    }

    /** The door of a door mod: the game's door holds its tile entity, has its boxes, and is drawn by its renderer. */
    @Test
    void aDoorWithATileOfItsOwnRunsInTheGamesDoor() throws Exception {
        var modern = Blocks.OAK_DOOR;
        vanilla("wooden_door", modern);
        var mine = new Swing();
        Block.blockRegistry.putObject("minecraft:wooden_door", mine);
        var state = modern.defaultBlockState();
        assertSame(mine, VanillaSwap1710.swapOf(modern, state).replacement());
        assertEquals(modern.getStateDefinition().getPossibleStates().size(), VanillaSwap1710.ownLooks().get(mine).size());

        var type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type.set(null, net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity::new, modern).build(null));
        try {
            var at = new net.minecraft.core.BlockPos(4, 66, 4);
            var level = BlocksLevel.withTiles(Map.of(at, state), false);
            var maker = org.kylebeep.legacyconnector.core.SwappedTiles.of(state);
            var host = (org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity) maker.make(at, state);
            host.setLevel(level);
            var tile = (SwingTile) host.legacy();
            assertNotNull(tile);
            host.setBlockState(state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN, true));
            assertSame(tile, host.legacy(), "opened: the same door");
            maker.ticker().tick(level, at, state, host);
            assertEquals(1, tile.ticks);
            assertEquals(0.125, maker.shape(state, level, at).bounds().maxZ, 1e-6);
            assertEquals(0.125, maker.collision(state, level, at, net.minecraft.world.phys.shapes.CollisionContext.empty()).bounds().maxZ, 1e-6);
            assertNull(maker.shape(state, net.minecraft.world.level.EmptyBlockGetter.INSTANCE, at), "no world to ask in");
            var saved = host.saveWithoutMetadata(level.registryAccess()); // the test's type has no name
            assertTrue(saved.contains("legacy"));
        } finally {
            type.set(null, before);
        }
    }

    static class SlowTile extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace {
    }

    static class SlowFurnace extends legacyconnector.v1_7_10.net.minecraft.block.BlockFurnace {
        SlowFurnace(boolean lit) {
            super(lit);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new SlowTile();
        }
    }

    /** A furnace mod: the game's class with another tile entity opens, drops and compares by the old class's code. */
    @Test
    void theOldFurnaceClassWorksOnTheModsTile() {
        var modern = Blocks.FURNACE;
        vanilla("furnace", modern);
        var mine = new SlowFurnace(false);
        Block.blockRegistry.putObject("minecraft:furnace", mine);
        var unlit = modern.defaultBlockState();
        var swap = VanillaSwap1710.swapOf(modern, unlit);
        assertSame(mine, swap.replacement());
        assertTrue(swap.activated && swap.broken && swap.tiles && !swap.ownLook);
        assertTrue(org.kylebeep.legacyconnector.core.SwappedTiles.of(unlit).comparator(unlit));
        var lit = unlit.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true);
        assertNull(VanillaSwap1710.swapOf(modern, lit), "the lit furnace was a block of its own");
        assertTrue(mine.mcc$ownTiles);
    }

    @Test
    void theSubstitutionCallSwapsWithForgesChecks() throws Exception {
        var modern = Blocks.COAL_BLOCK;
        vanilla("coal_block", modern);
        var mine = new Counting();
        assertEquals("The replacement target is not present. This won't work", assertThrows(NullPointerException.class,
                () -> GameRegistry.addSubstitutionAlias("minecraft:no_such_block", GameRegistry.Type.BLOCK, mine)).getMessage());
        var wrong = assertThrows(IncompatibleSubstitutionException.class, () -> GameRegistry.addSubstitutionAlias("minecraft:tnt", GameRegistry.Type.BLOCK, mine));
        assertEquals("The substitute " + Counting.class.getName() + " for minecraft:tnt (type " + BlockTNT.class.getName()
                + ") is type incompatible.", wrong.getMessage());
        assertThrows(IllegalArgumentException.class, () -> GameRegistry.addSubstitutionAlias("minecraft:coal_block", GameRegistry.Type.BLOCK,
                Block.blockRegistry.getObject("minecraft:stone")));
        assertNull(VanillaSwap1710.swapOf(modern, modern.defaultBlockState()));

        GameRegistry.addSubstitutionAlias("minecraft:coal_block", GameRegistry.Type.BLOCK, mine);
        UNDO.add(() -> {
            try {
                var f = GameRegistry.class.getDeclaredField("SUBSTITUTIONS");
                f.setAccessible(true);
                ((Map<?, ?>) f.get(null)).clear();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        assertSame(mine, VanillaSwap1710.swapOf(modern, modern.defaultBlockState()).replacement());
        assertThrows(ExistingSubstitutionException.class, () -> GameRegistry.addSubstitutionAlias("minecraft:coal_block", GameRegistry.Type.BLOCK, new Counting()));
        assertThrows(ExistingSubstitutionException.class, () -> GameRegistry.addSubstitutionAlias("minecraft:lapis_block", GameRegistry.Type.BLOCK, mine));
    }

    /** Says only how it drops, not what. */
    static class Dropping extends Block {
        final List<Float> chances = new ArrayList<>();

        Dropping() {
            super(Material.rock);
        }

        @Override
        public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
            chances.add(chance);
        }
    }

    /** Stays until it is harvested, and stands what a creature blows up. */
    static class Tough extends Block {
        Tough() {
            super(Material.rock);
        }

        @Override
        public boolean removedByPlayer(World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z, boolean willHarvest) {
            return willHarvest || super.removedByPlayer(world, player, x, y, z, willHarvest);
        }

        @Override
        public float getExplosionResistance(legacyconnector.v1_7_10.net.minecraft.entity.Entity exploder) {
            return exploder.ticksExisted + 1000.0F;
        }
    }

    @Test
    void theModSaysHowAPlayerTakesTheBlockAwayAndWhatItStands() throws ReflectiveOperationException {
        var modern = Blocks.LAPIS_BLOCK;
        vanilla("lapis_block", modern);
        var mine = new Tough();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);
        var swap = VanillaSwap1710.swapOf(modern, modern.defaultBlockState());
        assertTrue(swap.removed && swap.resistance, "the game's getExplosionResistance(entity) is enough");
        int[] ran = {0};
        assertEquals(Boolean.TRUE, VanillaSwap1710.removed(swap, null, net.minecraft.core.BlockPos.ZERO, null, true, () -> ran[0]++ == 0));
        assertEquals(0, ran[0]);
        assertEquals(Boolean.TRUE, VanillaSwap1710.removed(swap, null, net.minecraft.core.BlockPos.ZERO, null, false, () -> ran[0]++ == 0));
        assertEquals(1, ran[0], "super is the game's removal");
    }

    @Test
    void anExplosionAsksWithItsChance() throws ReflectiveOperationException {
        var modern = Blocks.LAPIS_BLOCK;
        vanilla("lapis_block", modern);
        var mine = new Dropping();
        Block.blockRegistry.putObject("minecraft:lapis_block", mine);
        var state = modern.defaultBlockState();
        var swap = VanillaSwap1710.swapOf(modern, state);
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(null)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.ZERO);
        assertNull(VanillaSwap1710.drops(swap, state, params), "outside an explosion the loot table answers");
        VanillaSwap1710.explode(4.0F, () -> assertEquals(List.of(), VanillaSwap1710.drops(swap, state, params)));
        assertEquals(List.of(0.25F), mine.chances);
        assertNull(VanillaSwap1710.drops(swap, state, params));
    }
}
