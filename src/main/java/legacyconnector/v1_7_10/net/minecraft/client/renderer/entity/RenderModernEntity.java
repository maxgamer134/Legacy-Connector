package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * What {@link RenderManager} answers for an entity no legacy renderer is registered for (1.7.10 mapped every vanilla entity to
 * its renderer, and Entity itself to a fallback, so lookups never failed): the modern entity behind the legacy one, drawn by
 * the modern renderer in the current legacy pose (a vanilla entity without one, made without a world, through one made for drawing). Mods draw entities this way inside their own renderers.
 */
public class RenderModernEntity extends Render {
    public static final RenderModernEntity INSTANCE = new RenderModernEntity();
    private static final java.util.Set<net.minecraft.world.entity.EntityType<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Draws with the game's renderers; a unit test has none. */
    interface Games {
        void draw(net.minecraft.world.entity.Entity modern, double x, double y, double z, float yaw, float partialTicks, com.mojang.blaze3d.vertex.PoseStack pose);

        /** The entity to draw one without a world with, or null. */
        default net.minecraft.world.entity.Entity standIn(Entity legacy) {
            return org.kylebeep.legacyconnector.v1_7_10.client.DrawOnly1710.of(legacy);
        }
    }

    static Games games = (modern, x, y, z, yaw, partialTicks, pose) ->
            Minecraft.getInstance().getEntityRenderDispatcher().render(modern, x, y, z, yaw, partialTicks, pose, RenderContext.buffers(), RenderContext.light());

    /**
     * How much lower than asked the game has to draw it. One that is in the world is drawn where the game has it: its old height less today's. One that was
     * only made to be drawn has to look as in 1.7.10 at the height asked for, whatever its old position meant: see {@link #lower}.
     */
    static double above(Entity entity) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) return 0.0D;
        return entity.mcc$entity != null && entity.mcc$entity.isAddedToLevel() ? entity.mcc$yShift() : lower(entity);
    }

    /**
     * How much higher today's renderer draws the same thing than 1.7.10's, both asked for the same height (read in the two games' renderers and models):
     * lit TNT and falling blocks were drawn around their middle and are drawn from their bottom; boats and carts are moved up three eighths, an experience
     * orb a tenth; the box of a lead's knot begins an eighth higher. All others, the end crystal among them, begin at the same height.
     */
    private static double lower(Entity entity) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed
                || entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock) return 0.5D;
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat
                || entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart) return 0.375D;
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb) return 0.1D;
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLeashKnot) return 0.125D;
        return 0.0D;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        var pose = RenderContext.pose();
        var modern = entity == null ? null : entity.mcc$entity;
        // a vanilla entity made without a world, only to be drawn: 1.7.10's renderers read its fields and needed no world
        if (pose != null && entity != null && modern == null) {
            modern = games.standIn(entity);
            if (modern == null) {
                Render projectile = RenderManager.mcc$projectileRenderer(entity.getClass());
                if (projectile != null) projectile.doRender(entity, x, y, z, yaw, partialTicks);
                return;
            }
            var offset = org.kylebeep.legacyconnector.v1_7_10.client.DrawOnly1710.offset(entity);
            x += offset.x;
            y += offset.y;
            z += offset.z;
        }
        // a hosted legacy entity is drawn by its own legacy renderer or not at all (drawing the host would come back here)
        if (pose == null || modern == null || modern instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return;
        y -= above(entity);
        yaw = entity.mcc$gamesYaw(yaw);
        try {
            games.draw(modern, x, y, z, yaw, partialTicks, pose);
        } catch (RuntimeException e) {
            // an entity a mod built only for drawing may lack what its modern renderer reads; draw nothing, as before (logged once per type)
            if (FAILED.add(modern.getType())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("The modern renderer of {} failed for a legacy-drawn entity; it is not drawn: {}", modern.getType(), e.toString());
            }
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }
}
