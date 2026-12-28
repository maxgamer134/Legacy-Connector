package org.kylebeep.legacyconnector.v1_13_2.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * What 1.13.2 found at the viewpoint. {@code ActiveRenderInfo} answered it for an entity (its position between two ticks plus the camera's offset from it), and
 * Forge 25's {@code EntityViewRenderEvent} carried the answers for the entity the camera sits on; 1.14 left only the camera in the event.
 */
public final class Viewpoint1132 {
    private Viewpoint1132() {}

    /** {@code event.getEntity()}: the entity seen through. */
    public static Entity entity(ViewportEvent event) {
        return event.getCamera().entity();
    }

    /** {@code event.getBlockState()}. */
    public static BlockState blockState(ViewportEvent event) {
        return blockState(level(event), event.getCamera().position());
    }

    /** {@code event.getFluidState()}. */
    public static FluidState fluidState(ViewportEvent event) {
        return fluidState(level(event), event.getCamera().position());
    }

    /** {@code ActiveRenderInfo.getBlockStateAtEntityViewpoint(world, entity, partialTicks)}. */
    public static BlockState blockState(BlockGetter level, Entity entity, float partialTicks) {
        return blockState(level, view(entity, partialTicks));
    }

    /** {@code ActiveRenderInfo.getFluidStateAtEntityViewpoint(world, entity, partialTicks)}. */
    public static FluidState fluidState(BlockGetter level, Entity entity, float partialTicks) {
        return fluidState(level, view(entity, partialTicks));
    }

    static BlockState blockState(BlockGetter level, Vec3 view) {
        BlockPos at = BlockPos.containing(view);
        return level.getBlockState(aboveFluid(level.getFluidState(at), at, view) ? at.above() : at);
    }

    static FluidState fluidState(BlockGetter level, Vec3 view) {
        BlockPos at = BlockPos.containing(view);
        FluidState fluid = level.getFluidState(at);
        return aboveFluid(fluid, at, view) ? level.getFluidState(at.above()) : fluid;
    }

    /** A viewpoint over the surface of the fluid in its block counts as in the block above (1.13.2: the fluid's own height and a ninth). */
    private static boolean aboveFluid(FluidState fluid, BlockPos at, Vec3 view) {
        return !fluid.isEmpty() && view.y >= at.getY() + fluid.getOwnHeight() + 0.11111111F;
    }

    private static BlockGetter level(ViewportEvent event) {
        Entity entity = entity(event);
        return entity == null ? Minecraft.getInstance().level : entity.level();
    }

    private static Vec3 view(Entity entity, float partialTicks) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return camera.isInitialized() && camera.entity() == entity ? camera.position() : entity.getEyePosition(partialTicks);
    }
}
