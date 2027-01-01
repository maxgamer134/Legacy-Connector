package org.kylebeep.legacyconnector.compat.jade;

import java.util.function.Function;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.mcp.mobius.waila.utils.Constants;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;
import snownee.jade.api.BlockAccessor;

/** Waila drew its block decorators in {@code RenderWorldLastEvent}, whether or not its tooltip was on the screen. */
public final class LegacyDecorators1710 {
    private final Function<BlockHitResult, BlockAccessor> accessor;

    LegacyDecorators1710(Function<BlockHitResult, BlockAccessor> accessor) {
        this.accessor = accessor;
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        LegacyConnectorJadeClient.decorate(accessor.apply(hit));
    }
}
