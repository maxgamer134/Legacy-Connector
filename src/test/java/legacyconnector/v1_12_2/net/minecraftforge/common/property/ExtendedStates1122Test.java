package legacyconnector.v1_12_2.net.minecraftforge.common.property;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMap;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/** The states of a block with unlisted properties: the container's own states are the clean ones, and one with a value knows its clean one. */
class ExtendedStates1122Test {
    private static final PropertyBool LIT = PropertyBool.create("lit");
    private static final PropertyInteger SIZE = PropertyInteger.create("size", 0, 3);
    private static final IUnlistedProperty<Integer> COUNT = Properties.toUnlisted(PropertyInteger.create("count", 0, 9));
    private static final IUnlistedProperty<Boolean> WET = Properties.toUnlisted(PropertyBool.create("wet"));

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Own extends Block {
        Own() {
            super(Material.ROCK);
            setDefaultState(getBlockState().getBaseState().withProperty(LIT, true).withProperty(SIZE, 2));
        }

        @Override
        public BlockStateContainer createBlockState() { // the compiled shim is public throughout
            return new ExtendedBlockState(this, new IProperty<?>[] {LIT, SIZE}, new IUnlistedProperty<?>[] {COUNT, WET});
        }
    }

    @Test
    void theCleanStateIsTheBlocksOwn() {
        Block block = new Own();
        IBlockState plain = block.getDefaultState();
        assertTrue(block.getBlockState().getValidStates().contains(plain));
        assertSame(plain, ((IExtendedBlockState) plain).getClean());
        IExtendedBlockState counted = ((IExtendedBlockState) plain).withProperty(COUNT, 5);
        assertNotSame(plain, counted);
        assertSame(plain, counted.getClean());
        assertEquals(5, counted.getValue(COUNT));
        assertNull(((IExtendedBlockState) plain).getValue(COUNT));
        assertEquals(Optional.of(5), counted.getUnlistedProperties().get(COUNT));
        assertEquals(java.util.Set.of(COUNT, WET), java.util.Set.copyOf(counted.getUnlistedNames()));
        assertSame(counted, counted.withProperty(COUNT, 5));
        assertSame(plain, counted.withProperty(COUNT, null), "no value left");
        assertSame(plain, counted.withProperty(WET, true).withProperty(COUNT, null).withProperty(WET, null));
    }

    @Test
    void theUnlistedPropertiesKeepTheirOrder() {
        IExtendedBlockState plain = (IExtendedBlockState) new Own().getDefaultState();
        var order = java.util.List.copyOf(plain.getUnlistedNames());
        assertEquals(order, java.util.List.copyOf(plain.withProperty(COUNT, 5).getUnlistedNames()));
        assertEquals(order, java.util.List.copyOf(plain.withProperty(WET, true).withProperty(COUNT, 5).getUnlistedNames()));
    }

    @Test
    void aListedValueChangesBoth() {
        Block block = new Own();
        IBlockState plain = block.getDefaultState();
        IExtendedBlockState counted = ((IExtendedBlockState) plain).withProperty(COUNT, 5);
        IExtendedBlockState small = (IExtendedBlockState) counted.withProperty(SIZE, 1).withProperty(LIT, false);
        assertEquals(5, small.getValue(COUNT));
        assertEquals(1, small.getValue(SIZE));
        assertFalse(small.getValue(LIT));
        assertTrue(small.getValue(COUNT) == 5 && counted.getValue(LIT));
        assertSame(plain.withProperty(LIT, false).withProperty(SIZE, 1), small.getClean());
        assertSame(plain, ((IExtendedBlockState) small.withProperty(SIZE, 2).withProperty(LIT, true)).getClean());
        assertSame(small, small.withProperty(SIZE, 1));
        assertEquals(2, ((IExtendedBlockState) small.cycleProperty(SIZE)).getValue(SIZE));
        assertEquals(4, ((BlockStateContainer.StateImplementation) small).getPropertyValueTable().size(), "the other values: three sizes, one light");
    }

    /** What a world stores and a model is chosen by. */
    @Test
    void theLayerFindsTheContainersState() {
        IBlockState plain = new Own().getDefaultState();
        assertSame(plain, StatesBridge1122.canonical(plain));
        assertSame(plain, StatesBridge1122.canonical(((IExtendedBlockState) plain).withProperty(COUNT, 5)));
        assertTrue(ExtendedBlockState.mcc$isSafeToCache(plain));
    }

    /** Forge gave the properties to the method mods override to make their own states. */
    @Test
    void aContainerOfAModGetsTheUnlistedProperties() {
        var asked = new AtomicInteger();
        Block block = new Own();
        var container = new ExtendedBlockState(block, new IProperty<?>[] {LIT}, new IUnlistedProperty<?>[] {COUNT}) {
            @Override
            public StateImplementation createState(Block owner, ImmutableMap<IProperty<?>, Comparable<?>> properties,
                    ImmutableMap<IUnlistedProperty<?>, Optional<?>> unlisted) {
                if (unlisted != null && Optional.empty().equals(unlisted.get(COUNT))) asked.incrementAndGet();
                return new Mods(owner, properties, unlisted);
            }
        };
        assertEquals(2, asked.get());
        assertTrue(container.getBaseState() instanceof Mods);
        assertSame(container.getBaseState(), StatesBridge1122.canonical(container.getBaseState()));
        assertFalse(ExtendedBlockState.mcc$isSafeToCache(container.getBaseState()));
        assertFalse(new ExtendedBlockState(block, new IProperty<?>[] {LIT}, new IUnlistedProperty<?>[0]).getBaseState() instanceof IExtendedBlockState);
    }

    private static final class Mods extends ExtendedBlockState.ExtendedStateImplementation {
        Mods(Block block, ImmutableMap<IProperty<?>, Comparable<?>> properties, ImmutableMap<IUnlistedProperty<?>, Optional<?>> unlisted) {
            super(block, properties, unlisted, null, null);
        }
    }
}
