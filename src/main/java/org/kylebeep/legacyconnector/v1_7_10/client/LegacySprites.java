package org.kylebeep.legacyconnector.v1_7_10.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.core.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sprites that legacy mods build themselves (a {@code TextureAtlasSprite} with a custom loader registered through
 * {@code TextureMap.setTextureEntry}, as Railcraft's unstitched sprite sheets): when the resource pack is generated
 * their loader runs against the mods' own resources and the resulting pixels are written as ordinary textures that the
 * generated models reference. An animated result becomes a vertical strip with an animation description.
 */
public final class LegacySprites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Sprites");

    /** Whether a mod file name is the game's own file. */
    private static boolean isGameFile(String name) {
        var game = ModList.get().getModFileById("minecraft");
        return game != null && game.getFile().getFileName().equals(name);
    }

    private LegacySprites() {}

    /** Mods' resources by legacy resource location (the generated pack is not readable while it is being built). */
    private static int reportedMissing;

    public static final class ModResources extends legacyconnector.v1_7_10.net.minecraft.client.resources.SimpleReloadableResourceManager {
        public ModResources() {
            domainResourceManagers = new legacyconnector.v1_7_10.net.minecraft.client.resources.GamePackDomains(LegacyResourcePacks::defaultPacks);
        }

        @Override
        public Set getResourceDomains() {
            return Set.of();
        }

        /** The game's listeners (shared: {@code Minecraft.getResourceManager()} is the one manager mods register with). */
        private static final java.util.List<legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener> LISTENERS =
                new java.util.concurrent.CopyOnWriteArrayList<>();
        /** Listeners whose registration call is still queued for the render thread. */
        private static final Set<legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener> PENDING =
                java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
        /** How many listeners were registered when the first atlas stitch ran (after preInit); -1 before it. */
        private static volatile int beforeFirstStitch = -1;

        /** As 1.7.10: a listener is told right away, and again whenever the game reloads. */
        @Override
        public void registerReloadListener(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener listener) {
            LISTENERS.add(listener);
            notify(listener);
        }

        @Override
        public void reloadResources(List resourcePacks) {
            for (var l : LISTENERS) notify(l);
        }

        /** The first legacy atlas stitch runs now (Assets1710.firstStitch): listeners registered so far came in preInit. */
        public static void mcc$firstStitch() {
            if (beforeFirstStitch < 0) beforeFirstStitch = LISTENERS.size();
            // 1.7.10's startGame registered the font renderer after preInit, next to the texture manager
            legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer.mcc$registerGameFont();
        }

        /**
         * A 1.7.10 resource reload, which the generated pack's build stands for: the manager told its listeners in registration
         * order, and the texture manager (registered by startGame right after preInit) restitched the atlases among them. So a
         * listener registered in preInit ran before {@code TextureStitchEvent.Pre}, one registered later ran after it.
         * {@code beforeStitch} picks the half. LOTR's item renderer manager builds new large-item renderers on every reload and
         * registers their icons in its Pre handler: told after the stitch (its registration call queued for the render thread
         * ran after both stitches here) every LOTR large weapon kept a null icon and was invisible in hand.
         * Render thread only (listeners upload textures with raw GL); elsewhere the old behaviour stays.
         */
        public static void mcc$reload(boolean beforeStitch) {
            if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
            ModResources manager = mcc$manager();
            if (manager == null) return;
            int split = beforeFirstStitch < 0 ? LISTENERS.size() : Math.min(beforeFirstStitch, LISTENERS.size());
            var all = List.copyOf(LISTENERS);
            for (int i = beforeStitch ? 0 : split, end = beforeStitch ? split : all.size(); i < end; i++) {
                var listener = all.get(i);
                PENDING.remove(listener); // this reload replaces its queued registration call
                manager.notifyNow(listener);
            }
        }

        private static ModResources mcc$manager() {
            var rm = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager();
            return rm instanceof ModResources m ? m : null;
        }

        /**
         * 1.7.10 loaded mods on the GL thread, so listeners upload textures with raw GL calls (Decocraft); here mods
         * register them from NeoForge's loading threads, which have no GL context (a driver call aborts the JVM). Off
         * the render thread the call is queued for it (and dropped if a reload told the listener first).
         */
        private void notify(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener listener) {
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
                notifyNow(listener);
            } else {
                PENDING.add(listener);
                com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(() -> {
                    if (PENDING.remove(listener)) notifyNow(listener);
                });
            }
        }

        private void notifyNow(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener listener) {
            try {
                listener.onResourceManagerReload(this);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("A legacy resource reload listener failed", e);
            }
        }

        @Override
        public IResource getResource(ResourceLocation location) throws IOException {
            String ns = Ids.namespace(location.getResourceDomain());
            String path = Ids.normalizePath(location.getResourcePath());
            String rawPath = location.getResourcePath();
            // packs mods added at run time come first (reloadResourcePack, defaultResourcePacks)
            IResource added = LegacyResourcePacks.find(location);
            if (added != null) return added;
            // then the resource packs the player chose, above the mods' jars and the game
            IResource chosen = chosen(ns, path);
            if (chosen != null) return chosen;
            // Legacy resource names are case sensitive (structures/ntmruinsA.nbt); the generated pack lower-cases.
            // The kept original of a models/*.json that is no model comes first, as in 1.12.2's manager.
            var held = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.original(ns, path);
            if (held == null) held = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.first(ns, rawPath, path);
            if (held != null) {
                byte[] stored = Files.readAllBytes(held.path());
                if (ns.equals("minecraft") && isGameFile(held.file())) stored = org.kylebeep.legacyconnector.core.pack.GreyPng.coloured(stored);
                // the game is one of these files, and its horse skins are for another model than the old one
                byte[] bytes = org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.oldSheet(ns, path, legacyFontPixels(ns, path, stored));
                String name = held.file();
                byte[] meta = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.sections(held, ns, path);
                return new IResource() {
                    @Override
                    public InputStream getInputStream() {
                        return new java.io.ByteArrayInputStream(bytes);
                    }

                    @Override
                    public boolean hasMetadata() {
                        return meta != null;
                    }

                    /** The .mcmeta next to the file ("animation", "texture"), as mods read it to animate their own sprites. */
                    @Override
                    public legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection getMetadata(String section) {
                        return meta == null ? null : legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer.mcc$parse(meta, section);
                    }

                    @Override
                    public String getResourcePackName() {
                        return name;
                    }
                };
            }
            // a file only a mod's custom pack has (getCustomResourcePackClass: Fisk's Heroes serves its HeroPacks' renderers, models
            // and textures from it); 1.7.10 kept that pack among the game's packs
            var custom = org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks.customPackWith(location);
            if (custom != null) return LegacyResourcePacks.resource(custom, location);
            // A name a mod derived from getIconName() carries the atlas folder twice here ("items/weedwoodsword" + the loader's own
            // "textures/items/"): 1.7.10 returned the registered name without it. Retry with the folder once.
            String once = rawPath.replaceFirst("^textures/(items|blocks)/\\1/", "textures/$1/");
            if (!once.equals(rawPath)) return getResource(new ResourceLocation(location.getResourceDomain(), once));
            byte[] fallback = ns.equals("minecraft") ? org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.png(path) : null;
            if (fallback == null) fallback = modernResource(ns, path);
            if (fallback == null && ns.equals("minecraft")) fallback = LegacyEntityTextures.sheetFile(path); // all paintings on one sheet
            if (fallback != null) {
                byte[] bytes = legacyFontPixels(ns, path, org.kylebeep.legacyconnector.core.pack.GreyPng.coloured(fallback));
                return new IResource() {
                    @Override
                    public InputStream getInputStream() {
                        return new java.io.ByteArrayInputStream(bytes);
                    }

                    @Override
                    public boolean hasMetadata() {
                        return false;
                    }

                    @Override
                    public String getResourcePackName() {
                        return "minecraft";
                    }
                };
            }
            // the first few misses (a mod's model or data file that cannot be read is otherwise a silent gap)
            if (reportedMissing < 10) {
                reportedMissing++;
                LOG.warn("Legacy resource {}:{} (assets/{}/{}) not found in {} mod files", location.getResourceDomain(),
                        location.getResourcePath(), ns, path, ModList.get().getModFiles().size());
            }
            throw new java.io.FileNotFoundException(location.getResourceDomain() + ":" + location.getResourcePath());
        }

        /** The file from a resource pack the player chose, or null; a vanilla texture may have its 1.7.10 name there or today's. */
        private static IResource chosen(String ns, String path) {
            var found = org.kylebeep.legacyconnector.core.pack.ChosenPacks.find(net.minecraft.resources.ResourceLocation.tryBuild(ns, path));
            if (found == null && ns.equals("minecraft")) {
                var moved = TextureLocations.modern(ns, path);
                if (!moved.getPath().equals(path)) found = org.kylebeep.legacyconnector.core.pack.ChosenPacks.find(moved);
                String renamed = renamedTexture(path);
                if (found == null && renamed != null) found = org.kylebeep.legacyconnector.core.pack.ChosenPacks.find(net.minecraft.resources.ResourceLocation.tryParse(renamed));
            }
            if (found == null) return null;
            byte[] bytes = legacyFontPixels(ns, path, found.bytes());
            byte[] meta = found.mcmeta();
            String pack = found.pack();
            return new IResource() {
                @Override
                public InputStream getInputStream() {
                    return new java.io.ByteArrayInputStream(bytes);
                }

                @Override
                public boolean hasMetadata() {
                    return meta != null;
                }

                @Override
                public legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection getMetadata(String section) {
                    return meta == null ? null : legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer.mcc$parse(meta, section);
                }

                @Override
                public String getResourcePackName() {
                    return pack;
                }
            };
        }

        /** Today's file of a vanilla texture named as in 1.7.10 (textures/blocks/planks_oak.png), with its namespace; null for another path. */
        private static String renamedTexture(String path) {
            boolean block = path.startsWith("textures/blocks/");
            if (!path.endsWith(".png") || !block && !path.startsWith("textures/items/")) return null;
            String legacyName = path.substring(path.indexOf('/', "textures/".length()) + 1, path.length() - 4);
            String modern = org.kylebeep.legacyconnector.v1_7_10.Assets1710.texture((block ? "blocks/" : "items/") + legacyName, block);
            int colon = modern.indexOf(':');
            return modern.substring(0, colon) + ":textures/" + modern.substring(colon + 1) + ".png";
        }

        private static final java.util.Map<String, byte[]> LEGACY_FONTS = new java.util.concurrent.ConcurrentHashMap<>();

        /**
         * 1.7.10's font textures were black where transparent; today's are transparent white. Mods with a copy of 1.7.10's
         * FontRenderer (Thaumcraft's Thaumonomicon) measure glyphs by the blue channel, so every glyph measured 9 pixels and
         * book text wrapped after a few words and ran off the page. Vanilla font textures are handed out the 1.7.10 way.
         */
        public static byte[] legacyFontPixels(String ns, String path, byte[] png) {
            if (!ns.equals("minecraft") || !path.startsWith("textures/font/") || !path.endsWith(".png")) return png;
            return LEGACY_FONTS.computeIfAbsent(path + "#" + png.length, k -> {
                try {
                    var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
                    if (image == null) return png;
                    var out = new java.awt.image.BufferedImage(image.getWidth(), image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    for (int y = 0; y < image.getHeight(); y++) {
                        for (int x = 0; x < image.getWidth(); x++) {
                            int argb = image.getRGB(x, y);
                            out.setRGB(x, y, (argb >>> 24) == 0 ? 0 : argb);
                        }
                    }
                    var bytes = new java.io.ByteArrayOutputStream();
                    javax.imageio.ImageIO.write(out, "png", bytes);
                    return bytes.toByteArray();
                } catch (IOException | RuntimeException e) {
                    return png;
                }
            });
        }

        static byte[] readModern(String ns, String path) {
            try {
                var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ns, path);
                var mc = net.minecraft.client.Minecraft.getInstance();
                // The vanilla pack is readable from the start of mod loading; the resource manager only after the first reload.
                var vanilla = mc.getVanillaPackResources().getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, id);
                if (vanilla != null) {
                    try (InputStream in = vanilla.get()) {
                        return in.readAllBytes();
                    }
                }
                var found = mc.getResourceManager().getResource(id);
                if (found.isPresent()) {
                    try (InputStream in = found.get().open()) {
                        return in.readAllBytes();
                    }
                }
            } catch (Exception | LinkageError e) {
                // not available this early, or not a valid location
            }
            return null;
        }

        /** The game's own file at its 1.7.10 place under {@code assets/minecraft/}, as that version had it; null when there is none (or not this early). */
        public static byte[] vanilla(String path) {
            byte[] found = modernResource("minecraft", path);
            return found == null ? null : legacyFontPixels("minecraft", path, org.kylebeep.legacyconnector.core.pack.GreyPng.coloured(found));
        }

        /** Assets of the running game (vanilla textures and the like); 1.7.10's glyph widths, which 1.21 no longer ships. */
        private static byte[] modernResource(String ns, String path) {
            // before the direct read: 1.20.1's marker sheet (MapIcons1201) has the old name and another layout
            if (ns.equals("minecraft") && path.equals("textures/map/map_icons.png")) return readModern(ns, LegacyMapIconSheet.PATH);
            byte[] direct = readModern(ns, path);
            if (direct != null) return direct;
            if (ns.equals("minecraft")) {
                // Vanilla files that moved (textures/entity/steve.png): the fallback skin of downloaded player skins, which
                // Witchery's corpses, reflections and player copies show until the download is done.
                var moved = TextureLocations.modern(ns, path);
                if (!moved.getPath().equals(path)) {
                    byte[] renamed = readModern(moved.getNamespace(), moved.getPath());
                    if (renamed != null) return renamed;
                }
            }
            // Vanilla textures under their 1.7.10 names (textures/blocks/planks_oak.png) live under other names now.
            String today = ns.equals("minecraft") ? renamedTexture(path) : null;
            if (today != null) {
                int colon = today.indexOf(':');
                byte[] renamed = readModern(today.substring(0, colon), today.substring(colon + 1));
                if (renamed != null) return renamed;
            }
            // Mantle's book font and others read these when they start, before the generated pack is loaded.
            if (ns.equals("minecraft") && path.equals("font/glyph_sizes.bin")) return LegacyFontPages.glyphSizes();
            if (ns.equals("minecraft") && path.matches("textures/font/unicode_page_[0-9a-f]{2}\\.png")) {
                return LegacyFontPages.page(Integer.parseInt(path.substring("textures/font/unicode_page_".length(), path.length() - 4), 16));
            }
            return null;
        }

        @Override
        public List getAllResources(ResourceLocation location) throws IOException {
            return List.of(getResource(location));
        }
    }

    private static final java.util.Set<String> FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final java.util.concurrent.atomic.AtomicInteger SKIPPED = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * The sprite a custom loader mapped this one onto instead of loading it: through {@code copyFrom}, or, as IC2 does,
     * a field of the sprite class holding another sprite.
     */
    private static TextureAtlasSprite aliasOf(TextureAtlasSprite sprite) {
        if (sprite.mcc$copySource != null) return sprite.mcc$copySource;
        for (Class<?> c = sprite.getClass(); c != null && c != TextureAtlasSprite.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (!TextureAtlasSprite.class.isAssignableFrom(f.getType()) || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    if (f.get(sprite) instanceof TextureAtlasSprite other && other != sprite) return other;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // not readable; try the next field
                }
            }
        }
        return null;
    }

    private record Built(byte[] png, byte[] meta) {}

    /** The bytes of a texture file in the mod files (e.g. {@code textures/blocks/oreCopper.png} of "IC2"), or null if there is none. */
    /** Whether a mod file has the legacy resource {@code assets/<domain>/<path>} (names as given, or normalised). */
    private static final java.util.Map<String, java.util.Optional<String>> OTHER_VERSION_SPRITES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The sprite another version's jar draws for the block icon {@code ns:name} when no file backs the 1.7.10 icon: a 1.12.2 add-on's object
     * hosted by its 1.7.10 parent registers its icon the parent's way (1.7.10 Botania names a flower's icon after the subtile, {@code
     * botania:sunbless}), while the add-on ships the art under the name its own blockstate {@code assets/<ns>/blockstates/<name>.json} gives
     * ({@code botania:blocks/flower_gen_sunbless}). 1.7.10 jars ship no blockstates, so only another version's file answers. Null when none.
     */
    public static String otherVersionSprite(String ns, String name) {
        if (name.indexOf('/') >= 0 || name.isEmpty()) return null;
        String key = Ids.namespace(ns) + ":" + name.toLowerCase(java.util.Locale.ROOT);
        return OTHER_VERSION_SPRITES.computeIfAbsent(key, k -> java.util.Optional.ofNullable(findOtherVersionSprite(Ids.namespace(ns), name))).orElse(null);
    }

    private static String findOtherVersionSprite(String ns, String name) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        String state = "assets/" + ns + "/blockstates/" + name.toLowerCase(java.util.Locale.ROOT) + ".json";
        if (!org.kylebeep.legacyconnector.core.pack.ModAssetIndex.exists(state, loader)) return null;
        if (modTextureExists(ns, "textures/blocks/" + name + ".png")) return null;
        try (var in = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open(state, loader)) {
            if (in == null) return null;
            var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("variants") || !json.get("variants").isJsonObject()) return null;
            var variants = json.getAsJsonObject("variants");
            com.google.gson.JsonElement v = variants.has("normal") ? variants.get("normal") : variants.entrySet().stream().map(java.util.Map.Entry::getValue).findFirst().orElse(null);
            if (v != null && v.isJsonArray() && !v.getAsJsonArray().isEmpty()) v = v.getAsJsonArray().get(0);
            if (v == null || !v.isJsonObject()) return null;
            var variant = v.getAsJsonObject();
            com.google.gson.JsonObject textures = variant.has("textures") && variant.get("textures").isJsonObject() ? variant.getAsJsonObject("textures") : null;
            if (textures == null && variant.has("model") && variant.get("model").isJsonPrimitive()) {
                // the textures in the variant's model file (models/block/<model>.json, the model named relative to models/block/ in 1.12)
                String model = variant.get("model").getAsString().toLowerCase(java.util.Locale.ROOT);
                int c = model.indexOf(':');
                String mns = c < 0 ? ns : Ids.namespace(model.substring(0, c));
                try (var min = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.open("assets/" + mns + "/models/block/" + model.substring(c + 1) + ".json", loader)) {
                    if (min != null) {
                        var m = com.google.gson.JsonParser.parseString(new String(min.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                        if (m.has("textures") && m.get("textures").isJsonObject()) textures = m.getAsJsonObject("textures");
                    }
                }
            }
            if (textures == null) return null;
            for (String k : new String[] {"cross", "all", "layer0", "particle"}) {
                String sprite = existingSprite(textures, k, ns);
                if (sprite != null) return sprite;
            }
            for (var e : textures.entrySet()) {
                String sprite = existingSprite(textures, e.getKey(), ns);
                if (sprite != null) return sprite;
            }
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
        return null;
    }

    private static String existingSprite(com.google.gson.JsonObject textures, String key, String ns) {
        if (!textures.has(key) || !textures.get(key).isJsonPrimitive()) return null;
        String ref = textures.get(key).getAsString().toLowerCase(java.util.Locale.ROOT);
        if (ref.startsWith("#")) return null;
        int c = ref.indexOf(':');
        String tns = c < 0 ? "minecraft" : Ids.namespace(ref.substring(0, c));
        String path = c < 0 ? ref : ref.substring(c + 1);
        if (tns.equals("minecraft") || !(path.startsWith("blocks/") || path.startsWith("block/"))) return null;
        return org.kylebeep.legacyconnector.core.pack.ModAssetIndex.exists("assets/" + tns + "/textures/" + path + ".png",
                Thread.currentThread().getContextClassLoader()) ? tns + ":" + path : null;
    }

    public static boolean modTextureExists(String domain, String path) {
        String ns = Ids.namespace(domain);
        return org.kylebeep.legacyconnector.core.pack.ModAssetIndex.first(ns, path, Ids.normalizePath(path)) != null;
    }

    static byte[] modTexture(String domain, String path) {
        try (InputStream in = new ModResources().getResource(new ResourceLocation(domain, path)).getInputStream()) {
            return in.readAllBytes();
        } catch (IOException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A texture of the running game (vanilla pack), or null. */
    static byte[] vanillaTexture(String path) {
        return ModResources.readModern("minecraft", path);
    }

    private static final ClassValue<Boolean> DECLARES_CHECK = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != TextureAtlasSprite.class; k = k.getSuperclass()) {
                try {
                    k.getDeclaredMethod("hasCustomLoader", legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager.class, ResourceLocation.class);
                    return true;
                } catch (NoSuchMethodException ignored) {
                    // look further up
                } catch (LinkageError e) {
                    return true;
                }
            }
            return false;
        }
    };

    /** Whether the sprite class (a mod's) declares hasCustomLoader itself: a 1.7.10 loader. */
    private static boolean declaresCustomLoaderCheck(Class<?> type) {
        return DECLARES_CHECK.get(type);
    }

    /** Whether the sprite class has a {@code loadSprite} or {@code generateMipmaps} of its own: it is handed the picture 1.7.10 read for the icon and may change it. */
    private static final ClassValue<Boolean> OWN_PICTURE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != TextureAtlasSprite.class && !k.getName().startsWith("legacyconnector."); k = k.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "loadSprite", BufferedImage[].class,
                        legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection.class, boolean.class)
                        || org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "generateMipmaps", int.class)) return true;
            }
            return false;
        }
    };

    /**
     * What 1.7.10's {@code TextureMap.loadTextureAtlas} did between {@code TextureStitchEvent.Pre} and {@code Post}, for the icons whose class takes part:
     * each is handed its picture, makes its smaller ones and is given a place. The atlas is stitched later, so until then an icon lies on a sheet of its
     * own size. What the classes made waits in the map for {@link #bake}.
     */
    public static void askOwn(TextureMap map, boolean block) {
        askOwn(map, "textures/" + (block ? "blocks" : "items"), block ? mipLevels() : 0, new ModResources());
    }

    static void askOwn(TextureMap map, String basePath, int mipLevels, legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager resources) {
        for (var entry : List.copyOf(map.mcc$sprites().entrySet())) {
            TextureAtlasSprite sprite = entry.getValue();
            if (!OWN_PICTURE.get(sprite.getClass()) || org.kylebeep.legacyconnector.v1_6_4.bridge.Sprites152.loadsItself(sprite)) continue;
            String name = entry.getKey();
            int colon = name.indexOf(':');
            String domain = colon < 0 ? "minecraft" : name.substring(0, colon), path = name.substring(colon + 1);
            try {
                if (sprite.hasCustomLoader(resources, new ResourceLocation(domain, path))) continue;
                map.mcc$asked.add(sprite);
                ownPicture(sprite, domain, path, basePath, mipLevels, resources, map.mcc$made);
            } catch (IOException | RuntimeException | LinkageError e) {
                LOG.warn("The icon {} could not load its picture", name, e);
            }
        }
    }

    /** The game's setting; 1.7.10 gave it to the block atlas, the items had no smaller pictures. */
    private static int mipLevels() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null || mc.options == null ? 0 : mc.options.mipmapLevels().get();
    }

    /** Hands the class its picture as {@code TextureMap.loadTextureAtlas} did; what it made of it is the icon, when it is another than the file. */
    static void ownPicture(TextureAtlasSprite sprite, String domain, String path, String basePath, int mipLevels,
            legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager resources, Map<String, Supplier<byte[]>> out) throws IOException {
        BufferedImage file;
        try (InputStream in = resources.getResource(new ResourceLocation(domain, basePath + "/" + path + ".png")).getInputStream()) {
            file = javax.imageio.ImageIO.read(in);
        } catch (java.io.FileNotFoundException e) {
            return; // the missing texture, as without a class of its own
        }
        if (file == null) return;
        OwnSpriteTicks1710.load(sprite, domain + ":" + path, basePath, resources);
        if (sprite.getFrameCount() == 0) return;
        int w = Math.max(1, sprite.getIconWidth0()), h = Math.max(1, sprite.getIconHeight0());
        sprite.generateMipmaps(Math.min(mipLevels, 31 - Integer.numberOfLeadingZeros(Math.min(w, h)))); // no more than its size allows
        sprite.initSprite(w, h, 0, 0, false);
        BufferedImage made = strip(sprite);
        var animation = sprite.mcc$animation();
        if (!same(file, made)) {
            String id = sprite.mcc$modernName();
            int colon = id.indexOf(':');
            String to = "assets/" + id.substring(0, colon) + "/textures/" + id.substring(colon + 1) + ".png";
            byte[] png = png(made);
            out.putIfAbsent(to, () -> png);
            if (animation != null && animation.getFrameCount() > 0) {
                byte[] meta = order(animation).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.putIfAbsent(to + ".mcmeta", () -> meta);
            }
        }
        if (animation == null) sprite.clearFramesTextureData(); // 1.7.10 kept the pixels of moving icons only
    }

    /** The .mcmeta that plays the frames of a strip in the order and for the times of the animation. */
    private static String order(legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection animation) {
        StringBuilder frames = new StringBuilder();
        for (int i = 0; i < animation.getFrameCount(); i++) {
            frames.append(i == 0 ? "" : ",").append("{\"index\":").append(animation.getFrameIndex(i)).append(",\"time\":").append(animation.getFrameTimeSingle(i)).append('}');
        }
        return "{\"animation\":{\"frames\":[" + frames + "]}}";
    }

    /** {@link #order} of the animation a sprite's own loader set, null when it set none or one that names a frame the sprite does not have. */
    static String order(legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection animation, int frames) {
        if (animation == null || animation.getFrameCount() <= 0) return null;
        for (int i = 0; i < animation.getFrameCount(); i++) if (animation.getFrameIndex(i) < 0 || animation.getFrameIndex(i) >= frames) return null;
        return order(animation);
    }

    private static boolean same(BufferedImage a, BufferedImage b) {
        int w = a.getWidth(), h = a.getHeight();
        return w == b.getWidth() && h == b.getHeight() && java.util.Arrays.equals(a.getRGB(0, 0, w, h, null, 0, w), b.getRGB(0, 0, w, h, null, 0, w));
    }

    /** The frames of a loaded sprite, one below the other. */
    private static BufferedImage strip(TextureAtlasSprite sprite) {
        int w = Math.max(1, sprite.getIconWidth0()), h = Math.max(1, sprite.getIconHeight0());
        int frames = sprite.getFrameCount();
        BufferedImage image = new BufferedImage(w, h * frames, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < frames; f++) {
            int[][] frame = sprite.getFrameTextureData(f); // null: a frame of the file its animation leaves out
            int[] pixels = frame == null ? null : frame[0];
            if (pixels != null && pixels.length >= w * h) image.setRGB(0, f * h, w, h, pixels, 0, w);
        }
        return image;
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", png);
        return png.toByteArray();
    }

    public static void bake(TextureMap map, boolean block, Map<String, Supplier<byte[]>> out) {
        ModResources resources = new ModResources();
        String folder = block ? "blocks" : "items";
        int[] built = {0, 0};
        Map<TextureAtlasSprite, Built> done = new java.util.IdentityHashMap<>();
        map.mcc$made.forEach(out::putIfAbsent);
        for (var entry : map.mcc$sprites().entrySet()) {
            String name = entry.getKey();
            TextureAtlasSprite sprite = entry.getValue();
            try {
                int colon = name.indexOf(':');
                String domain = colon < 0 ? "minecraft" : name.substring(0, colon);
                String path = colon < 0 ? name : name.substring(colon + 1);
                // Forge hands custom loaders the plain name; they build the texture path themselves.
                ResourceLocation location = new ResourceLocation(domain, path);
                if (map.mcc$asked.contains(sprite)) continue; // askOwn did, before the Post event
                boolean own152 = org.kylebeep.legacyconnector.v1_6_4.bridge.Sprites152.loadsItself(sprite);
                if (own152) {
                    if (!org.kylebeep.legacyconnector.v1_6_4.bridge.Sprites152.load(sprite, name, folder)) continue;
                } else if (!sprite.hasCustomLoader(resources, location)) {
                    if (OWN_PICTURE.get(sprite.getClass())) ownPicture(sprite, domain, path, "textures/" + folder, block ? mipLevels() : 0, resources, out);
                    continue;
                }
                built[1]++;
                // Forge: load() returning false means "loaded, stitch it"; true means the loader skipped the sprite.
                // 1.7.10's Forge reads true as "the loader handled it", 1.6.4's IC2 returns true for a sprite it loaded and false for one it
                // mapped onto another: what counts is whether frames came out.
                // 1.6.4's TextureMap handed loaders the complete path (IC2 cuts "name:2.png" at the colon and keeps the extension); sprites
                // with a hasCustomLoader of their own are 1.7.10 ones, which get the plain name.
                ResourceLocation handed = declaresCustomLoaderCheck(sprite.getClass()) ? location
                        : new ResourceLocation(domain, "textures/" + folder + "/" + path + ".png");
                boolean loaderResult = own152 || sprite.load(resources, handed);
                if (sprite.getFrameCount() == 0 && (loaderResult || aliasOf(sprite) != null)) {
                    // The loader found the same texture already loaded and aliased it (IC2 does for repeated sides): the model
                    // names this sprite, so it gets the same picture.
                    if (SKIPPED.incrementAndGet() <= 8) {
                        LOG.info("Custom loader skipped sprite {} (icon name {}, copied from {}, {} frames, {}x{})", name, sprite.getIconName(),
                                sprite.mcc$copySource == null ? null : sprite.mcc$copySource.getIconName(), sprite.getFrameCount(), sprite.getIconWidth0(), sprite.getIconHeight0());
                    }
                    Built source = done.get(aliasOf(sprite));
                    if (source != null) {
                        String aliasId = sprite.mcc$modernName();
                        int c = aliasId.indexOf(':');
                        String aliasFile = "assets/" + aliasId.substring(0, c) + "/textures/" + aliasId.substring(c + 1) + ".png";
                        out.putIfAbsent(aliasFile, () -> source.png());
                        if (source.meta() != null) out.putIfAbsent(aliasFile + ".mcmeta", () -> source.meta());
                        built[0]++;
                    }
                    continue;
                }
                if (sprite.getFrameCount() == 0) {
                    LOG.warn("Custom loader of sprite {} produced no frames", name);
                    continue;
                }
                int frames = sprite.getFrameCount();
                byte[] bytes = png(strip(sprite));
                String id = sprite.mcc$modernName(); // modern id "ns:blocks/name"
                int idColon = id.indexOf(':');
                String file = "assets/" + id.substring(0, idColon) + "/textures/" + id.substring(idColon + 1) + ".png";
                built[0]++;
                out.putIfAbsent(file, () -> bytes);
                String order = frames > 1 && !own152 ? order(sprite.mcc$animation(), frames) : null;
                byte[] meta = order != null ? order.getBytes(java.nio.charset.StandardCharsets.UTF_8)
                        : frames > 1 ? ("{\"animation\":{\"frametime\":" + (own152 ? 1 : 2) + "}}").getBytes(java.nio.charset.StandardCharsets.UTF_8) : null;
                if (meta != null) out.putIfAbsent(file + ".mcmeta", () -> meta);
                done.put(sprite, new Built(bytes, meta));
            } catch (IOException | RuntimeException | LinkageError e) {
                // The first failure of each kind comes with its stack: the exception alone ("NullPointerException") hides the cause.
                if (FAILURES.add(e.getClass().getName() + ":" + String.valueOf(e.getCause()) + ":" + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : ""))) {
                    LOG.warn("Could not build sprite {} ({})", name, folder, e);
                } else {
                    LOG.warn("Could not build sprite {} ({}): {}", name, folder, e.toString());
                }
            }
        }
        if (built[1] > 0) LOG.info("Built {} of {} custom-loaded {} sprites", built[0], built[1], folder);
        int clear = 0;
        for (var entry : map.mcc$sprites().entrySet()) {
            try {
                if (clearIcon(entry.getKey(), entry.getValue(), folder, resources, out)) clear++;
            } catch (IOException | RuntimeException | LinkageError e) {
                // keeps the missing texture
            }
        }
        if (clear > 0) LOG.info("{} {} icon(s) named as see-through have no texture file: drawn fully transparent", clear, folder);
    }

    /** The last part of an icon name that says the icon is meant to show nothing (an invisible block's or a machine's particle icon). */
    private static final java.util.regex.Pattern CLEAR_NAME =
            java.util.regex.Pattern.compile("(?i)(transparent|transparency|invisible|invis|blank|blankicon|blank_?icon|empty|clear|nothing|fakeair|air)");

    private static volatile byte[] clearPng;

    /**
     * An icon whose name says it is see-through ("chromaticraft:transparent", Botania's "fakeair", "blankicon") but whose file the mod does not
     * ship (ChromatiCraft keeps its transparent.png under icons/, its machines register "chromaticraft:transparent" for particles) gets a fully
     * transparent picture instead of the missing-texture checkerboard: the name states what the mod meant to show.
     */
    private static boolean clearIcon(String name, TextureAtlasSprite sprite, String folder, ModResources resources, Map<String, Supplier<byte[]>> out)
            throws IOException {
        int colon = name.indexOf(':');
        String domain = colon < 0 ? "minecraft" : name.substring(0, colon);
        String path = colon < 0 ? name : name.substring(colon + 1);
        String last = path.substring(path.lastIndexOf('/') + 1);
        if (!CLEAR_NAME.matcher(last).matches()) return false;
        if (sprite.hasCustomLoader(resources, new ResourceLocation(domain, path))) return false;
        if (modTexture(domain, "textures/" + folder + "/" + path + ".png") != null) return false;
        String id = sprite.mcc$modernName();
        int idColon = id.indexOf(':');
        if (idColon < 0) return false;
        String file = "assets/" + id.substring(0, idColon) + "/textures/" + id.substring(idColon + 1) + ".png";
        if (clearPng == null) {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", png);
            clearPng = png.toByteArray();
        }
        byte[] bytes = clearPng;
        return out.putIfAbsent(file, () -> bytes) == null;
    }
}
