package org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged.client;

import net.minecraft.client.renderer.block.BlockModelShaper;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged.FluidloggableBlock1122;
import org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged.FluidloggedBridge1122;

/**
 * Client: a waterlogged state of a hosted fluidloggable block draws the model of its dry state. The 1.12.2 model code (actual-state, custom
 * render type and loader models) puts its models at the metadata states, which are the dry ones; the water itself is drawn by the modern
 * chunk renderer from the block's fluid state.
 */
public final class FluidloggableModels1122 {
    private FluidloggableModels1122() {}

    /** Runs after the 1.12.2 model wrapping (Client1122's ModifyBakingResult handler, normal priority). */
    public static void register() {
        FluidloggedBridge1122.install(); // the client copies of the water doors hold (HeldFluids1122) need their receiver before a world loads
        net.neoforged.fml.ModList.get().getModContainerById(org.kylebeep.legacyconnector.LegacyConnector.MOD_ID).ifPresent(container -> {
            var bus = container.getEventBus();
            if (bus != null) bus.addListener(EventPriority.LOWEST, ModelEvent.ModifyBakingResult.class, FluidloggableModels1122::onModifyBaking);
        });
    }

    private static void onModifyBaking(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (FluidloggableBlock1122 block : FluidloggedBridge1122.hosts()) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (!state.getValue(FluidloggableBlock1122.WATERLOGGED)) continue;
                BakedModel dry = models.get(BlockModelShaper.stateToModelLocation(state.setValue(FluidloggableBlock1122.WATERLOGGED, false)));
                if (dry != null) models.put(BlockModelShaper.stateToModelLocation(state), dry);
            }
        }
    }
}
