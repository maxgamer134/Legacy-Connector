package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.DeltaTracker;

/**
 * Client helpers of {@code mixin-targets.tsv} ({@code rewrap} flags of client targets): kept out of {@link MixinTargetCompat}, which dedicated servers
 * load, because a helper that makes a client type would fail that class there.
 */
public final class MixinTargetClientCompat {
    private MixinTargetClientCompat() {}

    /** {@code Operation} of 1.20.1's {@code graphics.drawString(font, name, x, y, colour)} over {@code drawStringWithBackdrop}, which also takes the text's width. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Integer> nameDraw(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Integer> original, int width) {
        return args -> original.call(args[0], args[1], args[2], args[3], args[4], width, args[5]);
    }

    /** {@code Operation} of 1.20.1's {@code player.getSkinTextureLocation()} over the wrapped {@code player.getSkin()}. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.resources.Identifier> skinTexture(
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.world.entity.player.PlayerSkin> original) {
        return args -> original.call(args).body().texturePath();
    }

    /** The skin of {@code player} with the texture a hook of {@code getSkinTextureLocation()} answered. */
    public static net.minecraft.world.entity.player.PlayerSkin skinWith(net.minecraft.resources.Identifier texture,
            net.minecraft.client.player.AbstractClientPlayer player) {
        net.minecraft.world.entity.player.PlayerSkin s = player.getSkin();
        return texture == null || texture.equals(s.body().texturePath()) ? s
                : new net.minecraft.world.entity.player.PlayerSkin(texture, s.textureUrl(), s.capeTexture(), s.elytraTexture(), s.model(), s.secure());
    }

    /**
     * {@code Y} row of {@code MouseHandler.onScroll}: 1.20.1 worked with one amount, the vertical one, or on macOS the horizontal one when there is no vertical
     * (Forge 1.20.1-47.4.0, offsets 14-32); 1.21.1 keeps both.
     */
    public static double scroll(double horizontal, double vertical) {
        return net.minecraft.client.Minecraft.ON_OSX && vertical == 0.0D ? horizontal : vertical;
    }

