package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelShapes;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.CapabilityAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IAnimationStateMachine;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties;
import net.minecraft.world.level.LevelAccessor;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** What Forge 1.12.2's renderer of animated blocks asks for and draws. */
class AnimationTESR1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindForgeCaps1122();
    }

    @AfterEach
    void forget() {
        AnimationTESR.blockRenderer = null;
    }

    private static class Animated extends Block {
        Animated() {
            super(Material.ROCK);
        }

        @Override
        public BlockStateContainer createBlockState() {
            return new ExtendedBlockState(this, new IProperty<?>[] {Properties.StaticProperty}, new IUnlistedProperty<?>[] {Properties.AnimationProperty});
        }
    }

    private static class Place extends World {
        final IBlockState state;
        long time;

        Place(IBlockState state) {
            super((LevelAccessor) null);
            this.state = state;
        }

        @Override public IBlockState getBlockState(BlockPos pos) { return state; }
        @Override public boolean isBlockLoaded(BlockPos pos) { return pos.equals(AT); }
        @Override public boolean isOutsideBuildHeight(BlockPos pos) { return false; }
        @Override public long getTotalWorldTime() { return time; }
    }

    private static final class Tile extends TileEntity {
        private final IAnimationStateMachine machine;

        Tile(World world, IAnimationStateMachine machine) {
            this.machine = machine;
            setWorld(world);
            setPos(AT);
        }

        @Override public boolean hasCapability(Capability<?> capability, EnumFacing side) { return capability == CapabilityAnimation.ANIMATION_CAPABILITY; }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> capability, EnumFacing side) { return (T) machine; }
    }

    private static final IModelState MOVED = part -> java.util.Optional.of(TRSRTransformation.identity());

    /** Answers one movement and one event, and keeps the times it was asked. */
    private static final class Machine implements IAnimationStateMachine {
        final List<Float> asked = new ArrayList<>();

        @Override public Pair<IModelState, Iterable<Event>> apply(float time) {
            asked.add(time);
            return Pair.of(MOVED, List.of(new Event("ding", 0.5F)));
        }
        @Override public void transition(String newState) {}
        @Override public String currentState() { return "on"; }
        @Override public void shouldHandleSpecialEvents(boolean value) {}
    }

    private final List<String> order = new ArrayList<>();
    private final List<IBlockState> models = new ArrayList<>(), drawn = new ArrayList<>();

    private AnimationTESR<Tile> renderer(World world) {
        AnimationTESR.blockRenderer = new BlockRendererDispatcher(new BlockModelShapes(null) {
            @Override public IBakedModel getModelForState(IBlockState state) {
                models.add(state);
                return null;
            }
        }, null) {
            @Override public BlockModelRenderer getBlockModelRenderer() {
                return new BlockModelRenderer(null) {
                    @Override public boolean renderModel(IBlockAccess w, IBakedModel m, IBlockState state, BlockPos pos, BufferBuilder buffer, boolean checkSides) {
                        order.add("draw");
                        assertEquals(AT, pos);
                        assertFalse(checkSides, "a side beside a solid block is drawn too");
                        drawn.add(state);
                        return true;
                    }
                };
            }
        };
        return new AnimationTESR<>() {
            @Override public World getWorld() { return world; }
            @Override public void handleEvents(Tile te, float time, Iterable<Event> events) {
                for (Event e : events) order.add(e.event());
            }
        };
    }

    @Test
    void theMovingStateIsDrawnWithTheMachinesAnswer() {
        var world = new Place(new Animated().getDefaultState().withProperty(Properties.StaticProperty, true));
        var machine = new Machine();
        renderer(world).renderTileEntityFast(new Tile(world, machine), 1, 2, 3, 0.5F, -1, 1, new BufferBuilder(256));
        assertEquals(List.of(0.025F), machine.asked);
        assertEquals(List.of("ding", "draw"), order, "the events come first");
        assertEquals(false, models.get(0).getValue(Properties.StaticProperty));
        assertEquals(false, drawn.get(0).getValue(Properties.StaticProperty));
        assertSame(MOVED, ((IExtendedBlockState) drawn.get(0)).getValue(Properties.AnimationProperty));
    }

    @Test
    void aBlockEntityWithoutAMachineIsLeftOut() {
        var world = new Place(new Animated().getDefaultState());
        renderer(world).renderTileEntityFast(new Tile(world, null), 1, 2, 3, 0, -1, 1, new BufferBuilder(256));
        assertEquals(List.of(), order);
    }

    @Test
    void aBlockWithoutTheAnimationIsLeftOut() {
        var world = new Place(new Block(Material.ROCK).getDefaultState());
        var machine = new Machine();
        renderer(world).renderTileEntityFast(new Tile(world, machine), 1, 2, 3, 0, -1, 1, new BufferBuilder(256));
        assertEquals(List.of(), order);
        assertEquals(List.of(), machine.asked);
    }

    @Test
    void theClockStartsAtAWorldsFirstQuestion() {
        var world = new Place(null);
        world.time = 1L << 40; // a float has steps of 131072 ticks here
        assertEquals(0.025F, Animation.getWorldTime(world, 0.5F));
        world.time += 30;
        assertEquals(1.5F, Animation.getWorldTime(world));
        var other = new Place(null);
        other.time = 5000;
        assertEquals(0, Animation.getWorldTime(other));
        assertEquals(0.5F, Animation.getWorldTime(null, 10));
    }
}
