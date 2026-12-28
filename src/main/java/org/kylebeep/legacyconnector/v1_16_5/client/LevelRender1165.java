package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemModelShaper;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride;
import net.minecraft.client.renderer.culling.Frustum;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemProperties;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.model.data.ModelData;
import org.joml.Vector4f;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRecordItem;

/**
 * 1.16 members of the level, block and item renderers that 1.17 to 1.21 reshaped (round 10, session mc1165-render, the level part). Each answers what
 * the 1.16 member did, through the 1.21.1 member that replaced it; the call rows are in {@code forward/1.16.5/mc-calls.tsv} ("rendering round 10 level").
 */
public final class LevelRender1165 {
    private LevelRender1165() {}

    // ---- blocks and fluids drawn with 1.16 arguments (a java.util.Random, a boolean answer)

    /** 1.16 {@code BlockModelRenderer.renderModelFlat(..., rand, seed, overlay)} (Mojang: {@code tesselateWithoutAO}): flat lighting; 1.16 answered whether it drew. */
    public static boolean tesselateWithoutAO(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack pose, VertexConsumer consumer, boolean checkSides, Random random, long seed, int overlay) {
        renderer.tesselateWithoutAO(level, model, state, pos, pose, consumer, checkSides, RandomSource.create(seed), seed, overlay, ModelData.EMPTY, null);
        return true;
    }

    /** 1.16 {@code FluidBlockRenderer.render(level, pos, consumer, fluid)} (Mojang: {@code LiquidBlockRenderer.tesselate}): 1.19 added the block state. */
    public static boolean tesselateLiquid(LiquidBlockRenderer renderer, BlockAndTintGetter level, BlockPos pos, VertexConsumer consumer, FluidState fluid) {
        renderer.tesselate(level, pos, consumer, level.getBlockState(pos), fluid);
        return true;
    }

    // ---- the game renderer's frame members

    /** 1.16 {@code GameRenderer.getProjectionMatrix(camera, partialTicks, useFovSetting)}: the perspective of the field of view 1.21.1 asks first. */
    public static org.joml.Matrix4f getProjectionMatrix(GameRenderer renderer, Camera camera, float partialTicks, boolean useFovSetting) {
        return renderer.getProjectionMatrix(renderer.getFov(camera, partialTicks, useFovSetting));
    }

    /**
     * 1.16 {@code GameRenderer.render(partialTicks, nanoTime, renderLevel)}: a frame drawn with that partial tick (the nano time bounded 1.16's chunk
     * updates; 1.21.1's frame has no such argument).
     */
    public static void render(GameRenderer renderer, float partialTicks, long nanoTime, boolean renderLevel) {
        renderer.render(deltaTracker(partialTicks), renderLevel);
    }

    /** 1.16 {@code GameRenderer.renderLevel(partialTicks, finishTimeNano, matrixStack)}: 1.21.1 builds the level's pose itself (1.16 passed a fresh one). */
    public static void renderLevel(GameRenderer renderer, float partialTicks, long finishTimeNano, PoseStack pose) {
        org.kylebeep.legacyconnector.client.NestedLevelRender.wholeFrame(renderer, deltaTracker(partialTicks));
    }

    /**
     * 1.15 to 1.20.1 {@code LevelRenderer.renderLevel(pose, partialTicks, finishTimeNano, blockOutline, camera, gameRenderer, lightTexture, projection)}
     * called by a mod with a camera of its own (portals, mirrors), mostly inside the frame's own level render:
     * {@link org.kylebeep.legacyconnector.client.NestedLevelRender}.
     */
    public static void renderLevel(LevelRenderer renderer, PoseStack pose, float partialTicks, long finishTimeNano, boolean blockOutline, Camera camera,
            GameRenderer game, legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture light, org.joml.Matrix4f projection) {
        org.kylebeep.legacyconnector.client.NestedLevelRender.render(renderer, pose.last().pose(), deltaTracker(partialTicks), blockOutline, camera, game,
                light, projection);
    }

