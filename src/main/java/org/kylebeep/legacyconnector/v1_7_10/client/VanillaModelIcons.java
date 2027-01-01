package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The 1.7.10 icon name of a vanilla block's face, read from the modern model of the block state its metadata maps to (the
 * sapling's meta 2 is the birch sapling's sprite). Covers the vanilla blocks {@code VanillaIcons} has no rule for; null while
 * the models are not loaded yet.
 */
public final class VanillaModelIcons {
    private static final Direction[] SIDES = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final ConcurrentHashMap<Long, String> CACHE = new ConcurrentHashMap<>();
    private static final String NONE = "";

    private VanillaModelIcons() {}

    /** A resource reload: a pack may draw a vanilla block or item with other textures now. */
    public static void clear() {
        CACHE.clear();
        ITEM_CACHE.clear();
        SPRITE_CACHE.clear();
        MOD_BLOCK_CACHE.clear();
    }

    public static String name(BlockState state, int side) {
        if (state == null || state.isAir()) return null;
        long key = (long) net.minecraft.world.level.block.Block.getId(state) << 3 | (side & 7);
        String cached = CACHE.get(key);
        if (cached != null) return cached.isEmpty() ? null : cached;
        var client = Minecraft.getInstance();
        var models = client == null ? null : client.getModelManager();
        // The model manager does not exist yet while mods stitch their icons (Twilight Forest's plants and giant blocks ask then).
        var model = models == null ? null : models.getBlockModelShaper().getBlockModel(state);
        if (model == null || model == models.getMissingModel()) {
            // not baked yet (legacy block models are generated before the first bake): read the vanilla blockstate and model files.
            // Witchery's trapped plants show Blocks.red_flower.getIcon(0, 0), the poppy. Not cached: the baked model answers later.
            return fromModelFiles(state, side);
        }
        Direction dir = SIDES[Math.max(0, Math.min(5, side))];
        RandomSource random = RandomSource.create(42L);
        var sprite = pick(model.getQuads(state, dir, random, ModelData.EMPTY, null), dir);
        if (sprite == null) sprite = pick(model.getQuads(state, null, random, ModelData.EMPTY, null), dir);
        if (sprite == null) sprite = model.getParticleIcon(ModelData.EMPTY);
        String name = sprite == null ? NONE : org.kylebeep.legacyconnector.v1_7_10.Assets1710.legacyVanillaTexture(sprite.contents().name(), true);
        CACHE.put(key, name == null ? NONE : name);
        return name == null || name.isEmpty() ? null : name;
    }

    private static final ConcurrentHashMap<Long, String> MOD_BLOCK_CACHE = new ConcurrentHashMap<>();

    /** The modern sprite id of a face of another mod's block, from its baked model; null for the game's own blocks (they have 1.7.10 names) and before the bake. */
    public static String modBlockSprite(BlockState state, int side) {
        if (state == null || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft")) return null;
        long key = (long) net.minecraft.world.level.block.Block.getId(state) << 3 | (side & 7);
        String cached = MOD_BLOCK_CACHE.get(key);
        if (cached != null) return cached.isEmpty() ? null : cached;
        var client = Minecraft.getInstance();
        var models = client == null ? null : client.getModelManager();
        var model = models == null ? null : models.getBlockModelShaper().getBlockModel(state);
        if (model == null || model == models.getMissingModel()) return null;
        Direction dir = SIDES[Math.max(0, Math.min(5, side))];
        RandomSource random = RandomSource.create(42L);
        var sprite = pick(model.getQuads(state, dir, random, ModelData.EMPTY, null), dir);
        if (sprite == null) sprite = pick(model.getQuads(state, null, random, ModelData.EMPTY, null), dir);
        if (sprite == null) sprite = model.getParticleIcon(ModelData.EMPTY);
        String id = sprite == null || sprite.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())
                ? NONE : sprite.contents().name().toString();
        MOD_BLOCK_CACHE.put(key, id);
        return id.isEmpty() ? null : id;
    }

    private static final ConcurrentHashMap<Long, String> ITEM_CACHE = new ConcurrentHashMap<>();

    /** The 1.7.10 icon name of a vanilla item's render pass: the sprite of that layer of its modern model (layer 0 if it has fewer). */
    private static final ConcurrentHashMap<Long, String> SPRITE_CACHE = new ConcurrentHashMap<>();

