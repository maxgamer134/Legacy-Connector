package org.kylepitcock.legacyconnector.v1_18_2.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.kylepitcock.legacyconnector.v1_18_2.Buses1182;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Forge 1.18.2 client events and registries that Forge 41 removed, on NeoForge 1.21.1's (forward stage B): key bindings, tooltip factories,
 * {@code ModelRegistryEvent} with special models, {@code TextureStitchEvent.Pre} sprites, {@code RenderLevelLastEvent}.
 */
public final class Client1182 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static final java.util.List<java.util.function.BiConsumer<TextureAtlas, java.util.function.Consumer<ResourceLocation>>> EXTRA_PRE_STITCH =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Registers an extra pre-stitch callback (e.g. Architectury 1.19.2's ClientTextureStitchEvent.PRE) without coupling Client1182 to optional libraries. */
    public static void registerPreStitch(java.util.function.BiConsumer<TextureAtlas, java.util.function.Consumer<ResourceLocation>> hook) {
        if (hook != null) EXTRA_PRE_STITCH.add(hook);
    }

    /** The atlases Forge 1.18.2 posted the stitch event for, with the 1.19.3+ atlas definition ({@code assets/<ns>/atlases/<path>.json}) of each. */
    private static Map<ResourceLocation, ResourceLocation> atlases;

    /**
     * Built lazily on first client resource reload rather than in {@code <clinit>}: {@link #install} runs during mod construction, when touching
     * {@link Sheets} triggers NeoForge's {@code Sheets loaded too early} guard.
     */
    static Map<ResourceLocation, ResourceLocation> atlases() {
        if (atlases != null) return atlases;
        Map<ResourceLocation, ResourceLocation> map = new LinkedHashMap<>();
        map.put(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.withDefaultNamespace("blocks"));
        map.put(Sheets.BANNER_SHEET, ResourceLocation.withDefaultNamespace("banner_patterns"));
        map.put(Sheets.BED_SHEET, ResourceLocation.withDefaultNamespace("beds"));
        map.put(Sheets.CHEST_SHEET, ResourceLocation.withDefaultNamespace("chests"));
        map.put(Sheets.SHIELD_SHEET, ResourceLocation.withDefaultNamespace("shield_patterns"));
        map.put(Sheets.SIGN_SHEET, ResourceLocation.withDefaultNamespace("signs"));
        map.put(Sheets.SHULKER_SHEET, ResourceLocation.withDefaultNamespace("shulker_boxes"));
        map.put(ResourceLocation.withDefaultNamespace("textures/atlas/particles.png"), ResourceLocation.withDefaultNamespace("particles"));
        map.put(ResourceLocation.withDefaultNamespace("textures/atlas/paintings.png"), ResourceLocation.withDefaultNamespace("paintings"));
        map.put(ResourceLocation.withDefaultNamespace("textures/atlas/mob_effects.png"), ResourceLocation.withDefaultNamespace("mob_effects"));
        atlases = map;
        return map;
    }

    private Client1182() {}

    /** {@code modIds}: the mods hosted through the 1.20.1 chain (the events reach the 1.18.2 ones among them). */
    public static void install(IEventBus layerBus, Collection<String> modIds) {
        layerBus.addListener((RegisterKeyMappingsEvent e) -> {
            for (var key : ClientRegistry.drain()) e.register(key);
        });
        layerBus.addListener(Client1182::onTooltipFactories);
        layerBus.addListener(org.kylepitcock.legacyconnector.v1_18_2.fluids.FluidClient1182::registerExtensions);
        // HUD overlays and RenderGameOverlayEvent
        org.kylepitcock.legacyconnector.v1_18_2.client.gui.GuiEvents1182.install(layerBus);
        // Forge 1.18.2 posted ModelRegistryEvent before models were read: mods register model loaders and special models in it. NeoForge's first event of a
        // model reload is RegisterGeometryLoaders (its loader table is built from it); special models are handed over in RegisterAdditional.
        layerBus.addListener((ModelEvent.RegisterGeometryLoaders e) -> {
            Buses1182.postEach(modIds, ModelRegistry1182::new, "ModelRegistryEvent");
            org.kylepitcock.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182.register(e);
        });
        layerBus.addListener(org.kylepitcock.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182::registerListeners);
        layerBus.addListener((ModelEvent.RegisterAdditional e) -> ForgeModelBakery.during(e, () -> {}));
        NeoForge.EVENT_BUS.addListener(Client1182::onRenderLevelStage);
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.CLIENT_RESOURCES) stitchPre(modIds, out);
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onTooltipFactories(RegisterClientTooltipComponentFactoriesEvent e) {
        for (var entry : MinecraftForgeClient.drainTooltips().entrySet()) {
            e.register((Class) entry.getKey(), (java.util.function.Function) entry.getValue());
        }
    }

    private static void onRenderLevelStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        float partialTick = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        NeoForge.EVENT_BUS.post(new RenderLevelLast1182(e.getLevelRenderer(), e.getPoseStack(), partialTick, e.getProjectionMatrix(), System.nanoTime()));
    }

    /**
     * Posts the stitch event for every atlas (while the client resources load, before the atlases read their definitions) and adds the sprites the
     * mods asked for as {@code single} sources of the atlas definitions in the generated pack (merged with what other layers put there).
     */
    static void stitchPre(Collection<String> modIds, Map<String, Supplier<byte[]>> out) {
        for (var atlas : atlases().entrySet()) {
            TextureAtlas texture = atlas(atlas.getKey());
            if (texture == null) continue;
            Set<ResourceLocation> sprites = new LinkedHashSet<>();
            // Forge 40 stitched every fluid's textures into the block atlas
            if (atlas.getKey().equals(TextureAtlas.LOCATION_BLOCKS)) org.kylepitcock.legacyconnector.v1_18_2.fluids.FluidClient1182.addTextures(sprites);
            Buses1182.postEach(modIds, () -> new TextureStitchPre1182(texture, sprites), "TextureStitchEvent.Pre");
            for (var hook : EXTRA_PRE_STITCH) {
                try {
                    hook.accept(texture, sprites::add);
                } catch (RuntimeException e) {
                    LOG.warn("Extra pre-stitch callback threw for {}: {}", atlas.getKey(), e.toString());
                }
            }
            if (!sprites.isEmpty()) addSources(out, atlas.getValue(), sprites);
        }
    }

    /** The atlas texture, without registering a texture of that name when there is none yet (TextureManager.getTexture would). */
    private static TextureAtlas atlas(ResourceLocation location) {
        try {
            AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(location, null);
            return texture instanceof TextureAtlas atlas ? atlas : null;
        } catch (RuntimeException e) {
            LOG.debug("no atlas {} yet: {}", location, e.toString());
            return null;
        }
    }

    static void addSources(Map<String, Supplier<byte[]>> out, ResourceLocation definition, Set<ResourceLocation> sprites) {
        String path = "assets/" + definition.getNamespace() + "/atlases/" + definition.getPath() + ".json";
        Supplier<byte[]> existing = out.get(path);
        JsonObject json = existing == null ? new JsonObject() : JsonParser.parseString(new String(existing.get(), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray sources = json.has("sources") ? json.getAsJsonArray("sources") : new JsonArray();
        for (ResourceLocation sprite : sprites) {
            JsonObject single = new JsonObject();
            single.addProperty("type", "single");
            single.addProperty("resource", sprite.toString());
            sources.add(single);
        }
        json.add("sources", sources);
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
