package org.kylebeep.legacyconnector.core.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * --- ATM8 client gaps
 * The sprites a 1.19.2 {@code TextureAtlasHolder} subclass lists. Until 1.19.2 a holder named its sprites by overriding {@code getResourcesToLoad()}
 * (each id read from {@code textures/<prefix>/<id>.png}, the prefix being the holder's constructor argument, which stage C passes on as the path of
 * the atlas info location); 1.19.3 reads them from the atlas definition file {@code atlases/<info>.json} only and never calls that
 * method, so a translated holder's atlas came out empty and every sprite it hands out was the missing texture (an item list's GUI atlas, pack client
 * run 42: "Created: 16x16x0 ...gui.png-atlas"). A holder whose class still declares {@code getResourcesToLoad()} gets those sprites added to what its
 * atlas definition gives ({@code TextureAtlasHolderLegacySpritesMixin}); every other holder loads exactly as before.
 * --- END ATM8 client gaps
 */
public final class LegacyAtlasSprites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Render");
    private static final Map<Class<?>, Method> LISTERS = new ConcurrentHashMap<>();
    private static final Method NONE;

    static {
        try {
            NONE = Object.class.getMethod("hashCode");
        } catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private LegacyAtlasSprites() {}

    /** The legacy sprite lister of a holder's class: a no-argument {@code getResourcesToLoad()} returning a Stream, declared below {@code stop}; else null. */
    static Method lister(Class<?> cls, Class<?> stop) {
        Method m = LISTERS.computeIfAbsent(cls, c -> {
            for (Class<?> k = c; k != null && k != stop && k != Object.class; k = k.getSuperclass()) {
                try {
                    Method found = k.getDeclaredMethod("getResourcesToLoad");
                    if (Stream.class.isAssignableFrom(found.getReturnType()) && found.trySetAccessible()) return found;
                } catch (NoSuchMethodException ignored) {
                    // not on this class
                }
            }
            return NONE;
        });
        return m == NONE ? null : m;
    }

    /** The ids a holder lists through its legacy lister (in order, no repeats); empty when it has none or the call failed. */
    public static List<Identifier> legacyIds(Object holder, Class<?> stop) {
        Method m = lister(holder.getClass(), stop);
        if (m == null) return List.of();
        Set<Identifier> out = new LinkedHashSet<>();
        try (Stream<?> s = (Stream<?>) m.invoke(holder)) {
            if (s != null) s.forEach(o -> {
                if (o instanceof Identifier id) out.add(id);
            });
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Legacy Connector: the sprites that {} lists could not be read: {}", holder.getClass().getName(), e.toString());
            return List.of();
        }
        return new ArrayList<>(out);
    }

    /**
     * The file 1.19.2 read a listed sprite from: {@code <ns>:textures/<prefix>/<path>.png}, the prefix being the path of the holder's atlas info location
     * (1.19.2 passed the prefix where 1.19.3 passes that location; an item list's {@code jei:slot} is {@code textures/gui/slot.png}). The sprite keeps the
     * id as its name: 1.21.1 looks a holder's sprites up by the id itself.
     */
    public static Identifier textureFile(Identifier id, Identifier info) {
        String prefix = info == null ? "" : info.getPath();
        return id.withPath(p -> "textures/" + (prefix.isEmpty() ? "" : prefix + "/") + p + ".png");
    }

    /**
     * {@code SpriteLoader.loadAndStitch} for a holder: the sprites of its atlas definition plus the ones it lists itself (a listed sprite the definition
     * already has keeps the definition's; a listed file that is missing is skipped, as the definition's own missing files are).
     */
    public static CompletableFuture<SpriteLoader.Preparations> loadAndStitch(SpriteLoader loader, ResourceManager rm, Identifier info, int mip,
            Executor executor, Collection<MetadataSectionSerializer<?>> sections, List<Identifier> listed) {
        return CompletableFuture.supplyAsync(() -> {
            List<Function<SpriteResourceLoader, SpriteContents>> suppliers = new ArrayList<>(SpriteSourceList.load(rm, info).list(rm));
            for (Identifier id : listed) {
                rm.getResource(textureFile(id, info)).ifPresent(res -> suppliers.add(l -> l.loadSprite(id, res)));
            }
            return suppliers;
        }, executor).thenCompose(suppliers -> SpriteLoader.runSpriteSuppliers(SpriteResourceLoader.create(sections), suppliers, executor))
                .thenApply(contents -> loader.stitch(dedupe(contents), mip, executor));
    }

    /** The first sprite of each name (the atlas definition's come first). */
    static List<SpriteContents> dedupe(List<SpriteContents> contents) {
        Set<Identifier> seen = new java.util.HashSet<>();
        List<SpriteContents> out = new ArrayList<>(contents.size());
        for (SpriteContents c : contents) {
            if (seen.add(c.name())) out.add(c);
            else c.close();
        }
        return out;
    }
}