    /**
     * The modern sprite id ("extrabotany:item/lens_smelt") of render pass {@code pass} of an item's baked model, for items no 1.7.10 name
     * stands for (another version's mod items a legacy renderer draws: a 1.12.2 add-on's lens on a 1.7.10 spreader). Null before the bake.
     */
    public static String itemSprite(net.minecraft.world.item.Item item, int pass) {
        if (item == null || item == net.minecraft.world.item.Items.AIR) return null;
        long key = (long) net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(item) << 4 | (pass & 15);
        String cached = SPRITE_CACHE.get(key);
        if (cached != null) return cached.isEmpty() ? null : cached;
        var renderer = Minecraft.getInstance().getItemRenderer();
        var model = renderer == null ? null : renderer.getItemModelShaper().getItemModel(item);
        if (model == null || model == Minecraft.getInstance().getModelManager().getMissingModel()) return null;
        java.util.List<net.minecraft.client.renderer.texture.TextureAtlasSprite> layers = new java.util.ArrayList<>();
        for (BakedQuad q : model.getQuads(null, null, RandomSource.create(42L), ModelData.EMPTY, null)) {
            if (!layers.contains(q.getSprite())) layers.add(q.getSprite());
        }
        var sprite = layers.isEmpty() ? model.getParticleIcon(ModelData.EMPTY) : layers.get(Math.min(pass, layers.size() - 1));
        String id = sprite == null ? null : sprite.contents().name().toString();
        SPRITE_CACHE.put(key, id == null ? NONE : id);
        return id;
    }

    public static String itemName(net.minecraft.world.item.Item item, int pass) {
        if (item == null || item == net.minecraft.world.item.Items.AIR) return null;
        long key = (long) net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(item) << 4 | (pass & 15);
        String cached = ITEM_CACHE.get(key);
        if (cached != null) return cached.isEmpty() ? null : cached;
        var models = Minecraft.getInstance().getModelManager();
        // The item renderer does not exist yet while mods stitch their icons (CoFH's registerIcons asks for vanilla item icons then).
        var renderer = Minecraft.getInstance().getItemRenderer();
        var model = renderer == null ? null : renderer.getItemModelShaper().getItemModel(item);
        if (model == null || model == models.getMissingModel()) {
            // Not baked yet: the legacy item models are generated before the first bake, and mods name vanilla icons in them
            // (Witchery's brews draw Items.potionitem's render pass 1, the glass bottle, over their liquid). Read the layer
            // from the vanilla item model file instead; not cached, the baked model answers once it exists.
            return fromModelFile(item, pass);
        }
        java.util.List<net.minecraft.client.renderer.texture.TextureAtlasSprite> layers = new java.util.ArrayList<>();
        for (BakedQuad q : model.getQuads(null, null, RandomSource.create(42L), ModelData.EMPTY, null)) {
            if (!layers.contains(q.getSprite())) layers.add(q.getSprite());
        }
        var sprite = layers.isEmpty() ? model.getParticleIcon(ModelData.EMPTY) : layers.get(Math.min(pass, layers.size() - 1));
        String name = sprite == null ? null : org.kylebeep.legacyconnector.v1_7_10.Assets1710.legacyVanillaTexture(sprite.contents().name(), false);
        ITEM_CACHE.put(key, name == null ? NONE : name);
        return name;
    }

    /** Texture variables a face of each side is most likely drawn with, best first (cube, column, cross and plant models). */
    private static final String[][] SIDE_TEXTURES = {
            {"down", "bottom", "end", "all", "texture", "cross", "plant", "crop", "particle"},
            {"up", "top", "end", "all", "texture", "cross", "plant", "crop", "particle"},
            {"north", "side", "all", "texture", "cross", "plant", "crop", "particle"},
            {"south", "side", "all", "texture", "cross", "plant", "crop", "particle"},
            {"west", "side", "all", "texture", "cross", "plant", "crop", "particle"},
            {"east", "side", "all", "texture", "cross", "plant", "crop", "particle"}};

