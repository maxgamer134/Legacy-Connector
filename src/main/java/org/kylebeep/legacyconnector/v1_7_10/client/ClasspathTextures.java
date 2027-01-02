package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.jdk.ResourceCompat;
import org.kylebeep.legacyconnector.core.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy texture references that name a classpath file rather than an asset: {@code new ResourceLocation("/Reika/RotaryCraft/
 * Textures/GUI/dropgui-nei.png")} (domain {@code minecraft}, path with a leading slash and upper case), as Reika's NEI handlers
 * return from {@code getGuiTexture()}. 1.7.10 accepted any string as a location (its resource manager simply found nothing at
 * {@code assets/minecraft//Reika/...}); the modern game rejects the empty path segment in every resource pack, once per pack and
 * per frame. Such a path is read from the mods' class path instead (the loader keeps files outside {@code assets/} at their
 * original names) and registered once as a dynamic texture under {@code legacyconnector:classpath/<normalized path>}; a file that
 * does not exist gets the missing texture under that name, so the lookup is never repeated.
 */
public final class ClasspathTextures {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Textures");
    private static final Map<String, ResourceLocation> LOCATIONS = new ConcurrentHashMap<>();
    /** Locations loaded (or found missing) already; the value is never retried. */
    private static final Set<ResourceLocation> DONE = ConcurrentHashMap.newKeySet();
    /** Locations whose image was found and is registered. */
    private static final Set<ResourceLocation> LOADED = ConcurrentHashMap.newKeySet();
    /** Locations whose image was read from a mod's pack since the last resource reload: a reload that follows at once need not read them again. */
    private static final Set<ResourceLocation> FRESH = ConcurrentHashMap.newKeySet();
    /** Locations waiting for the render thread. */
    private static final Set<ResourceLocation> QUEUED = ConcurrentHashMap.newKeySet();

    private ClasspathTextures() {}

    /** True for a legacy path naming a classpath file (leading slash) rather than an asset of a domain. */
    public static boolean isClasspath(String path) {
        return path != null && path.startsWith("/");
    }

    /** The modern location of a classpath texture path; PNG files are loaded (once, on the render thread). */
    public static ResourceLocation location(String path) {
        ResourceLocation rl = LOCATIONS.computeIfAbsent(path, ClasspathTextures::name);
        if (path.regionMatches(true, path.length() - 4, ".png", 0, 4)) ensure(rl, path);
        return rl;
    }

    /** The class path file {@link #location} gave this name to, as the mod wrote it; null for any other texture. */
    static String pathOf(ResourceLocation rl) {
        if (rl == null || !rl.getNamespace().equals("legacyconnector") || !rl.getPath().startsWith("classpath/")) return null;
        for (var e : LOCATIONS.entrySet()) if (e.getValue().equals(rl)) return e.getKey();
        return null;
    }

    private static ResourceLocation name(String path) {
        ArrayDeque<String> parts = new ArrayDeque<>();
        for (String part : Ids.normalizePath(path).split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                parts.pollLast();
                continue;
            }
            parts.addLast(part);
        }
        String joined = String.join("/", parts);
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "classpath/" + (joined.isEmpty() ? "unnamed" : joined));
    }

    private static void ensure(ResourceLocation rl, String path) {
        ensure(rl, path, null);
    }

    private interface Opener {
        InputStream open() throws Exception;
    }

    private static void ensure(ResourceLocation rl, String path, Opener opener) {
        if (DONE.contains(rl)) return;
        if (!RenderSystem.isOnRenderThread()) {
            if (QUEUED.add(rl)) RenderSystem.recordRenderCall(() -> {
                QUEUED.remove(rl);
                ensure(rl, path, opener);
            });
            return;
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null) return;
        var manager = mc.getTextureManager();
        if (manager == null || !DONE.add(rl)) return;
        // a legacy texture object registered under this name (TextureManager#loadTexture) stays
        if (manager.getTexture(rl, null) != null) {
            LOADED.add(rl);
            return;
        }
        NativeImage image = opener == null ? read(path) : read(path, opener);
        if (opener != null) TextureAlpha.served(rl, image);
        if (image == null) {
            LOG.warn(opener == null ? "A legacy texture names the class path file {}, which no mod contains" : "The mod-served legacy texture {} was not found", path);
            manager.register(rl, MissingTextureAtlasSprite.getTexture());
            return;
        }
        manager.register(rl, new DynamicTexture(image));
        LOADED.add(rl);
        if (opener != null) FRESH.add(rl);
    }

    /**
     * A texture of a domain that a mod serves itself: 1.7.10 mods put their own manager into the resource manager's
     * {@code domainResourceManagers} (DragonAPI's {@code DirectResourceManager} answers {@code custom_path:Reika/...} from the class path),
     * and the game's texture loading asked it. The modern game knows nothing of it, so the image is read through that manager and
     * registered once under {@code legacyconnector:domain/<domain>/<path>}. The same holds for a file the game does not have that a
     * legacy pack has: one a mod added at run time ({@code reloadResourcePack}, {@code defaultResourcePacks}) or a mod's custom pack
     * ({@code getCustomResourcePackClass}: Fisk's Heroes serves its HeroPacks' textures so); 1.7.10 served those at once, the modern
     * game only from its next resource reload. Null when neither applies (an ordinary asset).
     */
    public static ResourceLocation modServed(String domain, String path) {
        if (domain == null || path == null || !path.regionMatches(true, path.length() - 4, ".png", 0, 4)) return null;
        var legacy = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(domain, path);
        Opener opener;
        legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager own = modManager(domain);
        if (own != null) {
            opener = () -> own.getResource(legacy).getInputStream();
        } else {
            legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack pack = legacyPackOnly(domain, path, legacy);
            if (pack == null) return kept(domain + ":" + path);
            opener = () -> pack.getInputStream(legacy);
        }
        String key = domain + ":" + path;
        ResourceLocation rl = LOCATIONS.computeIfAbsent(key, k -> {
            ResourceLocation named = name("/" + Ids.namespace(domain) + "/" + path);
            return ResourceLocation.fromNamespaceAndPath("legacyconnector", "domain/" + named.getPath().substring("classpath/".length()));
        });
        ensure(rl, key, opener);
        return rl;
    }

    /**
     * The texture read earlier from a mod's pack, or null. 1.7.10 kept a loaded texture under its location until the next resource reload, so a mod
     * may load its packs' textures at start and then drop the files (#151: a mod forgets its add-on packs' files when a world starts). That the
     * game has the file says nothing here: it has it through {@code LegacyModPacks}, from the same pack, only until the mod drops it. A resource
     * pack's own picture for it is read into this texture by {@link #forgetDomain} at the reload.
     */
    static ResourceLocation kept(String key) {
        ResourceLocation rl = LOCATIONS.get(key);
        return rl != null && LOADED.contains(rl) ? rl : null;
    }

    /** What a resource reload does with a texture that was read from a mod's pack. */
    enum Reread { KEEP, FROM_PACK, FROM_GAME }

    /**
     * @param packOnly a legacy pack has the file and the game does not
     * @param gamePack the pack the game takes the file from; null when the game does not have it
     * @param fresh read from the mod's pack since the reload before
     */
    static Reread reread(boolean packOnly, String gamePack, boolean fresh) {
        if (packOnly) return Reread.FROM_PACK;
        if (gamePack == null) return Reread.KEEP; // nothing has it any more
        return fresh && gamePack.equals(org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks.CONTAINERS_ID) ? Reread.KEEP : Reread.FROM_GAME;
    }

    /** Test access: {@code key} was read and registered as {@code rl}; {@code gameHas} is what the game answered for it. */
    static void mcc$loadedForTest(String key, ResourceLocation rl, boolean gameHas) {
        LOCATIONS.put(key, rl);
        LOADED.add(rl);
        GAME_HAS.put(key, gameHas);
    }

    /** "domain:path" -> when a texture was last found in no legacy pack the game lacks it from; asked again after {@link #RECHECK_MS}. */
    private static final Map<String, Long> NOT_IN_PACKS = new ConcurrentHashMap<>();
    private static final long RECHECK_MS = 5000;
    /** "domain:path" -> whether the game itself has the file. */
    private static final Map<String, Boolean> GAME_HAS = new ConcurrentHashMap<>();

    /** On while this thread asks the packs. */
    private static final ThreadLocal<Boolean> ASKING_PACKS = new ThreadLocal<>();

    /**
     * The legacy pack that has {@code path} when the game does not (newest first: runtime packs, then mods' custom packs), or null. A pack that looks
     * on the class path itself comes back here for a file the game may have ({@code ResourceCompat}); it is told what the game has, never what the
     * packs have, or the two would ask each other until the stack is full.
     */
    private static legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack legacyPackOnly(String domain, String path,
            legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation legacy) {
        String key = domain + ":" + path;
        Long missed = NOT_IN_PACKS.get(key);
        if (missed != null && System.currentTimeMillis() - missed < RECHECK_MS || ASKING_PACKS.get() != null) return null;
        ASKING_PACKS.set(true);
        try {
            boolean gameHas = GAME_HAS.computeIfAbsent(key, k -> {
                var mc = net.minecraft.client.Minecraft.getInstance();
                // a 1.4.7 sheet bound as "/eloraam/machine/machine1.png" is "minecraft:/eloraam/...": without its leading slash, as
                // TextureLocations.modern reads it (the packs log "Invalid segment ''" for a path that starts with one)
                ResourceLocation rl = gameLocation(domain, path);
                return mc == null || rl == null || mc.getResourceManager().getResource(rl).isPresent();
            });
            if (gameHas) return null;
            var game = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager();
            if (game instanceof legacyconnector.v1_7_10.net.minecraft.client.resources.SimpleReloadableResourceManager s
                    && s.mcc$added(domain) instanceof legacyconnector.v1_7_10.net.minecraft.client.resources.FallbackResourceManager packs) {
                var found = packs.mcc$packWith(legacy);
                if (found != null) return found;
            }
            var added = LegacyResourcePacks.injected();
            for (int i = added.size() - 1; i >= 0; i--) {
                try {
                    if (added.get(i).resourceExists(legacy)) return added.get(i);
                } catch (RuntimeException | LinkageError ignored) {
                    // a broken pack serves nothing
                }
            }
            var custom = org.kylebeep.legacyconnector.v1_7_10.LegacyModPacks.customPackWith(legacy);
            if (custom != null) return custom;
        } catch (RuntimeException | LinkageError e) {
            return null; // no legacy client (server, or before it exists)
        } finally {
            ASKING_PACKS.remove();
        }
        NOT_IN_PACKS.put(key, System.currentTimeMillis());
        return null;
    }

    private static ResourceLocation gameLocation(String domain, String path) {
        String p = Ids.normalizePath(path);
        while (p.startsWith("/")) p = p.substring(1);
        return ResourceLocation.tryBuild(Ids.namespace(domain), p);
    }

    private static volatile int generation;

    /** Changes whenever a served texture's answer may have changed: a modern location remembered for a legacy one is asked again. */
    public static int generation() {
        return generation;
    }

    /**
     * A resource reload (F3+T, the resource pack screen): which files the game has is asked again, so a pack switched on or off since counts,
     * and textures read from legacy packs are read again (1.7.10 loaded every texture anew).
     */
    public static void reloaded() {
        GAME_HAS.clear();
        NOT_IN_PACKS.clear();
        generation++;
        Set<String> domains = new java.util.HashSet<>();
        for (String key : LOCATIONS.keySet()) {
            int colon = key.indexOf(':');
            if (colon > 0 && !key.startsWith("/")) domains.add(key.substring(0, colon)); // the others are class path files of mod jars
        }
        domains.forEach(ClasspathTextures::forgetDomain);
    }

    /** Test access: the answer to "does the game have this file" that is remembered for {@code key}, or null. */
    static Boolean mcc$gameHas(String key) {
        return GAME_HAS.get(key);
    }

    /**
     * A pack was added to {@code domain} at run time: the game is asked again which files it has, and the domain's textures that were
     * read from packs already are read again, under the same names (legacy locations keep the modern name they map to), from the packs
     * as they are now (a reloaded pack's edited files), or from the game when it has them now (a resource pack's own picture).
     */
    public static void forgetDomain(String domain) {
        String prefix = domain + ":";
        generation++;
        GAME_HAS.keySet().removeIf(k -> k.startsWith(prefix));
        NOT_IN_PACKS.keySet().removeIf(k -> k.startsWith(prefix));
        for (var e : LOCATIONS.entrySet()) {
            if (!e.getKey().startsWith(prefix) || !DONE.contains(e.getValue())) continue;
            String path = e.getKey().substring(prefix.length());
            ResourceLocation rl = e.getValue();
            RenderSystem.recordRenderCall(() -> {
                var legacy = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(domain, path);
                if (modManager(domain) != null) return; // a mod's own manager: it answers as before
                boolean fresh = FRESH.remove(rl);
                var pack = legacyPackOnly(domain, path, legacy);
                var mc = net.minecraft.client.Minecraft.getInstance();
                if (mc == null || mc.getTextureManager() == null) return;
                ResourceLocation inGame = pack == null ? gameLocation(domain, path) : null;
                var game = inGame == null ? null : mc.getResourceManager().getResource(inGame).orElse(null);
                Reread from = reread(pack != null, game == null ? null : game.sourcePackId(), fresh);
                if (from == Reread.KEEP) return;
                mc.getTextureManager().release(rl); // the name is the layer's own: the image read before goes
                DONE.remove(rl);
                LOADED.remove(rl);
                ensure(rl, e.getKey(), from == Reread.FROM_PACK ? () -> pack.getInputStream(legacy) : game::open);
                if (from == Reread.FROM_GAME) FRESH.remove(rl); // perhaps a resource pack's picture: read again when that pack is switched off
            });
        }
    }

    /** The manager a mod installed for {@code domain}, or null (none, or one of the layer's own per-domain managers). */
    private static legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager modManager(String domain) {
        try {
            var game = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager();
            if (!(game instanceof legacyconnector.v1_7_10.net.minecraft.client.resources.SimpleReloadableResourceManager s)) return null;
            Object own = s.mcc$added(domain);
            if (own == game || own instanceof legacyconnector.v1_7_10.net.minecraft.client.resources.FallbackResourceManager) return null;
            return own instanceof legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager m ? m : null;
        } catch (RuntimeException | LinkageError e) {
            return null; // no legacy client (server, or before it exists)
        }
    }

    /** The class path file {@code path} names (a texture pack's {@code getResourceAsStream}), or null. */
    public static InputStream open(String path) {
        String name = path;
        while (name.startsWith("/")) name = name.substring(1);
        ClassLoader[] loaders = {Thread.currentThread().getContextClassLoader(), ClasspathTextures.class.getClassLoader()};
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            InputStream in = ResourceCompat.getResourceAsStream(loader, name);
            if (in != null) return in;
        }
        return null;
    }

    private static NativeImage read(String path, Opener opener) {
        try (InputStream in = opener.open()) {
            return in == null ? null : NativeImage.read(in);
        } catch (Exception e) {
            LOG.warn("Reading the legacy texture {} failed: {}", path, e.toString());
            return null;
        }
    }

    private static NativeImage read(String path) {
        String name = path;
        while (name.startsWith("/")) name = name.substring(1);
        ClassLoader[] loaders = {Thread.currentThread().getContextClassLoader(), ClasspathTextures.class.getClassLoader()};
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            try (InputStream in = ResourceCompat.getResourceAsStream(loader, name)) {
                if (in != null) return NativeImage.read(in);
            } catch (Exception e) {
                LOG.warn("Reading the legacy texture {} failed: {}", path, e.toString());
                return null;
            }
        }
        // jar mods rewrote the game's armour renderer to read their armour from a folder of their own, and left /armor/ empty
        if (!name.startsWith("armor/")) return null;
        java.nio.file.Path moved = only(name.substring(name.lastIndexOf('/') + 1), translatedRoots());
        if (moved == null) return null;
        try (InputStream in = java.nio.file.Files.newInputStream(moved)) {
            LOG.info("No mod holds {}; {} of a legacy mod is drawn instead", path, moved);
            return NativeImage.read(in);
        } catch (Exception e) {
            LOG.warn("Reading the legacy texture {} failed: {}", path, e.toString());
            return null;
        }
    }

    private static java.util.List<java.nio.file.Path> translatedRoots() {
        var mods = net.neoforged.fml.ModList.get();
        if (mods == null) return java.util.List.of();
        // provenance.json is written into every translated jar by the loader
        return mods.getModFiles().stream().map(info -> info.getFile().getSecureJar().getRootPath())
                .filter(root -> java.nio.file.Files.isRegularFile(root.resolve("META-INF/legacyconnector/provenance.json"))).toList();
    }

    /** The one file of that name under the roots; null when there is none, or several which nothing tells apart. */
    static java.nio.file.Path only(String file, java.util.List<java.nio.file.Path> roots) {
        java.util.List<java.nio.file.Path> found = new java.util.ArrayList<>();
        for (java.nio.file.Path root : roots) {
            try (var all = java.nio.file.Files.walk(root)) {
                all.filter(p -> p.getFileName() != null && p.getFileName().toString().equals(file)).limit(2).forEach(found::add);
            } catch (java.io.IOException e) {
                LOG.warn("Looking for {} failed: {}", file, e.toString());
            }
        }
        return found.size() == 1 ? found.get(0) : null;
    }
}
