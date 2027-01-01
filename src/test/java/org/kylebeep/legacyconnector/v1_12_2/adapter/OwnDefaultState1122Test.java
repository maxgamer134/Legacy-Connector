package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2, CommandSetBlock and CommandFill: a block named without a state is its getDefaultState, which the mod chose, not metadata 0. */
class OwnDefaultState1122Test {
    private static final PropertyInteger TURN = PropertyInteger.create("turn", 0, 15);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static class Turned extends Block {
        Turned(int turn) {
            super(Material.ROCK);
            to(turn);
        }

        void to(int turn) {
            setDefaultState(getBlockState().getBaseState().withProperty(TURN, turn));
        }

        @Override
        public BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, TURN);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(TURN, meta);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(TURN);
        }
    }

    private static Legacy1122PlainBlock hosted(String name, Block legacy) {
        legacy.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("owndefault", name));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        return Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("owndefault", name), modern);
    }

    private static int meta(BlockState state) {
        return state.getValue(Legacy1122Block.META);
    }

    private static int typed(String text) throws Exception {
        return meta(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), text, false).blockState());
    }

    @Test
    void aNameWithoutAStateIsTheModsDefault() throws Exception {
        var block = hosted("up", new Turned(1));
        Legacy1122BlockCore.takeOwnDefaults();
        assertEquals(1, meta(block.defaultBlockState()));
        assertEquals(1, typed("owndefault:up"));
        assertEquals(0, typed("owndefault:up[meta=0]"));
        assertEquals(7, typed("owndefault:up[meta=7]"));
    }

    @Test
    void aDefaultChosenAfterTheBlockWasMadeCounts() {
        var legacy = new Turned(2);
        var block = hosted("late", legacy);
        legacy.to(5);
        Legacy1122BlockCore.takeOwnDefaults();
        assertEquals(5, meta(block.defaultBlockState()));
        assertEquals(5, (int) org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(block.defaultBlockState()).getValue(TURN));
    }

    /** What a world has saved reads the same as before, in all sixteen states, and is written the same. */
    @Test
    void savedStatesStayTheSame() {
        var block = hosted("saved", new Turned(3));
        var before = new CompoundTag[16];
        for (int m = 0; m < 16; m++) before[m] = (CompoundTag) BlockState.CODEC.encodeStart(NbtOps.INSTANCE, block.stateForMeta(m)).getOrThrow();
        Legacy1122BlockCore.takeOwnDefaults();
        assertEquals(3, meta(block.defaultBlockState()));
        for (int m = 0; m < 16; m++) {
            assertEquals(String.valueOf(m), before[m].getCompound("Properties").getString("meta"));
            assertEquals(m, meta(BlockState.CODEC.parse(NbtOps.INSTANCE, before[m]).getOrThrow()));
            assertEquals(m, meta(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), before[m])));
            assertEquals(before[m], BlockState.CODEC.encodeStart(NbtOps.INSTANCE, block.stateForMeta(m)).getOrThrow());
        }
    }

    /** Block.getStateForPlacement of 1.12.2 asks getStateFromMeta for the item's data value. */
    @Test
    void anItemWithoutSubtypesStillPlacesMetadata0() {
        var block = hosted("placed", new Turned(4));
        Legacy1122BlockCore.takeOwnDefaults();
        assertEquals(4, meta(block.defaultBlockState()));
        assertEquals(0, meta(block.getStateForPlacement(null)));
    }

    @Test
    void aBlockThatCannotTellKeepsMetadata0() {
        var block = hosted("mute", new Turned(6) {
            @Override
            public int getMetaFromState(IBlockState state) {
                throw new IllegalStateException("no metadata");
            }
        });
        Legacy1122BlockCore.takeOwnDefaults();
        assertEquals(0, meta(block.defaultBlockState()));
    }

    @Test
    void aBlockReplacedLaterTakesTheReplacementsDefault() {
        var original = new Turned(8);
        var block = hosted("replaced", original);
        Legacy1122BlockCore.takeOwnDefaults();
        var replacement = new Turned(9);
        replacement.setRegistryName(original.getRegistryName());
        Legacy1122BlockCore.refreshSwapped(Legacy1122BlockCore.rebindAll(original, replacement));
        assertEquals(9, meta(block.defaultBlockState()));
    }
}