    /**
     * The tracker carrying a partial tick a mixin replaced ({@code rewrap} rows): 1.16-1.20 passed the frame's partial tick as one {@code float} that
     * every later use got, 1.21.1 passes the tracker on. The tracker itself while the value is unchanged; otherwise one whose partial tick is the
     * replaced value (either kind, as the old parameter was the only one) and whose tick deltas are the frame's (old screens got the delta, not the
     * partial tick).
     */
    public static DeltaTracker withPartialTick(DeltaTracker tracker, float partialTick) {
        if (Float.floatToIntBits(partialTick) == Float.floatToIntBits(MixinTargetCompat.partialTick(tracker))) return tracker;
        return new DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return tracker.getGameTimeDeltaTicks();
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean runsNormally) {
                return partialTick;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return tracker.getRealtimeDeltaTicks();
            }
        };
    }

    /**
     * 1.16-1.20 {@code LevelRenderer.renderLevel} took the camera's rotation as a {@code PoseStack} (built by {@code GameRenderer.renderLevel}); 1.21.1
     * passes it as a matrix ({@code frustumMatrix}), which every use of the old stack (model view, culling, section layers) takes now. A stack holding
     * that matrix is read; a replaced stack's pose goes back into the matrix ({@code rewrap}). From the entities to the weather RenderSystem holds the
     * rotation already ({@link LevelPose1201}): a hook there gets a stack without it, or what it draws would be turned twice.
     */
    public static com.mojang.blaze3d.vertex.PoseStack cameraPose(org.joml.Matrix4f frustumMatrix) {
        return LevelPose1201.pose(frustumMatrix);
    }

    public static org.joml.Matrix4f withCameraPose(org.joml.Matrix4f frustumMatrix, com.mojang.blaze3d.vertex.PoseStack replaced) {
        return replaced == null ? frustumMatrix : LevelPose1201.withPose(frustumMatrix, replaced.last().pose(), com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
    }

    /** 1.20.1 {@code ClientLevel.addPlayer(id, player)} is 1.21.1's {@code addEntity(entity)} for a player: its handlers run for players only. */
    public static boolean isClientPlayer(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.client.player.AbstractClientPlayer;
    }

    public static net.minecraft.client.player.AbstractClientPlayer clientPlayerOf(net.minecraft.world.entity.Entity entity) {
        return (net.minecraft.client.player.AbstractClientPlayer) entity;
    }

    /**
     * {@code this=} helper of the C rows that moved 1.19.2 {@code ItemRenderer}'s GUI item methods to {@code GuiGraphics}: a handler that took the mixin
     * for the item renderer gets the game's, and the graphics object becomes the one its 1.19.2 item calls draw with ({@code Gui1192.pose}).
     */
    /**
     * {@code this=} helper of the C row that moved Forge 1.19.2 {@code Screen.renderTooltipInternal} to {@code GuiGraphics}: a handler that took the mixin
     * for the screen gets the screen being drawn (1.19.2 drew a screen's tooltip from its own render; null outside a screen, as no screen drew then).
     */
    public static net.minecraft.client.gui.screens.Screen screenOf(Object graphics) {
        return net.minecraft.client.Minecraft.getInstance().screen;
    }

    /** The game's {@code Gui}, for a hook whose old call was made on it ({@code gui.blit}); {@code graphics}: what 1.21.1 makes the call on. */
    public static net.minecraft.client.gui.Gui gui(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        return net.minecraft.client.Minecraft.getInstance().gui;
    }

    /** The two matrices 1.20.4 and older passed where 1.21.1 passes the pose. */
    public static org.joml.Matrix4f poseMatrix(com.mojang.blaze3d.vertex.PoseStack.Pose pose) {
        return pose.pose();
    }

    public static org.joml.Matrix3f poseNormal(com.mojang.blaze3d.vertex.PoseStack.Pose pose) {
        return pose.normal();
    }

    /** The open screen, for a hook whose method took the screen to return to. */
    public static net.minecraft.client.gui.screens.Screen openScreen() {
        return net.minecraft.client.Minecraft.getInstance().screen;
    }

    public static net.minecraft.client.renderer.texture.TextureManager textureManager() {
        return net.minecraft.client.Minecraft.getInstance().getTextureManager();
    }

    /** A profiler for a hook that runs on a worker thread now (the game's own belongs to the render thread). */
    public static net.minecraft.util.profiling.ProfilerFiller profiler() {
        return net.minecraft.util.profiling.InactiveProfiler.INSTANCE;
    }

    /** {@code Screen.font} for a screen's hook that runs in {@code GuiGraphics} now. */
    public static net.minecraft.client.gui.Font screenFont(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        return net.minecraft.client.Minecraft.getInstance().font;
    }

    /** Forge's {@code Screen.tooltipFont}: null, the value it had unless the caller named a font (its readers fall back to the item's or the screen's font). */
    public static net.minecraft.client.gui.Font tooltipFont(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        return null;
    }

    public static net.minecraft.client.renderer.entity.ItemRenderer itemRendererOf(Object graphics) {
        if (graphics instanceof net.minecraft.client.gui.GuiGraphicsExtractor g) org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(g);
        return net.minecraft.client.Minecraft.getInstance().getItemRenderer();
    }

    /**
     * 1.19.2 {@code ItemRenderer.renderGuiItem(stack, x, y, model)} took the item's model; 1.21.1 {@code GuiGraphics.renderItem} looks it up itself from
     * its entity, level and seed. The handler gets the model for the client player and level, which differs only for items whose model overrides read
     * the holder.
     */
    public static legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel guiModelOf(net.minecraft.world.item.ItemStack stack) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
    }

    /**
     * The {@code PoseStack} parameter of a 1.19.2 screen method that 1.20 moved to {@code GuiGraphics} (argmap token {@code @this}): the graphics
     * object's stack, which also becomes the one the handler's 1.19.2 drawing calls draw with ({@code Gui1192.pose}).
     */
    public static com.mojang.blaze3d.vertex.PoseStack graphicsPose(Object graphics) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose((net.minecraft.client.gui.GuiGraphicsExtractor) graphics);
    }

    /**
     * {@code this=} helper of the C row that moved 1.16 {@code ClientWorld.onEntityRemoved} to {@code ClientLevel$EntityCallbacks.onTrackingEnd}: a handler
     * that took the mixin for the level gets the client level (the callbacks only run for the level the client plays in).
     */
    public static net.minecraft.client.multiplayer.ClientLevel clientLevelOf(Object callbacks) {
        return net.minecraft.client.Minecraft.getInstance().level;
    }

    /**
     * 1.16-1.19.2 {@code BlockModel.bake} took the bakery; 1.21.1's takes a baker. The game's bakers are the bakery's own ({@code ModelBakerImpl}); for
     * another one the bakery of the last model load.
     */
    public static net.minecraft.client.resources.model.ModelBakery bakeryOf(legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker baker) {
        if (baker instanceof org.kylebeep.legacyconnector.mixin.ModelBakerImplAccessor a) return a.legacyconnector$getBakery();
        return legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery.instance().bakery();
    }

    /** 1.16-1.20.1 {@code BlockModel.bake}'s model location (1.20.2 dropped it): the model's own name, null when it is none. */
    public static net.minecraft.resources.Identifier modelNameOf(net.minecraft.client.renderer.block.model.BlockModel model) {
        return model == null || model.name == null ? null : net.minecraft.resources.Identifier.tryParse(model.name);
    }

    /** 1.19.2 {@code Minecraft.doWorldLoad} took the world's folder name beside its storage access. */
    public static String levelIdOf(net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        return access.getLevelId();
    }

    /** The level 1.18.2's {@code MultiPlayerGameMode.useItemOn} took beside its player. */
    public static net.minecraft.client.multiplayer.ClientLevel levelOf(net.minecraft.client.player.LocalPlayer player) {
        return player.clientLevel;
    }

    /** The client's level as 1.16's {@code state.isAir(level, pos)} took it. */
    public static net.minecraft.world.level.BlockGetter clientBlocks() {
        return net.minecraft.client.Minecraft.getInstance().level;
    }

    /**
     * A redirect of the {@code options.renderDistance} read where 1.21.1 asks {@code getEffectiveRenderDistance()}: a handler that answers the option
     * means the usual distance (compared with another one, every frame would rebuild all chunks); any other answer is its own.
     */
    public static int effectiveDistance(int answer, net.minecraft.client.Options options) {
        return answer == options.renderDistance().get() ? options.getEffectiveRenderDistance() : answer;
    }

    /** 1.20.1's {@code gameRenderer.render(partialTick, nanoTime, renderLevel)} as 1.21.1's call. */
    public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> gameRender(com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, DeltaTracker tracker) {
        return args -> original.call(args[0], withPartialTick(tracker, (Float) args[1]), args[3]);
    }

    /** The first argument of 1.16's {@code PlayerRenderer} constructor, out of the context 1.17 passes. */
    public static net.minecraft.client.renderer.entity.EntityRenderDispatcher renderDispatcher(net.minecraft.client.renderer.entity.EntityRendererProvider.Context context) {
        return context.getEntityRenderDispatcher();
    }
}
