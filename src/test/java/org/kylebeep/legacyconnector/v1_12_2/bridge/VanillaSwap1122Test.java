package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSlime;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.StaticFields;

/**
 * Forge 1.12.2 let a mod register its block, item or potion under a vanilla name, replacing the entry: the world's block or effect of that
 * name ran the mod's code. The vanilla modern block or effect stays and runs the mod's object; the name, its id and the vanilla constants
 * answer the mod's object, and no second entry is made.
 */
class VanillaSwap1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final java.util.List<Runnable> UNDO = new java.util.ArrayList<>();

    /** Puts the vanilla objects back for the other tests of this JVM. */
    @AfterAll
    static void restore() {
        for (int i = UNDO.size() - 1; i >= 0; i--) UNDO.get(i).run();
    }

    private static void keep(Class<?> owner, String field, Object vanilla, Object modern) throws Exception {
        var f = owner.getField(field);
        UNDO.add(() -> {
            try {
                StaticFields.set(f, vanilla);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            VanillaSwap1122.forget(modern);
        });
    }

    /** A mod's slime block: bounces as vanilla's and counts what touches it. */
    static class Springy extends BlockSlime {
        int collisions;

        @Override
        public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
            collisions++;
        }

        @Override
        public void onLanded(World world, Entity entity) {
            super.onLanded(world, entity);
        }
    }

    @Test
    void aModsBlockUnderAVanillaNameRunsInTheVanillaBlock() throws Exception {
        var name = new ResourceLocation("minecraft", "slime");
        Block vanilla = Registries1122.BLOCKS.getValue(name);
        assertNotNull(vanilla);
        assertSame(vanilla, Blocks.SLIME_BLOCK);
        var modern = net.minecraft.world.level.block.Blocks.SLIME_BLOCK;
        assertSame(modern, vanilla.mcc$modern);
        int id = Registries1122.BLOCKS.getID(vanilla);
        int modernBlocks = BuiltInRegistries.BLOCK.size();
        keep(Blocks.class, "SLIME_BLOCK", vanilla, modern);

        Springy springy = new Springy();
        springy.setRegistryName(name);
        Registries1122.BLOCKS.register(springy);
        UNDO.add(() -> Registries1122.BLOCKS.register(vanilla));

        // the name, its id, the delegate and the Blocks constant answer the mod's block; no second entry anywhere
        assertSame(springy, Registries1122.BLOCKS.getValue(name));
        assertEquals(id, Registries1122.BLOCKS.getID(springy));
        assertSame(springy, vanilla.delegate.get());
        assertSame(springy, Blocks.SLIME_BLOCK);
        assertEquals(name, springy.getRegistryName());
        assertEquals(modernBlocks, BuiltInRegistries.BLOCK.size());
        // the world's slime block reads as the mod's, and the mod's states place vanilla's
        assertSame(modern, springy.mcc$modern);
        assertSame(springy, StatesBridge1122.legacyBlock(modern.defaultBlockState()));
        assertSame(springy, StatesBridge1122.toLegacy(modern.defaultBlockState()).getBlock());
        assertSame(modern, StatesBridge1122.toModern(springy.getDefaultState()).getBlock());
        // the hooks the mod's class declares are forwarded, the others stay vanilla's
        var swap = VanillaSwap1122.swapOf(modern);
        assertNotNull(swap);
        assertSame(springy, swap.replacement());
        assertTrue(swap.collision);
        assertTrue(swap.landed);
        assertFalse(swap.walk);
        assertFalse(swap.tick);
        assertNull(VanillaSwap1122.swapOf(net.minecraft.world.level.block.Blocks.STONE));
    }

    /** A mod's torch, which burns down: today a torch on a wall is another block than the one on the floor. */
    static class Burning extends legacyconnector.v1_12_2.net.minecraft.block.BlockTorch {
        int broken, added;

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {}

        @Override
        public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            added++;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            broken++;
        }
    }

    @Test
    void aBlockThatIsSeveralTodayRunsInEachOfThem() throws Exception {
        var name = new ResourceLocation("minecraft", "torch");
        Block vanilla = Registries1122.BLOCKS.getValue(name);
        var floor = net.minecraft.world.level.block.Blocks.TORCH;
        var wall = net.minecraft.world.level.block.Blocks.WALL_TORCH;
        keep(Blocks.class, "TORCH", vanilla, floor);
        UNDO.add(() -> VanillaSwap1122.forget(wall));
        int modernBlocks = BuiltInRegistries.BLOCK.size();
        var torch = new Burning();
        torch.setRegistryName(name);
        Registries1122.BLOCKS.register(torch);
        UNDO.add(() -> Registries1122.BLOCKS.register(vanilla));

        assertEquals(name, torch.getRegistryName());
        assertEquals(modernBlocks, BuiltInRegistries.BLOCK.size(), "no block of its own");
        assertSame(torch, Blocks.TORCH);
        var swap = VanillaSwap1122.swapOf(floor);
        assertSame(torch, swap.replacement());
        var facing = net.minecraft.world.level.block.WallTorchBlock.FACING;
        var FACING = legacyconnector.v1_12_2.net.minecraft.block.BlockTorch.FACING;
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var state = wall.defaultBlockState().setValue(facing, side);
            assertSame(swap, VanillaSwap1122.swapOf(wall, state));
            var old = StatesBridge1122.toLegacy(state);
            assertSame(torch, old.getBlock());
            assertEquals(side.getName(), ((legacyconnector.v1_12_2.net.minecraft.util.EnumFacing) old.getValue(FACING)).getName());
            assertSame(state, StatesBridge1122.toModern(old));
        }
        assertSame(floor.defaultBlockState(), StatesBridge1122.toModern(torch.getDefaultState()));
        assertTrue(swap.ticksRandomly(), "1.12.2's torch ticked, today's does not");
        assertFalse(wall.defaultBlockState().isRandomlyTicking());

        // another state of the same old block is no new block
        Runnable none = () -> {};
        assertFalse(VanillaSwap1122.onRemove(swap, floor.defaultBlockState(), null, net.minecraft.core.BlockPos.ZERO, wall.defaultBlockState(), none));
        assertFalse(VanillaSwap1122.onPlace(swap, wall.defaultBlockState(), null, net.minecraft.core.BlockPos.ZERO, floor.defaultBlockState(), none));
        assertEquals(0, torch.broken + torch.added);
    }

    /** What a pot holds was in its tile entity, and each plant is a pot of its own today: the game's pots stay the game's. */
    @Test
    void aModsFlowerPotStaysABlockOfItsOwn() {
        class Pot extends legacyconnector.v1_12_2.net.minecraft.block.BlockFlowerPot {}
        var pot = new Pot();
        pot.setRegistryName("minecraft", "flower_pot");
        var vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "flower_pot"));
        assertFalse(VanillaSwap1122.adoptBlock(vanilla, pot));
        org.kylebeep.legacyconnector.core.HandedPot.set(null);
        assertNull(VanillaSwap1122.swapOf(net.minecraft.world.level.block.Blocks.FLOWER_POT));
        assertNull(VanillaSwap1122.swapOf(net.minecraft.world.level.block.Blocks.POTTED_POPPY));
    }

    /** Its metadata is not the plant, so it must not run in the pots of today that hold one. */
    @Test
    void aFlowerPotWithoutATileEntityStaysABlockOfItsOwnToo() {
        class Pot extends legacyconnector.v1_12_2.net.minecraft.block.BlockFlowerPot {
            @Override
            public boolean hasTileEntity(IBlockState state) {
                return false;
            }

            @Override
            public IBlockState getStateFromMeta(int meta) {
                return getDefaultState().withProperty(LEGACY_DATA, meta);
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                return state.getValue(LEGACY_DATA);
            }
        }
        var pot = new Pot();
        pot.setRegistryName("minecraft", "flower_pot");
        assertFalse(pot.hasTileEntity(pot.getDefaultState()));
        String why = VanillaSwap1122.misfit(pot, net.minecraft.world.level.block.Blocks.FLOWER_POT, new java.util.LinkedHashSet<>());
        assertEquals("its metadata 1 is no state of the vanilla block", why);
    }

    /** A mod's obsidian with its own breaking and ticks, passing the break on to the base class. */
    static class Crumbling extends Block {
        int broken, ticks;

        Crumbling() {
            super(Material.ROCK);
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            broken++;
            super.breakBlock(world, pos, state);
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
            ticks++;
        }
    }

    @Test
    void aSuperCallOfAForwardedHookRunsTheVanillaBehaviourOnce() throws Exception {
        var crumbling = new Crumbling();
        crumbling.setRegistryName("minecraft", "obsidian");
        var vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "obsidian"));
        var modern = (net.minecraft.world.level.block.Block) vanilla.mcc$modern;
        keep(Blocks.class, "OBSIDIAN", vanilla, modern);
        assertTrue(VanillaSwap1122.adoptBlock(vanilla, crumbling));
        var swap = VanillaSwap1122.swapOf(modern);
        assertTrue(swap.broken);
        assertTrue(swap.tick);
        assertTrue(swap.randomTick);
        int[] vanillaRuns = {0};
        VanillaSwap1122.forward("onRemove", swap, () -> vanillaRuns[0]++, () -> crumbling.breakBlock(null, null, null));
        assertEquals(1, crumbling.broken);
        assertEquals(1, vanillaRuns[0]);
        // an override that does not call super leaves the vanilla call out
        VanillaSwap1122.forward("tick", swap, () -> vanillaRuns[0]++, () -> crumbling.updateTick(null, null, null, new Random()));
        assertEquals(1, crumbling.ticks);
        assertEquals(1, vanillaRuns[0]);
        // outside a forwarded call the base class does what it always did
        assertFalse(VanillaSwap1122.superToVanilla(crumbling));
    }

    /** A block with tile entities cannot run in a vanilla block that has none. */
    static class Vault extends Block {
        Vault() {
            super(Material.ROCK);
        }

        @Override
        public boolean hasTileEntity(IBlockState state) {
            return true;
        }
    }

    @Test
    void aBlockTheVanillaBlockCannotHoldIsNotSwapped() {
        var vault = new Vault();
        vault.setRegistryName("minecraft", "bookshelf");
        var vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "bookshelf"));
        assertFalse(VanillaSwap1122.adoptBlock(vanilla, vault));
        assertNull(VanillaSwap1122.swapOf((net.minecraft.world.level.block.Block) vanilla.mcc$modern));
    }

    /** A mod's tile, with a field of its own (a coloured comparator's colour). */
    static class ColourTile extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity {
        int colour = 9;
    }

    /** A mod's comparator under the vanilla name, making a tile of its own class. */
    static class ColouredComparator extends legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneComparator {
        ColouredComparator() {
            super(false);
        }

        @Override
        public boolean hasTileEntity(IBlockState state) {
            return true;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity createTileEntity(World world, IBlockState state) {
            return new ColourTile();
        }
    }

    @Test
    void aBlockWhoseTileIsTheModsOwnKeepsItInTheVanillaBlock() throws Exception {
        // the vanilla comparator's own block entity holds vanilla data: the mod's tile (its colour) is there in its place
        var comparator = new ColouredComparator();
        comparator.setRegistryName("minecraft", "unpowered_comparator");
        var vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "unpowered_comparator"));
        var modern = (net.minecraft.world.level.block.Block) vanilla.mcc$modern;
        keep(Blocks.class, "UNPOWERED_COMPARATOR", vanilla, modern);
        assertTrue(VanillaSwap1122.adoptBlock(vanilla, comparator));
        try {
            assertSame(comparator, VanillaSwap1122.swapOf(modern).replacement());
            assertNotNull(org.kylebeep.legacyconnector.core.SwappedTiles.of(modern.defaultBlockState()));
        } finally {
            VanillaSwap1122.forget(modern);
        }
        assertNull(org.kylebeep.legacyconnector.core.SwappedTiles.of(modern.defaultBlockState()));
    }

    /** A mod's saturation, ticking on its own schedule. */
    static class Sated extends Potion {
        int performed;

        Sated() {
            super(false, 0xF82423);
        }

        @Override
        public void performEffect(EntityLivingBase entity, int amplifier) {
            performed++;
        }

        @Override
        public boolean isReady(int duration, int amplifier) {
            return duration % 7 == 0;
        }
    }

    @Test
    void aModsPotionUnderAVanillaNameRunsInTheVanillaEffect() throws Exception {
        var name = new ResourceLocation("minecraft", "saturation");
        Potion vanilla = MobEffects.SATURATION;
        assertSame(vanilla, Registries1122.POTIONS.getValue(name));
        var modern = vanilla.mcc$modern().value();
        int effects = BuiltInRegistries.MOB_EFFECT.size();
        keep(MobEffects.class, "SATURATION", vanilla, modern);

        var sated = new Sated();
        sated.setRegistryName(name);
        Registries1122.POTIONS.register(sated);
        UNDO.add(() -> Registries1122.POTIONS.register(vanilla));

        assertSame(sated, Registries1122.POTIONS.getValue(name));
        assertSame(sated, MobEffects.SATURATION);
        assertEquals(effects, BuiltInRegistries.MOB_EFFECT.size());
        var swap = VanillaSwap1122.effectSwapOf(modern);
        assertNotNull(swap);
        assertTrue(swap.ticks);
        assertTrue(swap.ready);
        assertEquals(Boolean.TRUE, VanillaSwap1122.shouldApply(swap, 14, 0));
        assertEquals(Boolean.FALSE, VanillaSwap1122.shouldApply(swap, 15, 0));
        assertNull(VanillaSwap1122.effectSwapOf(net.minecraft.world.effect.MobEffects.REGENERATION.value()));
    }

    /** A mod's chorus flower: counts its ticks and leaves the growing to the game. */
    static class Counted extends Block {
        int ticks;

        Counted() {
            super(Material.PLANTS);
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
            ticks++;
            super.updateTick(world, pos, state, random);
        }
    }

    /** A growth lamp of another mod ticks the replacement itself: its super call is the tick of the game's block, which does not come back to the mod. */
    @Test
    void superOutsideTheWorldsCallRunsTheGamesBlock() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var modern = net.minecraft.world.level.block.Blocks.CHORUS_FLOWER;
        Block vanilla = Blocks.CHORUS_FLOWER;
        keep(Blocks.class, "CHORUS_FLOWER", vanilla, modern);
        var mine = new Counted();
        mine.setRegistryName(new ResourceLocation("minecraft", "chorus_flower"));
        assertTrue(VanillaSwap1122.adoptBlock(vanilla, mine));

        var at = new net.minecraft.core.BlockPos(5, 70, 5);
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, modern.defaultBlockState(),
                at.below(), net.minecraft.world.level.block.Blocks.END_STONE.defaultBlockState())).withWorldData().withServer().writable();
        var world = WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
        var pos = new BlockPos(5, 70, 5);
        assertSame(mine, world.getBlockState(pos).getBlock());
        mine.updateTick(world, pos, world.getBlockState(pos), new Random(1));
        assertEquals(1, mine.ticks);
        assertTrue(level.getBlockState(at.above()).is(modern), "it did not grow");

        var swap = VanillaSwap1122.swapOf(modern);
        VanillaSwap1122.plain(mine, "tick", () -> assertFalse(VanillaSwap1122.randomTick(swap, modern.defaultBlockState(), null, null, () -> {})));
        assertEquals(1, mine.ticks);
    }

    /** A mod's sponge that listens to everything a player does to it, and passes it on. */
    static class Attentive extends Block {
        final java.util.List<String> heard = new java.util.ArrayList<>();

        Attentive() {
            super(Material.SPONGE);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
                legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float x, float y, float z) {
            heard.add("use");
            return super.onBlockActivated(world, pos, state, player, hand, facing, x, y, z);
        }

        @Override
        public void onBlockClicked(World world, BlockPos pos, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            heard.add("click");
            super.updateTick(world, pos, null, null); // another hook's base is not this call's
            super.onBlockClicked(world, pos, player);
            super.onBlockClicked(world, pos, player);
        }

        @Override
        public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            heard.add("placed");
        }

        @Override
        public boolean eventReceived(IBlockState state, World world, BlockPos pos, int id, int param) {
            heard.add("event " + id);
            return id == 1 ? super.eventReceived(state, world, pos, id, param) : id == 2;
        }

        @Override
        public void onBlockHarvested(World world, BlockPos pos, IBlockState state, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            heard.add("harvested");
            if (player == null) throw new IllegalStateException("nobody");
        }

        @Override
        public void onPlayerDestroy(World world, BlockPos pos, IBlockState state) {
            heard.add("destroyed");
        }
    }

    @Test
    void whatAPlayerDoesToTheWorldsBlockReachesTheMod() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var modern = net.minecraft.world.level.block.Blocks.SPONGE;
        Block vanilla = Blocks.SPONGE;
        keep(Blocks.class, "SPONGE", vanilla, modern);
        var mine = new Attentive();
        mine.setRegistryName(new ResourceLocation("minecraft", "sponge"));
        // the wet sponge is another block today, so its metadata does not fit: the swap itself is what is looked at here
        var swap = new VanillaSwap1122.BlockSwap(vanilla, mine);
        assertTrue(swap.activated && swap.clicked && swap.placedBy && swap.event && swap.harvested && swap.destroyed);

        var at = new net.minecraft.core.BlockPos(5, 70, 5);
        var state = modern.defaultBlockState();
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, state)).withWorldData().withServer().writable();
        int[] ran = {0};
        assertTrue(VanillaSwap1122.attack(swap, level, at, null, () -> ran[0]++));
        assertEquals(1, ran[0], "vanilla's part of the click runs once");
        assertTrue(VanillaSwap1122.placedBy(swap, state, level, at, null, net.minecraft.world.item.ItemStack.EMPTY, () -> ran[0]++));
        assertEquals(1, ran[0], "the mod left super out");
        assertEquals(Boolean.TRUE, VanillaSwap1122.triggerEvent(swap, state, level, at, 1, 0, () -> true));
        assertEquals(Boolean.FALSE, VanillaSwap1122.triggerEvent(swap, state, level, at, 1, 0, () -> false));
        assertEquals(Boolean.TRUE, VanillaSwap1122.triggerEvent(swap, state, level, at, 2, 0, () -> false));
        VanillaSwap1122.harvested(swap, state, level, at, null);
        VanillaSwap1122.destroyed(swap, state, level, at);
        assertEquals(List.of("click", "placed", "event 1", "event 1", "event 2", "harvested", "destroyed"), mine.heard);

        // the click: super answers what vanilla's block says
        for (boolean says : new boolean[] {true, false}) {
            var frame = VanillaSwap1122.hook("onBlockActivated", swap, () -> says, () -> mine.onBlockActivated(null, null, null, null, null, null, 0, 0, 0));
            assertTrue(frame.ran);
            assertEquals(says, frame.answer);
        }
        // the mod's super call from outside the world's own does not come back to it
        int before = mine.heard.size();
        VanillaSwap1122.plain(mine, "onBlockClicked", () -> assertFalse(VanillaSwap1122.attack(swap, level, at, null, () -> {})));
        VanillaSwap1122.plain(mine, "eventReceived", () -> assertNull(VanillaSwap1122.triggerEvent(swap, state, level, at, 1, 0, () -> true)));
        VanillaSwap1122.plain(mine, "onBlockActivated", () -> {
            assertNull(VanillaSwap1122.useItemOn(swap, state, level, at, null, net.minecraft.world.InteractionHand.MAIN_HAND, null, () -> null));
            assertNull(VanillaSwap1122.useWithoutItem(swap, state, level, at, null, null, () -> null));
        });
        assertEquals(before, mine.heard.size());
        assertFalse(VanillaSwap1122.awaitsSuper(mine, "onBlockActivated"));
    }

    /** A mod's sponge that says how it is broken, what it drops and how it stands an explosion. */
    static class Breakable extends Block {
        final java.util.List<String> heard = new java.util.ArrayList<>();

        Breakable() {
            super(Material.SPONGE);
        }

        @Override
        public void onBlockHarvested(World world, BlockPos pos, IBlockState state, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            heard.add("harvested");
        }

        @Override
        public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
                boolean willHarvest) {
            heard.add("removed " + willHarvest);
            return willHarvest || super.removedByPlayer(state, world, pos, player, willHarvest);
        }

        @Override
        public void harvestBlock(World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, BlockPos pos, IBlockState state,
                legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            heard.add("harvest " + (state.getBlock() == this));
        }

        @Override
        public void getDrops(legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> drops,
                legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
            drops.add(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(Items.STICK, 3));
        }

        @Override
        public float getExplosionResistance(Entity exploder) {
            return exploder == null ? 7.0F : 1.0F;
        }
    }

    @Test
    void theModSaysHowTheWorldsBlockBreaks() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var modern = net.minecraft.world.level.block.Blocks.SPONGE;
        Block vanilla = Blocks.SPONGE;
        keep(Blocks.class, "SPONGE", vanilla, modern);
        var mine = new Breakable();
        mine.setRegistryName(new ResourceLocation("minecraft", "sponge"));
        var swap = new VanillaSwap1122.BlockSwap(vanilla, mine);
        assertTrue(swap.removed && swap.harvest && swap.ownDrops && swap.resistance && !swap.dropChance);
        var plain = new VanillaSwap1122.BlockSwap(vanilla, new Attentive());
        assertFalse(plain.removed || plain.harvest || plain.ownDrops || plain.dropChance || plain.resistance);

        var at = new net.minecraft.core.BlockPos(5, 70, 5);
        var state = modern.defaultBlockState();
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, state)).withWorldData().withServer().writable();
        VanillaSwap1122.harvested(swap, state, level, at, null);
        assertEquals(List.of(), mine.heard, "removedByPlayer says it");
        int[] ran = {0};
        assertNull(VanillaSwap1122.removed(plain, state, level, at, null, false, () -> true));
        assertEquals(Boolean.TRUE, VanillaSwap1122.removed(swap, state, level, at, null, true, () -> ran[0]++ == 0));
        assertEquals(0, ran[0], "the mod keeps the block until it is harvested");
        assertEquals(Boolean.TRUE, VanillaSwap1122.removed(swap, state, level, at, null, false, () -> ran[0]++ == 0));
        assertEquals(1, ran[0], "super is the game's removal");
        assertEquals(List.of("removed true", "removed false", "harvested"), mine.heard);
        assertEquals(7.0F, VanillaSwap1122.resistance(swap, level, at, null));
        assertNull(VanillaSwap1122.resistance(plain, level, at, null));

        var pos = new BlockPos(5, 70, 5);
        var drops = Block.mcc$captureSpawns(() -> mine.dropBlockAsItemWithChance(WorldBridge1122.wrap((net.minecraft.world.level.Level) level), pos, mine.getDefaultState(), 1.0F, 0));
        assertEquals(1, drops.size());
        assertEquals(3, drops.get(0).getCount());
    }

    @Test
    void aModsItemUnderAVanillaNameAnswersLegacyLookups() throws Exception {
        var name = new ResourceLocation("minecraft", "stick");
        Item vanilla = Registries1122.ITEMS.getValue(name);
        assertNotNull(vanilla);
        keep(Items.class, "STICK", vanilla, null);
        var twig = new Item();
        twig.setRegistryName(name);
        Registries1122.ITEMS.register(twig);
        UNDO.add(() -> Registries1122.ITEMS.register(vanilla));
        assertSame(twig, Registries1122.ITEMS.getValue(name));
        assertSame(twig, Items.STICK);
        assertSame(vanilla.mcc$vanillaModern, twig.mcc$vanillaModern);
    }
}
