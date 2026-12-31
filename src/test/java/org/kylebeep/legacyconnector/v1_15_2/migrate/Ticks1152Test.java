package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.testsupport.SmallLevel;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Ticks1144;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockTicks1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/** What {@code Block.tick} of the game's blocks did up to 1.15.2 (IceBlock.tick, CactusBlock.tick, ... in the client jars of 1.13.2, 1.14.4 and 1.15.2). */
class Ticks1152Test {
    private static final BlockPos AT = new BlockPos(0, 64, 0);
    private static final RandomSource RANDOM = RandomSource.create(5);

    /** A mod's ice with a tick that calls super. */
    public static class OwnIce extends IceBlock {
        int own;

        OwnIce() {
            super(Properties.of().randomTicks());
        }

        @Override
        public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            own++;
            Ticks1152.superTick(this, state, level, pos, random);
        }
    }

    /** A mod's ice whose randomTick calls super. */
    public static class RandomIce extends IceBlock {
        int own;

        RandomIce() {
            super(Properties.of().randomTicks());
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            own++;
            Ticks1144.superRandomTick(this, state, level, pos, new Random(3));
        }
    }

    /** A mod's plain block of 1.14.4 with a tick and a randomTick that calls super. */
    public static class Foam extends Block {
        int ticks;

        Foam() {
            super(Properties.of().randomTicks());
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            Ticks1144.superRandomTick(this, state, level, pos, new Random(3));
        }

        @Override
        public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            ticks++;
        }
    }

    public static class OwnLeaves extends LeavesBlock {
        int ticks;
        int decays;

        OwnLeaves() {
            super(Properties.of().randomTicks());
        }

        /** Asked by the game's randomTick alone. */
        @Override
        protected boolean decaying(BlockState state) {
            decays++;
            return false;
        }

        @Override
        public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            ticks++;
        }
    }

    public static class WetMagma extends MagmaBlock {
        int ticks;

        WetMagma() {
            super(Properties.of().randomTicks());
        }

        @Override
        public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            ticks++;
        }
    }

    public static class OwnCrop extends CropBlock {
        OwnCrop(Properties properties) {
            super(properties);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
    }

    @Test
    void theGamesIceMeltsInItsTick() {
        var level = SmallLevel.make().with(AT, Blocks.ICE.defaultBlockState());
        Ticks1152.stateTick(Blocks.ICE.defaultBlockState(), level, AT, RANDOM);
        assertEquals(Blocks.WATER.defaultBlockState(), level.getBlockState(AT));
        level.with(AT, Blocks.ICE.defaultBlockState());
        Ticks1144.stateTick(Blocks.ICE.defaultBlockState(), level, AT, new Random(3));
        assertEquals(Blocks.WATER.defaultBlockState(), level.getBlockState(AT));
        level.with(AT, Blocks.ICE.defaultBlockState());
        Ticks1144.tick(Blocks.ICE, Blocks.ICE.defaultBlockState(), level, AT, new Random(3));
        assertEquals(Blocks.WATER.defaultBlockState(), level.getBlockState(AT));
    }

    @Test
    void aModsSuperTickIsTheOldBody() {
        var ice = new OwnIce();
        var level = SmallLevel.make().with(AT, ice.defaultBlockState());
        BlockTicks1201.randomTick(ice, ice.defaultBlockState(), level, AT, RANDOM);
        assertEquals(1, ice.own);
        assertEquals(Blocks.WATER.defaultBlockState(), level.getBlockState(AT));
        level.with(AT, ice.defaultBlockState());
        Ticks1144.superTick(ice, ice.defaultBlockState(), level, AT, new Random(3));
        assertEquals(1, ice.own);
        assertEquals(Blocks.WATER.defaultBlockState(), level.getBlockState(AT));
    }

    /** The old body broke a cactus that cannot stay and ended there; one that can stay grew. */
    @Test
    void aCactusBreaksOrGrows() {
        var cactus = Blocks.CACTUS.defaultBlockState();
        var level = SmallLevel.make().with(AT, cactus).with(AT.below(), Blocks.STONE.defaultBlockState());
        Ticks1152.stateTick(cactus, level, AT, RANDOM);
        assertTrue(level.getBlockState(AT).isAir());
        assertTrue(level.getBlockState(AT.above()).isAir());
        level.with(AT, cactus).with(AT.below(), cactus).with(AT.below(2), Blocks.STONE.defaultBlockState());
        Ticks1152.stateTick(cactus, level, AT, RANDOM);
        assertEquals(cactus.setValue(CactusBlock.AGE, 1), level.getBlockState(AT));
    }

    /** Frosted ice had a tick of its own over ice's: it thaws in steps. */
    @Test
    void frostedIceDoesNotMeltAsIce() {
        var frosted = Blocks.FROSTED_ICE.defaultBlockState();
        var level = SmallLevel.make().with(AT, frosted);
        for (int i = 0; i < 3; i++) Ticks1152.stateTick(level.getBlockState(AT), level, AT, RandomSource.create(i));
        assertTrue(level.getBlockState(AT).is(Blocks.FROSTED_ICE));
    }

    /** 1.13.2 and 1.14.4: {@code super.randomTick(state, world, pos, random)} was the block's tick, but for leaves, liquids and magma. */
    @Test
    void theSuperRandomTickOf1144() {
        var level = SmallLevel.make();
        var foam = new Foam();
        foam.randomTick(foam.defaultBlockState(), level, AT, RANDOM);
        assertEquals(1, foam.ticks);
        var ice = new RandomIce();
        level.with(AT, ice.defaultBlockState());
        ice.randomTick(ice.defaultBlockState(), level, AT, RANDOM);
        assertEquals(1, ice.own);
        assertEquals(Blocks.WATER.defaultBlockState(), level.getBlockState(AT));
        var leaves = new OwnLeaves();
        Ticks1144.superRandomTick(leaves, leaves.defaultBlockState(), level, AT, new Random(3));
        assertEquals(0, leaves.ticks);
        assertEquals(1, leaves.decays);
        var magma = new WetMagma();
        level.with(AT, Blocks.WATER.defaultBlockState());
        SmallLevel.withWaterTag(() -> Ticks1144.superRandomTick(magma, magma.defaultBlockState(), level, AT, new Random(3)));
        assertEquals(0, magma.ticks);
        assertEquals(List.of("block.fire.extinguish", "large_smoke x8 at 0.5,65.25,0.5"), level.effects);
    }

    @Test
    void magmaFizzesOnlyInWater() {
        var level = SmallLevel.make().with(AT, Blocks.MAGMA_BLOCK.defaultBlockState()).with(AT.above(), Blocks.WATER.defaultBlockState());
        SmallLevel.withWaterTag(() -> BlockTicks1201.magmaRandomTick(Blocks.MAGMA_BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState(), level, AT, RANDOM));
        assertEquals(List.of(), level.effects);
        level.with(AT, Blocks.STONE_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        SmallLevel.withWaterTag(() -> BlockTicks1201.magmaRandomTick(Blocks.MAGMA_BLOCK, level.getBlockState(AT), level, AT, RANDOM));
        assertEquals(2, level.effects.size());
    }

    @Test
    void aGrownCropStillAsksForRandomTicks() {
        var crop = new OwnCrop(Block.Properties.of().randomTicks());
        var grown = crop.getStateForAge(crop.getMaxAge());
        assertFalse(grown.isRandomlyTicking(), "1.21.1");
        assertTrue(Ticks1152.ticksRandomly(crop, grown));
        assertFalse(Ticks1152.ticksRandomly(new OwnCrop(Block.Properties.of()), grown));
    }

    /** The classes the helper knows are those of the rows, and each has its random tick in {@code randomTick} now. */
    @Test
    void theRowsNameTheSameBlocks() throws Exception {
        var rows = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.15.2/mc-defaults.tsv")).stream().map(l -> l.split("\t"))
                .filter(f -> f.length > 1 && f[1].equals("randomTick") && !f[0].endsWith("/StairBlock")).map(f -> f[0].replace('/', '.'))
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(rows, Ticks1152.splitBlocks().stream().map(Class::getName).collect(Collectors.toCollection(TreeSet::new)));
        for (Class<?> c : Ticks1152.splitBlocks()) {
            assertNotNull(OwnMethods1201.declared(c, "randomTick", void.class, BlockState.class, ServerLevel.class, BlockPos.class, RandomSource.class), c.getName());
        }
    }
}
