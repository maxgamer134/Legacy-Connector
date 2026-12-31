package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Draw1144;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ReloadListeners1201;

/** Client-only half of {@link World1132}. */
public final class ClientWorld1132 {
    private ClientWorld1132() {}

    static void addEntity(Level level, Entity entity) {
        if (level instanceof ClientLevel client) client.addEntity(entity);
    }

    static Iterable<Entity> entities(Level level) {
        return level instanceof ClientLevel client ? client.entitiesForRendering() : java.util.List.of();
    }

    /** {@code blockColors.getColor(state, world, pos, tintIndex)}: every level the game hands out has the tint view 1.14 asks for. */
    public static int blockColor(BlockColors colors, BlockState state, LevelReader level, BlockPos pos, int tintIndex) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.ClientVanillaTints1201.blockColor(colors, state, level instanceof BlockAndTintGetter tints ? tints : null, pos, tintIndex);
    }

    /**
     * The reader a 1.13 block colour is asked with. A chunk is drawn from a view that is no level reader today; its tints are the level's own, so the
     * colour asks the level. An item's colour is asked without one, as in 1.13.
     */
    public static LevelReader reader(BlockAndTintGetter view) {
        if (view == null || view instanceof LevelReader) return (LevelReader) view;
        return net.minecraft.client.Minecraft.getInstance().level;
    }

    /** {@code resourceManager.addReloadListener(listener)}: 1.13 also ran the listener at once; before the first reload there is nothing to read yet. */
    public static void addReloadListener(ReloadableResourceManager manager, ResourceManagerReloadListener listener) {
        ReloadListeners1201.register(manager, listener);
        if (!manager.getNamespaces().isEmpty()) listener.onResourceManagerReload(manager);
    }

    /**
     * {@code RenderManager.viewerPosX}: the place the world was drawn from. {@code cacheActiveRenderInfo} set it to the view entity's interpolated feet, the
     * origin of the GL matrix (the eye height was in the matrix). So it goes with the matrix a mod draws under: the feet while {@code RenderWorldLastEvent}'s
     * handlers run, else the camera, at which today's matrix stands.
     */
    public static double viewerX(EntityRenderDispatcher dispatcher) {
        return Draw1144.cameraX();
    }

    public static double viewerY(EntityRenderDispatcher dispatcher) {
        return Draw1144.cameraY();
    }

    public static double viewerZ(EntityRenderDispatcher dispatcher) {
        return Draw1144.cameraZ();
    }

    /** {@code RenderManager.renderViewEntity}. */
    public static Entity viewer(EntityRenderDispatcher dispatcher) {
        return dispatcher.camera == null ? null : dispatcher.camera.getEntity();
    }

    /** {@code levelRenderer.drawSelectionBox(player, hit, pass, partialTicks)}. */
    public static void renderHitOutline(net.minecraft.client.renderer.LevelRenderer renderer, net.minecraft.world.entity.player.Player player,
                                        net.minecraft.world.phys.HitResult hit, int pass, float partialTicks) {
        org.kylebeep.legacyconnector.v1_14_4.migrate.ClientLeftovers1144.renderHitOutline(renderer, net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera(),
                hit, pass);
    }

    /** {@code GuiFurnace.playerInventory} and the brewing stand's: a container screen is always the local player's. */
    public static net.minecraft.world.entity.player.Inventory screenPlayerInventory(net.minecraft.client.gui.screens.inventory.FurnaceScreen screen) {
        return screenPlayerInventoryOf(screen);
    }

    public static net.minecraft.world.entity.player.Inventory screenPlayerInventory(net.minecraft.client.gui.screens.inventory.BrewingStandScreen screen) {
        return screenPlayerInventoryOf(screen);
    }

    private static net.minecraft.world.entity.player.Inventory screenPlayerInventoryOf(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        for (var slot : screen.getMenu().slots) {
            if (slot.container instanceof net.minecraft.world.entity.player.Inventory inventory) return inventory;
        }
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player == null ? null : player.getInventory();
    }

    /** {@code GuiFurnace.tileFurnace}, {@code GuiBrewingStand.tileBrewingStand}: the inventory the menu's first slot shows. */
    public static net.minecraft.world.Container screenContainer(net.minecraft.client.gui.screens.inventory.FurnaceScreen screen) {
        return screenContainerOf(screen);
    }

    public static net.minecraft.world.Container screenContainer(net.minecraft.client.gui.screens.inventory.BrewingStandScreen screen) {
        return screenContainerOf(screen);
    }

    private static net.minecraft.world.Container screenContainerOf(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        return screen.getMenu().getSlot(0).container;
    }

    /** {@code Particle.cameraViewDir}: where the viewer looks in this frame. */
    public static Vec3 viewDirection() {
        var game = net.minecraft.client.Minecraft.getInstance();
        Entity viewer = game.getCameraEntity();
        return viewer == null ? new Vec3(0, 0, 1) : viewer.getViewVector(game.getTimer().getGameTimeDeltaPartialTick(false));
    }

    /** A mod that draws its own particles writes the same direction before it draws; {@link #viewDirection()} answers it already. */
    public static void setViewDirection(Vec3 direction) {}
}
