package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.IEventHandler;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.CapabilityAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties;

/**
 * Forge 1.12.2's renderer of blocks with an animation state machine: draws the model of the block's {@code static=false} state, moved by the machine. The
 * chunk holds the part that stands still, {@code static=true}.
 */
public class AnimationTESR<T extends TileEntity> extends FastTESR<T> implements IEventHandler<T> {
    protected static BlockRendererDispatcher blockRenderer;

    public AnimationTESR() {
    }

    @Override
    public void renderTileEntityFast(T te, double x, double y, double z, float partialTick, int breakStage, float partial, BufferBuilder renderer) {
        if (!te.hasCapability(CapabilityAnimation.ANIMATION_CAPABILITY, null)) return;
        var machine = te.getCapability(CapabilityAnimation.ANIMATION_CAPABILITY, null);
        if (machine == null) return; // a mod may load it on one side only
        if (blockRenderer == null) blockRenderer = Minecraft.getMinecraft().getBlockRendererDispatcher();
        BlockPos pos = te.getPos();
        var world = MinecraftForgeClient.getRegionRenderCache(te.getWorld(), pos);
        IBlockState state = world.getBlockState(pos);
        if (state.getPropertyKeys().contains(Properties.StaticProperty)) state = state.withProperty(Properties.StaticProperty, false);
        if (!(state instanceof IExtendedBlockState extended) || !extended.getUnlistedNames().contains(Properties.AnimationProperty)) return;
        float time = Animation.getWorldTime(getWorld(), partialTick);
        var now = machine.apply(time);
        handleEvents(te, time, now.getRight());
        var model = blockRenderer.getBlockModelShapes().getModelForState(extended.getClean());
        extended = extended.withProperty(Properties.AnimationProperty, now.getLeft());
        renderer.setTranslation(x - pos.getX(), y - pos.getY(), z - pos.getZ());
        blockRenderer.getBlockModelRenderer().renderModel(world, model, extended, pos, renderer, false);
    }

    @Override
    public void handleEvents(T te, float time, Iterable<Event> pastEvents) {
    }
}
