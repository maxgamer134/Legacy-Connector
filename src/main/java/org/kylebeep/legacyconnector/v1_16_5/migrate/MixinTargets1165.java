package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.DeltaFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.HugeMushroomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SpringConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.joml.Matrix4f;

/**
 * Old arguments of 1.16.5 mixin targets whose signature 1.17+ changed, rebuilt from the 1.21.1 ones ({@code M} rows of forward/1.20.1/mixin-targets.tsv,
 * group "1.16.5 mixin round 3"): the wrapper the target proof gives the mod's {@code @Inject} handler calls these with a new parameter.
 *
 * <p>1.16 {@code Feature.place(ISeedReader, ChunkGenerator, Random, BlockPos, config)} is {@code place(FeaturePlaceContext)} since 1.17: the context
 * answers each old argument. A lake's 1.16 {@code BlockStateFeatureConfig} named the one fluid; 1.18 made it a pair of state providers, so the handler sees
 * the fluid the provider gives at the lake's origin.</p>
 */
public final class MixinTargets1165 {
    private MixinTargets1165() {}

    /** The place of a level and a place, which {@code CloneCommands.clone} takes since 1.19.4. */
    public static BlockPos clonePosition(Object place) {
        return ((net.minecraft.server.commands.CloneCommands.DimensionAndPosition) place).position();
    }

    public static WorldGenLevel level(FeaturePlaceContext<?> ctx) {
        return ctx.level();
    }

    public static ChunkGenerator generator(FeaturePlaceContext<?> ctx) {
        return ctx.chunkGenerator();
    }

    public static RandomSource random(FeaturePlaceContext<?> ctx) {
        return ctx.random();
    }

    public static BlockPos origin(FeaturePlaceContext<?> ctx) {
        return ctx.origin();
    }

    /** The lake's fluid as 1.16's single-state configuration. */
    public static BlockStateConfiguration lakeConfig(FeaturePlaceContext<?> ctx) {
        FeatureConfiguration config = ctx.config();
        if (config instanceof BlockStateConfiguration state) return state;
        if (config instanceof LakeFeature.Configuration lake) return new BlockStateConfiguration(lake.fluid().getState(ctx.random(), ctx.origin()));
        return new BlockStateConfiguration(Blocks.WATER.defaultBlockState());
    }

    public static DeltaFeatureConfiguration deltaConfig(FeaturePlaceContext<?> ctx) {
        return (DeltaFeatureConfiguration) ctx.config();
    }

    public static SpringConfiguration springConfig(FeaturePlaceContext<?> ctx) {
        return (SpringConfiguration) ctx.config();
    }

    public static TreeConfiguration treeConfig(FeaturePlaceContext<?> ctx) {
        return (TreeConfiguration) ctx.config();
    }

    public static NoneFeatureConfiguration noneConfig(FeaturePlaceContext<?> ctx) {
        return NoneFeatureConfiguration.INSTANCE;
    }

    public static HugeMushroomFeatureConfiguration mushroomConfig(FeaturePlaceContext<?> ctx) {
        return (HugeMushroomFeatureConfiguration) ctx.config();
    }