    /**
     * The 1.7.10 icon name of a side of a vanilla block state from the vanilla files: the blockstate variant matching the state
     * (simple "variants" files only), then that model and its parents' texture variables; null when it cannot tell.
     */
    private static String fromModelFiles(BlockState state, int side) {
        try {
            var mc = Minecraft.getInstance();
            if (mc == null || mc.getVanillaPackResources() == null) return null;
            var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (!key.getNamespace().equals("minecraft")) return null;
            var blockstate = readJson(mc, "blockstates/" + key.getPath() + ".json");
            if (blockstate == null || !blockstate.has("variants")) return null;
            String modelName = null;
            for (var e : blockstate.getAsJsonObject("variants").entrySet()) {
                if (!matches(state, e.getKey())) continue;
                var v = e.getValue().isJsonArray() ? e.getValue().getAsJsonArray().get(0) : e.getValue();
                modelName = v.getAsJsonObject().get("model").getAsString();
                break;
            }
            if (modelName == null) return null;
            java.util.Map<String, String> textures = new java.util.HashMap<>();
            for (int depth = 0; modelName != null && depth < 8; depth++) {
                var id = net.minecraft.resources.ResourceLocation.tryParse(modelName.indexOf(':') < 0 ? "minecraft:" + modelName : modelName);
                if (id == null || !id.getNamespace().equals("minecraft")) break;
                var model = readJson(mc, "models/" + id.getPath() + ".json");
                if (model == null) break;
                if (model.has("textures")) {
                    for (var t : model.getAsJsonObject("textures").entrySet()) textures.putIfAbsent(t.getKey(), t.getValue().getAsString());
                }
                modelName = model.has("parent") ? model.get("parent").getAsString() : null;
            }
            for (String variable : SIDE_TEXTURES[Math.max(0, Math.min(5, side))]) {
                String ref = textures.get(variable);
                for (int hops = 0; ref != null && ref.startsWith("#") && hops < 8; hops++) ref = textures.get(ref.substring(1));
                if (ref == null) continue;
                var sprite = net.minecraft.resources.ResourceLocation.tryParse(ref.indexOf(':') < 0 ? "minecraft:" + ref : ref);
                if (sprite != null) return org.kylebeep.legacyconnector.v1_7_10.Assets1710.legacyVanillaTexture(sprite, true);
            }
            return null;
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    /** Whether a blockstate variant key ("" or "facing=north,half=top") holds for the state. */
    private static boolean matches(BlockState state, String variant) {
        if (variant.isEmpty() || variant.equals("normal")) return true;
        for (String part : variant.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) return false;
            String name = part.substring(0, eq), value = part.substring(eq + 1);
            var property = state.getBlock().getStateDefinition().getProperty(name);
            if (property == null || !value.equals(valueName(state, property))) return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static com.google.gson.JsonObject readJson(Minecraft mc, String path) throws java.io.IOException {
        var supplier = mc.getVanillaPackResources().getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft", path));
        if (supplier == null) return null;
        try (var in = new java.io.InputStreamReader(supplier.get(), java.nio.charset.StandardCharsets.UTF_8)) {
            return com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    /**
     * The 1.7.10 icon name of a render pass of a vanilla item from its model file in the vanilla resources ({@code layerN},
     * else {@code layer0}); null for models without layers (block items, builtin models).
     */
    private static String fromModelFile(net.minecraft.world.item.Item item, int pass) {
        try {
            var mc = Minecraft.getInstance();
            if (mc == null || mc.getVanillaPackResources() == null) return null;
            var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (!key.getNamespace().equals("minecraft")) return null;
            // the layers may sit in a parent (1.21's spawn eggs are only {"parent": "minecraft:item/template_spawn_egg"}, which names
            // the shell and the spots): follow the chain, a child's textures winning
            String modelPath = "item/" + key.getPath();
            com.google.gson.JsonObject textures = new com.google.gson.JsonObject();
            for (int depth = 0; depth < 8 && modelPath != null; depth++) {
                var file = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft", "models/" + modelPath + ".json");
                var supplier = mc.getVanillaPackResources().getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, file);
                if (supplier == null) break;
                com.google.gson.JsonObject json;
                try (var in = new java.io.InputStreamReader(supplier.get(), java.nio.charset.StandardCharsets.UTF_8)) {
                    json = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
                }
                if (json.has("textures")) {
                    for (var t : json.getAsJsonObject("textures").entrySet()) if (!textures.has(t.getKey())) textures.add(t.getKey(), t.getValue());
                }
                String parent = json.has("parent") ? json.get("parent").getAsString() : null;
                if (parent == null || parent.startsWith("builtin/") || parent.startsWith("minecraft:builtin/")) break;
                if (parent.startsWith("minecraft:")) parent = parent.substring("minecraft:".length());
                modelPath = parent.indexOf(':') < 0 ? parent : null;
            }
            String layer = null;
            for (int p = Math.min(pass, 7); p >= 0 && layer == null; p--) {
                if (textures.has("layer" + p)) layer = textures.get("layer" + p).getAsString();
            }
            if (layer == null) return null;
            var sprite = net.minecraft.resources.ResourceLocation.tryParse(layer.indexOf(':') < 0 ? "minecraft:" + layer : layer);
            return sprite == null ? null : org.kylebeep.legacyconnector.v1_7_10.Assets1710.legacyVanillaTexture(sprite, false);
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    /**
     * The picture a compass or clock shows now. 1.7.10 drew the needle and the dial into their one icon as the player turned and the day went by; today each
     * position is a picture of its own, chosen by the item's model. Null for other items, and off the render thread or without a player.
     */
    public static String turningName(net.minecraft.world.item.ItemStack stack) {
        if (!stack.is(net.minecraft.world.item.Items.COMPASS) && !stack.is(net.minecraft.world.item.Items.CLOCK)) return null;
        var mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return null;
        var base = mc.getItemRenderer().getItemModelShaper().getItemModel(stack);
        var model = base.getOverrides().resolve(base, stack, mc.level, mc.player, 0);
        if (model == null) return null;
        return org.kylebeep.legacyconnector.v1_7_10.Assets1710.legacyVanillaTexture(
                model.getParticleIcon(net.neoforged.neoforge.client.model.data.ModelData.EMPTY).contents().name(), false);
    }

    /** The sprite of the quad facing the side, else of the first quad. */
    private static net.minecraft.client.renderer.texture.TextureAtlasSprite pick(java.util.List<BakedQuad> quads, Direction dir) {
        if (quads.isEmpty()) return null;
        for (BakedQuad q : quads) if (q.getDirection() == dir) return q.getSprite();
        return quads.get(0).getSprite();
    }
}
