package org.kylebeep.legacyconnector.v1_19_2.client.model;

import com.google.gson.JsonElement;
import java.io.Reader;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.UnlistedListing1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client assets of a 1.18.2/1.19.2 pack that answers by id but does not list them. Up to 1.19.2 the game loaded each blockstate and model by
 * id ({@code getResource}) from the top pack that had it; 1.20 builds its blockstate and model maps by listing the {@code blockstates} and
 * {@code models} folders. A mod pack class whose {@code getResources} lists nothing for client assets (a runtime-generated pack that only lists
 * data) then had all its blockstates and models missing, and a file it put over a mod jar's (a template the jar ships) lost to the jar's. The
 * maps the model loaders read are wrapped: for a file one of those 1.19.2 pack classes has, the entry is read from the resource stack in pack
 * order, as if that pack had listed it; everything else is the listed entry (a 1.21.1 pack lists all it has). Mixin:
 * {@code ModelManagerUnlistedAssetsMixin}.
 */
public final class UnlistedAssets1192 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models");

    private UnlistedAssets1192() {
    }

    /** Block models: the top pack's model of a file an unlisted 1.19.2 pack has, else the listed one. */
    public static Map<Identifier, BlockModel> models(Map<Identifier, BlockModel> listed, ResourceManager resources) {
        List<PackResources> packs = unlistedPacks(resources);
        if (packs.isEmpty()) return listed;
        return new Fallback<>(listed, file -> !UnlistedListing1192.serves(packs, file) ? null : resources.getResource(file).map(r -> {
            try (Reader reader = r.openAsReader()) {
                return BlockModel.fromStream(reader);
            } catch (Exception e) {
                LOG.error("Failed to load model {} from pack {}", file, r.sourcePackId(), e);
                return null;
            }
        }).orElse(null));
    }

    /** Blockstate files: the whole stack of a file an unlisted 1.19.2 pack has, else the listed one. */
    public static Map<Identifier, List<BlockStateModelLoader.LoadedJson>> blockStates(
            Map<Identifier, List<BlockStateModelLoader.LoadedJson>> listed, ResourceManager resources) {
        List<PackResources> packs = unlistedPacks(resources);
        if (packs.isEmpty()) return listed;
        return new Fallback<>(listed, file -> {
            if (!UnlistedListing1192.serves(packs, file)) return null;
            List<BlockStateModelLoader.LoadedJson> out = new ArrayList<>();
            for (Resource r : resources.getResourceStack(file)) {
                try (Reader reader = r.openAsReader()) {
                    JsonElement json = GsonHelper.parse(reader);
                    out.add(new BlockStateModelLoader.LoadedJson(r.sourcePackId(), json));
                } catch (Exception e) {
                    LOG.error("Failed to load blockstate {} from pack {}", file, r.sourcePackId(), e);
                }
            }
            return out.isEmpty() ? null : List.copyOf(out);
        });
    }

    /** The resource manager's 1.18.2/1.19.2 mod pack classes. */
    static List<PackResources> unlistedPacks(ResourceManager resources) {
        List<PackResources> out = new ArrayList<>();
        resources.listPacks().forEach(pack -> {
            if (pack instanceof PackResources1192.Listing || pack instanceof PackResources1192.Listing1182) out.add(pack);
        });
        return out;
    }

    static boolean isLegacy(Resource resource) {
        return resource.source() instanceof PackResources1192.Listing || resource.source() instanceof PackResources1192.Listing1182;
    }

    /** A read view: a cached load by id where it gives one (misses cached too), else the listed map; iteration covers the listed entries only. */
    static final class Fallback<V> extends AbstractMap<Identifier, V> {
        private static final Object NONE = new Object();
        private final Map<Identifier, V> listed;
        private final java.util.function.Function<Identifier, V> load;
        private final Map<Identifier, Object> loaded = new ConcurrentHashMap<>();

        Fallback(Map<Identifier, V> listed, java.util.function.Function<Identifier, V> load) {
            this.listed = listed;
            this.load = load;
        }

        @Override
        @SuppressWarnings("unchecked")
        public V get(Object key) {
            if (!(key instanceof Identifier file)) return listed.get(key);
            Object found = loaded.computeIfAbsent(file, f -> {
                V value = load.apply(f);
                return value == null ? NONE : value;
            });
            return found == NONE ? listed.get(key) : (V) found;
        }

        @Override
        public V getOrDefault(Object key, V fallback) {
            V v = get(key);
            return v != null ? v : fallback;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Set<Entry<Identifier, V>> entrySet() {
            return listed.entrySet();
        }

        @Override
        public int size() {
            return listed.size();
        }
    }
}