    /**
     * 1.16 {@code renderSky(MatrixStack, float)} and {@code renderChunkLayer}: the stack carried the camera's view rotation, which 1.21.1 passes as the
     * frustum (model-view) matrix. From the entities to the weather RenderSystem's model view holds it too (the translucent terrain layers are drawn there),
     * and the pose must not add it a second time: a beam drawn after such a layer hung in the air beside its emitter ({@link org.kylebeep.legacyconnector.v1_20_1.migrate.LevelPose1201}).
     */
    public static PoseStack viewPose(Matrix4f view) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LevelPose1201.pose(view);
    }

    /**
     * The pose stack of 1.16 {@code renderChunkLayer(type, pose, x, y, z)} for a handler that runs at its end (1.21.1's {@code renderSectionLayer}), and the
     * texture bindings 1.16 left there. 1.16 ended the layer with {@code clearRenderState}, which left the layer's texture bound on unit 0 and the
     * lightmap on unit 2 (it only disabled the latter for the fixed pipeline), and mods that draw their own geometry after each layer with their own
     * shaders sample those units (instancing renderers). 1.21.1's {@code ShaderInstance.clear()} unbinds every sampler first, so the handler would
     * sample nothing: the layer's texture ({@code setShaderTexture(0)}, which the texture shard's clear keeps) and the lightmap are bound again, the
     * active unit left at 0 as 1.16's {@code turnOffLightLayer} left it. The lightmap's shader slot stays as it was: a handler may also sit right after
     * the layer's {@code setupRenderState}, and the layer is then drawn with that slot (PortalMod: every block was black).
     */
    public static PoseStack chunkLayerPose(Matrix4f view) {
        int atlas = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0);
        int slot = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(2);
        net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        int lightmap = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(2);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(2, slot);
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE2);
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(lightmap);
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(atlas);
        return viewPose(view);
    }

    /** 1.16 {@code LevelRenderer.levelEvent(player, type, pos, data)}: the player a client event leaves out; none for what the server sends. */
    public static net.minecraft.world.entity.player.Player noPlayer() {
        return null;
    }

    private static int frameId;

    /**
     * 1.16 {@code setupRender(ActiveRenderInfo, ClippingHelper, boolean, int frameId, boolean)}: {@code renderLevel} passed {@code frameId++}, a number that
     * only tells frames apart (1.18 dropped it with the chunk visibility pass that read it). Each call answers the next number, as each frame did.
     */
    public static int frameId() {
        return frameId++;
    }

    // ---- rendering targets (session mc1165-render, 2026-12-18)

    /** 1.16 GUI draws took the pose stack; 1.20 hands a GuiGraphics, whose pose is that stack ({@code LoadingOverlay.drawProgressBar}). */
    public static PoseStack poseOf(net.minecraft.client.gui.GuiGraphics graphics) {
        return graphics.pose();
    }

    // ---- questions, blocks and menus asked in another shape

    /** 1.16 {@code Camera.getFluidInCamera()}: the fluid of 1.17's kind of fog; powder snow was no fluid. Null (no answer yet) stays null. */
    public static Object fluidOfFog(Object fog, Object camera) {
        if (fog == null) return null;
        fogAsked = fog;
        return fluidAnswered = fluidAt(fog, camera);
    }

    /** What {@link #fluidOfFog} was last asked and answered (the render thread's): a hook that hands it back has changed nothing. */
    private static Object fogAsked, fluidAnswered;

    private static net.minecraft.world.level.material.FluidState fluidAt(Object fog, Object camera) {
        return camera instanceof net.minecraft.client.Camera c && c.isInitialized() ? fluidAt(fog, c.getEntity().level(), c.getBlockPosition(), c.getPosition().y)
                : fluidAt(fog, null, null, 0);
    }

    static net.minecraft.world.level.material.FluidState fluidAt(Object fog, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos at, double y) {
        // 1.21.1 tells no more than water or lava by their tags, and nothing of another fluid: 1.16.5 answered the very fluid the camera is in (its body,
        // from the block's surface down)
        if (level != null) {
            var fluid = level.getFluidState(at);
            if (!fluid.isEmpty() && y < at.getY() + fluid.getHeight(level, at)) return fluid;
        }
        return (fog == net.minecraft.world.level.material.FogType.WATER ? net.minecraft.world.level.material.Fluids.WATER
                : fog == net.minecraft.world.level.material.FogType.LAVA ? net.minecraft.world.level.material.Fluids.LAVA
                : net.minecraft.world.level.material.Fluids.EMPTY).defaultFluidState();
    }

    /** The kind of fog of the fluid a 1.16 hook answers; {@code original}: 1.21.1's own answer, if there is one. A fluid without the
     * water or lava tag is no fog in 1.21.1, unless that was 1.21.1's answer (powder snow, a native mod's); 1.16.5's narrower view in any fluid ({@code GameRenderer.getFov}) is lost for it. Of two such hooks the second
     * gets the level's fluid again, not the first one's answer: only the kind of fog travels between them. */
    public static Object fogOfFluid(Object fluid, Object original) {
        if (!(fluid instanceof net.minecraft.world.level.material.FluidState state)) return null;
        if (original != null && original == fogAsked && state == fluidAnswered) return original;
        return state.is(net.minecraft.tags.FluidTags.WATER) ? net.minecraft.world.level.material.FogType.WATER
                : state.is(net.minecraft.tags.FluidTags.LAVA) ? net.minecraft.world.level.material.FogType.LAVA
                : net.minecraft.world.level.material.FogType.NONE;
    }

    /** {@code Screen.renderDirtBackground(offset)}: how far the pattern was shifted; the game always passed 0. */
    public static int noOffset() {
        return 0;
    }

    /**
     * Whether the game up to 1.20.1 drew the dirt on this screen: {@code Screen.renderBackground} did without a level (over one it filled a gradient), and
     * the screens that called {@code renderDirtBackground} themselves did always (the classes of 1.16.5 to 1.20.1 that call it; 1.21.1's {@code PopupScreen} draws another
     * background).
     */
    public static boolean dirtDrawn(Object screen) {
        return net.minecraft.client.Minecraft.getInstance().level == null || dirtOverALevel(screen);
    }

    static boolean dirtOverALevel(Object screen) {
        return screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen || screen instanceof net.minecraft.client.gui.screens.GenericMessageScreen
                || screen instanceof net.minecraft.client.gui.screens.packs.PackSelectionScreen
                || screen instanceof net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen;
    }

    /** 1.16 asked {@code Feature.isDirt}, {@code Block.isExceptionForConnection} and {@code BlockEntityType.isValid} with the block; since 1.17 with its state. */
    public static net.minecraft.world.level.block.Block blockOf(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock();
    }

    /** 1.16 {@code CraftingMenu.slotChangedCraftingGrid(int containerId, ...)}: the id of the menu 1.17 hands over. */
    public static int menuId(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return menu.containerId;
    }

    /**
     * {@code LanguageManager.setSelected(language)} up to 1.19.3: the language of the code 1.19.4 passes; null for one the game does not have, and while the
     * game starts: NeoForge's manager selects the language in its own constructor, before the game holds the manager and before any language is read.
     */
    public static net.minecraft.client.resources.language.LanguageInfo languageOf(String code) {
        var client = net.minecraft.client.Minecraft.getInstance();
        var languages = client == null ? null : client.getLanguageManager();
        return languages == null ? null : languages.getLanguage(code);
    }

    /** 1.16 {@code TrunkPlacer.setDirtAt(level, pos)}: the level trees grow in, which 1.17 passes as a reader; null for a reader that cannot write. */
    public static net.minecraft.world.level.LevelSimulatedRW treeLevel(net.minecraft.world.level.LevelSimulatedReader level) {
        return level instanceof net.minecraft.world.level.LevelSimulatedRW writable ? writable : null;
    }

    /** {@code UpgradeRecipe.assemble(container)} up to 1.19.2: the smithing table's two slots, the item and what is added (1.20 put a template in front). */
    public static net.minecraft.world.Container smithingSlots(net.minecraft.world.item.crafting.SmithingRecipeInput input) {
        return new net.minecraft.world.SimpleContainer(input.base(), input.addition());
    }

    /** 1.16 {@code ScreenEffectRenderer.renderTex(Minecraft, sprite, pose)}: the client, which the caller no longer passes. */
    public static net.minecraft.client.Minecraft client() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    /**
     * {@code voidCancel=} of 1.16's {@code Entity.killed(level, victim)}: a handler that cancelled skipped only what the killer does with it (a zombie turning
     * the villager), and the victim still dropped its loot, which is 1.21.1's answer {@code true}.
     */
    public static void diesAsUsual(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (cir.isCancelled()) cir.setReturnValue(true);
    }

    /** 1.16 {@code ClientWorld.animateTick(..., boolean holdingBarrier, ...)}: since 1.17 the marker block held is passed (null: none). */
    public static boolean markerShown(net.minecraft.world.level.block.Block marker) {
        return marker != null;
    }

    /** 1.16 {@code ServerWorld(..., DimensionType, IChunkStatusListener, ChunkGenerator, ...)}: since 1.18 one {@code LevelStem} holds the type and generator. */
    public static net.minecraft.world.level.dimension.DimensionType stemType(net.minecraft.world.level.dimension.LevelStem stem) {
        return stem == null ? null : stem.type().value();
    }

    /** The generator of the 1.16 {@code ServerWorld} constructor, from the 1.18+ {@code LevelStem}. */
    public static ChunkGenerator stemGenerator(net.minecraft.world.level.dimension.LevelStem stem) {
        return stem == null ? null : stem.generator();
    }

    /** The stack 1.16's {@code MapItemSavedData.getUpdatePacket} was asked for, from the id 1.21.1 passes: a filled map of that id. */
    public static net.minecraft.world.item.ItemStack mapStack(net.minecraft.world.level.saveddata.maps.MapId id) {
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FILLED_MAP);
        stack.set(net.minecraft.core.component.DataComponents.MAP_ID, id);
        return stack;
    }

    public static net.minecraft.world.level.BlockGetter playerLevel(net.minecraft.world.entity.player.Player player) {
        return player.level();
    }

    public static net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager structuresOf(net.minecraft.server.level.ServerLevel level) {
        return level.getStructureManager();
    }

    // ---- the 1.16/1.17 MinecraftServer constructor, whose parts 1.18.2 gathered in a WorldStem and 1.19 in Services

    public static net.minecraft.core.RegistryAccess registriesOf(net.minecraft.server.WorldStem stem) {
        return stem.registries().compositeAccess();
    }

    public static net.minecraft.world.level.storage.WorldData worldDataOf(net.minecraft.server.WorldStem stem) {
        return stem.worldData();
    }

    public static ServerResources1165 resourcesOf(net.minecraft.server.WorldStem stem) {
        return ServerResources1165.current(stem.dataPackResources(), null);
    }

    public static com.mojang.authlib.minecraft.MinecraftSessionService sessionServiceOf(net.minecraft.server.Services services) {
        return services.sessionService();
    }

    public static com.mojang.authlib.GameProfileRepository profilesOf(net.minecraft.server.Services services) {
        return services.profileRepository();
    }

    public static net.minecraft.server.players.GameProfileCache profileCacheOf(net.minecraft.server.Services services) {
        return services.profileCache();
    }

    /** 1.16/1.17 {@code MinecraftServer.registryHolder}, the server's registries. */
    public static net.minecraft.core.RegistryAccess registryHolder(net.minecraft.server.MinecraftServer server) {
        return server.registryAccess();
    }
}
