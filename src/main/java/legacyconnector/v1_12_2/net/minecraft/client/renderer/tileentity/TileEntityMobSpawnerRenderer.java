package legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity;

import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2's renderer of the mob spawner: the spawner's mob, small and spinning in the cage. Vanilla bound it to {@link TileEntityMobSpawner},
 * so a mod's spawner block that makes that tile entity (or a subclass) showed its mob too. Drawn as the game draws its own spawner, from the
 * tile's game spawner, which makes the display entity only when it is drawn: without this renderer the cage stayed empty and the client spawner
 * also showed no flames (its particles need that entity).
 */
public class TileEntityMobSpawnerRenderer extends TileEntitySpecialRenderer<TileEntityMobSpawner> {
    @Override
    public void render(TileEntityMobSpawner te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if (te == null || te.getWorld() == null || te.getPos() == null) return;
        mcc$render(te.getSpawnerBaseLogic(), te.getWorld(), te.getPos(), x, y, z, partialTicks);
    }

    /** The mob alone, at the bottom centre of the block the caller has moved to (mods draw the spawner in a cart or an item with it). */
    public static void renderMob(MobSpawnerBaseLogic logic, double x, double y, double z, float partialTicks) {
        if (logic == null || logic.getSpawnerWorld() == null || logic.getSpawnerPosition() == null) return;
        mcc$render(logic, logic.getSpawnerWorld(), logic.getSpawnerPosition(), -0.5D, 0.0D, -0.5D, partialTicks);
    }

    private static void mcc$render(MobSpawnerBaseLogic logic, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos p, double x, double y, double z, float partialTicks) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null) return;
        var level = world.mcc$level();
        var spawner = logic.mcc$modern();
        var entity = spawner.getOrCreateDisplayEntity(level, new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ()));
        if (entity == null) return;
        RenderContext.push();
        try {
            RenderContext.translate(x, y, z);
            net.minecraft.client.renderer.blockentity.SpawnerRenderer.renderEntityInSpawner(partialTicks, pose, buffers, RenderContext.light(), entity,
                    net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher(), spawner.getOSpin(), spawner.getSpin());
        } finally {
            RenderContext.pop();
        }
    }
}