    /** 1.13 and 1.14 {@code GameRenderer.renderLevel(partialTicks, finishTimeNano)}: the level seen by the game's camera, before 1.15 added a pose. */
    public static void renderLevel(GameRenderer renderer, float partialTicks, long finishTimeNano) {
        org.kylebeep.legacyconnector.client.NestedLevelRender.wholeFrame(renderer, deltaTracker(partialTicks));
    }

    /** The game's own frame timer, answering the given partial tick (what 1.16 handed through the frame as a float). */
    static net.minecraft.client.DeltaTracker deltaTracker(float partialTicks) {
        net.minecraft.client.DeltaTracker game = Minecraft.getInstance().getDeltaTracker();
        return new net.minecraft.client.DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return game.getGameTimeDeltaTicks();
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean runsNormally) {
                return partialTicks;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return game.getRealtimeDeltaTicks();
            }
        };
    }

    /**
     * 1.16 {@code WorldRenderer.renderSky(matrixStack, partialTicks)}: the sky with the stack's pose as the view, the current projection and the main
     * camera, fogged as the game's own level pass sets it up.
     */
    public static void renderSky(LevelRenderer renderer, PoseStack pose, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 at = camera.position();
        boolean foggy = mc.level != null && (mc.level.effects().isFoggyAt(net.minecraft.util.Mth.floor(at.x), net.minecraft.util.Mth.floor(at.y))
                || mc.gui.getBossOverlay().shouldCreateWorldFog());
        float distance = mc.gameRenderer.getRenderDistance();
        renderer.renderSky(pose.last().pose(), com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix(), partialTicks, camera, foggy,
                () -> net.minecraft.client.renderer.fog.FogRenderer.setupFog(camera, net.minecraft.client.renderer.fog.FogRenderer.FogMode.FOG_SKY, distance, foggy,
                        partialTicks));
    }

    /** The entity render dispatcher 1.17 gave the level renderer's constructor (the game's). */
    public static net.minecraft.client.renderer.entity.EntityRenderDispatcher entityRenderDispatcher() {
        return Minecraft.getInstance().getEntityRenderDispatcher();
    }

    /** The block entity render dispatcher 1.17 gave the level renderer's constructor (the game's). */
    public static net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher blockEntityRenderDispatcher() {
        return Minecraft.getInstance().getBlockEntityRenderDispatcher();
    }

    // ---- block entity renderers registered as instances

    /**
     * Forge 36 {@code TileEntityRendererDispatcher.setSpecialRendererInternal(type, renderer)}: the renderer draws the type from now on. 1.21.1 builds
     * its renderers from providers on every resource reload, so the instance becomes the type's provider, and the dispatcher's current set (if built)
     * takes it at once.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setSpecialRendererInternal(net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher,
            net.minecraft.world.level.block.entity.BlockEntityType<?> type, net.minecraft.client.renderer.blockentity.BlockEntityRenderer<?> renderer) {
        legacyconnector.v1_20_1.ForgeApiTailClient1201.registerBlockEntityProvider((net.minecraft.world.level.block.entity.BlockEntityType) type,
                context -> (net.minecraft.client.renderer.blockentity.BlockEntityRenderer) renderer);
        if (dispatcher != null && dispatcher.renderers != null && !dispatcher.renderers.isEmpty()) {
            Map<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.client.renderer.blockentity.BlockEntityRenderer<?>> now =
                    new java.util.HashMap<>(dispatcher.renderers);
            now.put(type, renderer);
            dispatcher.renderers = now;
            org.kylebeep.legacyconnector.client.LiveRenderers.changed(type);
        }
    }

    // ---- record music (1.16 playingRecords and playRecord; 1.21 plays jukebox songs)

    /**
     * Forge 36 {@code WorldRenderer.playRecord(sound, pos, disc)}: stops what plays at the position, then plays the sound as a record there, shows the
     * disc's "now playing" line and tells nearby entities (parrots dance), as 1.16 did. A null sound only stops.
     */
    public static void playRecord(LevelRenderer renderer, SoundEvent sound, BlockPos pos, LegacyRecordItem disc) {
        Minecraft mc = Minecraft.getInstance();
        renderer.stopJukeboxSongAndNotifyNearby(pos);
        if (sound == null) return;
        Component description = disc != null ? Component.translatable(disc.getDescriptionId() + ".desc") : songDescription(mc.level, sound);
        if (description != null) mc.gui.setNowPlaying(description);
        SoundInstance instance = SimpleSoundInstance.forJukeboxSong(sound, Vec3.atCenterOf(pos));
        renderer.playingJukeboxSongs.put(pos, instance);
        mc.getSoundManager().play(instance);
        notifyNearbyEntities(mc.level, pos, true);
    }

    /** 1.16 {@code WorldRenderer.playStreamingMusic(sound, pos)}: {@link #playRecord} with the disc that plays the sound, if any. */
    public static void playStreamingMusic(LevelRenderer renderer, SoundEvent sound, BlockPos pos) {
        playRecord(renderer, sound, pos, sound == null ? null : recordFor(sound));
    }

    private static LegacyRecordItem recordFor(SoundEvent sound) {
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof LegacyRecordItem record && record.getSound() == sound) return record;
        }
        return null;
    }

    /** The description of the game's jukebox song with this sound (a vanilla disc), or null. */
    private static Component songDescription(Level level, SoundEvent sound) {
        if (level == null) return null;
        var songs = level.registryAccess().lookup(Registries.JUKEBOX_SONG).orElse(null);
        if (songs == null) return null;
        for (JukeboxSong song : songs) {
            if (song.soundEvent().value() == sound) return song.description();
        }
        return null;
    }

    private static void notifyNearbyEntities(Level level, BlockPos pos, boolean playing) {
        if (level == null) return;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3.0))) entity.setRecordPlayingNearby(pos, playing);
    }

    // ---- item, sign and banner lookups

    /** 1.16 {@code ItemModelMesher.getParticleIcon(item)}: the particle sprite of the item's model. */
    public static TextureAtlasSprite getParticleIcon(ItemModelShaper shaper, ItemLike item) {
        return shaper.getItemModel(new ItemStack(item)).getParticleIcon(ModelData.EMPTY);
    }

    /** Until 1.16 {@code atlas.getTexture(name)} (MCP {@code getAtlasSprite}): the sprite of that name, the missing one for any other. */
    public static TextureAtlasSprite getTexture(net.minecraft.client.renderer.texture.TextureAtlas atlas, String name) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.atlasSprite(atlas, name == null ? null : Identifier.parse(name));
    }

    /** 1.16 {@code Atlases.signTexture(type)}: the material of the wood type's sign on the sign sheet (the game's own when it has one). */
    public static SpriteId signTexture(WoodType type) {
        SpriteId known = Sheets.SIGN_MATERIALS.get(type);
        return known != null ? known : new SpriteId(Sheets.SIGN_SHEET, Identifier.parse(type.name()).withPrefix("entity/signs/"));
    }

    /** 1.16 {@code SignTileEntityRenderer.getMaterial(block)}: the sign material of the block's wood type, oak for any other block. */
    public static SpriteId signMaterial(Block block) {
        return signTexture(block instanceof SignBlock sign ? sign.type() : WoodType.OAK);
    }

    /**
     * 1.16 {@code BannerTileEntityRenderer.renderPatterns(..., patterns, glint)}: the list's first entry is the base color, the others the layers. Its
     * patterns come from the layer's banner calls as holders; a pattern object a mod put in itself is used as it is.
     */
    public static void renderBannerPatterns(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ModelPart flag, SpriteId material,
            boolean banner, List<?> patterns, boolean glint) {
        DyeColor base = DyeColor.WHITE;
        List<BannerPatternLayers.Layer> layers = new ArrayList<>();
        if (patterns != null) {
            for (int i = 0; i < patterns.size(); i++) {
                if (!(patterns.get(i) instanceof Pair<?, ?> pair) || !(pair.getSecond() instanceof DyeColor color)) continue;
                if (i == 0) {
                    base = color;
                    continue;
                }
                Holder<BannerPattern> pattern = patternHolder(pair.getFirst());
                if (pattern != null) layers.add(new BannerPatternLayers.Layer(pattern, color));
            }
        }
        net.minecraft.client.renderer.blockentity.BannerRenderer.renderPatterns(pose, buffers, light, overlay, flag, material, banner, base,
                new BannerPatternLayers(layers), glint);
    }

    @SuppressWarnings("unchecked")
    private static Holder<BannerPattern> patternHolder(Object pattern) {
        if (pattern instanceof Holder<?> holder && holder.value() instanceof BannerPattern) return (Holder<BannerPattern>) holder;
        if (pattern instanceof BannerPattern direct) return Holder.direct(direct);
        return null;
    }

    // ---- item model overrides (1.16: a map of property to minimum value)

    /** 1.16 {@code new ItemOverride(model, predicates)}: the map's entries as 1.21.1's predicates, in the map's order. */
    public static List<ItemOverride.Predicate> overridePredicates(Map<Identifier, Float> predicates) {
        List<ItemOverride.Predicate> out = new ArrayList<>();
        if (predicates != null) for (Map.Entry<Identifier, Float> e : predicates.entrySet()) out.add(new ItemOverride.Predicate(e.getKey(), e.getValue()));
        return out;
    }

    /** 1.16 {@code ItemOverride.predicates} (read): property to minimum value. */
    public static Map<Identifier, Float> overrideMap(ItemOverride override) {
        Map<Identifier, Float> out = new LinkedHashMap<>();
        override.getPredicates().forEach(p -> out.put(p.getProperty(), p.getValue()));
        return out;
    }

    /** 1.16 {@code ItemOverride.test(stack, level, entity)}: every property of the item is at least its value (an unknown property fails). */
    public static boolean overrideTest(ItemOverride override, ItemStack stack, ClientLevel level, LivingEntity entity) {
        for (ItemOverride.Predicate p : (Iterable<ItemOverride.Predicate>) override.getPredicates()::iterator) {
            ItemPropertyFunction property = ItemProperties.getProperty(stack, p.getProperty());
            if (property == null || property.call(stack, level, entity, 0) < p.getValue()) return false;
        }
        return true;
    }

    // ---- culling

    /**
     * 1.16 {@code ClippingHelper.frustumData}: the six planes 1.16 derived from the projection times the model view (left, right, bottom, top, near,
     * far), each the transposed matrix applied to the axis vector and normalized as a 4-vector, the way 1.16's {@code getPlane} did.
     */
    public static Vector4f[] frustumData(Frustum frustum) {
        float[][] axes = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        Vector4f[] planes = new Vector4f[axes.length];
        for (int i = 0; i < axes.length; i++) {
            Vector4f v = frustum.matrix.transformTranspose(new Vector4f(axes[i][0], axes[i][1], axes[i][2], 1.0F));
            float length = v.length();
            planes[i] = length < 1.0E-5F ? v : v.div(length);
        }
        return planes;
    }

    // ---- loggers

    private static final org.apache.logging.log4j.Logger BLOCK_MODEL_LOGGER =
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.client.renderer.block.model.BlockModel.class);

    /** 1.16 {@code BlockModel.LOGGER}: a log4j logger of the block model class (1.21.1's own is slf4j and private). */
    public static org.apache.logging.log4j.Logger blockModelLogger() {
        return BLOCK_MODEL_LOGGER;
    }
}
