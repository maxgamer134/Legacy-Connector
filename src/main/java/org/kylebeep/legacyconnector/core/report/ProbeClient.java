package org.kylebeep.legacyconnector.core.report;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;

/** Client-only part of the probe (integrated server): the baked model and the entity renderer. Loaded only when the dist is the client. */
final class ProbeClient {
    private ProbeClient() {}

    static void block(StringBuilder b, BlockPos pos, BlockState state) {
        var mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(state);
        b.append("Baked model: ").append(ProbeText.classChain(model.getClass())).append('\n');
        var rand = net.minecraft.util.RandomSource.create(42L);
        int total = 0;
        StringBuilder per = new StringBuilder();
        var types = mc.level == null ? null : model.getRenderTypes(state, rand, ModelData.EMPTY);
        for (Direction d : Direction.values()) {
            int n = model.getQuads(state, d, rand, ModelData.EMPTY, null).size();
            total += n;
            per.append(d.getName().charAt(0)).append('=').append(n).append(' ');
        }
        int unculled = model.getQuads(state, null, rand, ModelData.EMPTY, null).size();
        total += unculled;
        b.append("Quads: ").append(total).append(" (").append(per).append("unculled=").append(unculled).append(")\n");
        b.append("Render types: ").append(types == null ? "n/a" : types.toString()).append(", particle sprite ").append(model.getParticleIcon(ModelData.EMPTY).contents().name()).append('\n');
        if (total == 0) b.append("  THE MODEL HAS NO QUADS: the block draws nothing (unless a tile entity renderer draws it)\n");
    }

    static void entity(StringBuilder b, Entity e) {
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
        b.append("Entity renderer: ").append(ProbeText.classChain(renderer.getClass())).append('\n');
    }
}
