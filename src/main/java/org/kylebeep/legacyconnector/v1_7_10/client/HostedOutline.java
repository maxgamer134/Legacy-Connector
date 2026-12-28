package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The outline of the targeted block, for hosted blocks of the translucent layer. Both games draw it before that layer. The old ones did so with
 * {@code glDepthMask(false)}; the game's line type writes depth, so the block's own faces were left out along the lines and what lies behind the block
 * showed through them: light lines instead of black ones around a block that is solid but in the translucent pass (#667).
 */
public final class HostedOutline {
    private HostedOutline() {}

    /** {@code hosted}: the blocks of one legacy version. Handlers that replace the outline come first. */
    public static void register(Predicate<Block> hosted) {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderHighlightEvent.Block e) -> draw(e, hosted));
    }

    /** The type of the outline of {@code state}. */
    public static RenderType type(BlockState state) {
        return type(translucent(state));
    }

    static RenderType type(boolean translucent) {
        return translucent ? LegacyRenderTypes.lines(true, 0.0F, false, false) : net.minecraft.client.renderer.rendertype.RenderTypes.lines();
    }

    private static boolean translucent(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state)
                .getRenderTypes(state, RandomSource.create(42L), net.neoforged.neoforge.model.data.ModelData.EMPTY).contains(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent());
    }

    private static void draw(RenderHighlightEvent.Block e, Predicate<Block> hosted) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var pos = e.getTarget().getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!hosted.test(state.getBlock()) || !translucent(state)) return;
        var cam = e.getCamera().position();
        float x = (float) (pos.getX() - cam.x), y = (float) (pos.getY() - cam.y), z = (float) (pos.getZ() - cam.z);
        var pose = e.getPoseStack().last();
        var lines = e.getMultiBufferSource().getBuffer(type(true));
        // as LevelRenderer.renderHitOutline
        state.getShape(level, pos, CollisionContext.of(e.getCamera().entity())).forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            float dx = (float) (x2 - x1), dy = (float) (y2 - y1), dz = (float) (z2 - z1);
            float length = net.minecraft.util.Mth.sqrt(dx * dx + dy * dy + dz * dz);
            lines.addVertex(pose, (float) x1 + x, (float) y1 + y, (float) z1 + z).setColor(0.0F, 0.0F, 0.0F, 0.4F)
                    .setNormal(pose, dx / length, dy / length, dz / length);
            lines.addVertex(pose, (float) x2 + x, (float) y2 + y, (float) z2 + z).setColor(0.0F, 0.0F, 0.0F, 0.4F)
                    .setNormal(pose, dx / length, dy / length, dz / length);
        });
        e.setCanceled(true);
    }
}
