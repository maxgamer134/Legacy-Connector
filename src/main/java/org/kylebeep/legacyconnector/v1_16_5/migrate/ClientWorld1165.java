package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.AbstractInt2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.ObjectSets;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * 1.16 client world calls whose shape changed (rendering and client, session mc1165-render, round 3):
 * <ul>
 *   <li>{@code new ClientLevel(connection, data, dimension, DimensionType, viewDistance, profiler, levelRenderer, debug, seed)}: 1.18 added the simulation
 *       distance and 1.18.2 takes the dimension type as a {@code Holder}; the view distance stands in for the simulation distance (1.16 had one distance),
 *       and the type becomes the connection's registered holder (a direct holder for a type the registry does not know, or without a connection: the
 *       fake worlds mods build for previews pass none).</li>
 *   <li>{@code MapRenderer.render/update(..., MapItemSavedData, ...)}: 1.20.5 keys the map textures by {@link MapId}; 1.16 found the texture by the data's own
 *       name. The id is the one the client world holds the data under, else a stable id of the layer's own (negative, so it never meets a real map's).</li>
 * </ul>
 */
public final class ClientWorld1165 {
    private ClientWorld1165() {}

    // ---- ClientLevel constructor (=args token)

    /** {@code =args} token: the 1.16 dimension type as the holder 1.18.2's constructor takes. */
    public static Holder<DimensionType> dimensionHolder(ClientPacketListener connection, DimensionType type) {
        if (connection != null && type != null) {
            try {
                var registry = connection.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE);
                var key = registry.getResourceKey(type);
                if (key.isPresent()) return registry.getHolderOrThrow(key.get());
            } catch (RuntimeException ignored) {
                // a connection without registries yet: the type itself
            }
        }
        return Holder.direct(type);
    }

    // ---- MapRenderer (1.20.5 keys maps by id)

    private static final Map<MapItemSavedData, MapId> OWN_IDS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicInteger NEXT_OWN = new AtomicInteger(-1);

    /** The id the client world holds {@code data} under, else a layer id of its own (negative). */
    public static MapId mapId(MapItemSavedData data) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc != null ? mc.level : null;
        if (level != null && data != null) {
            for (Map.Entry<MapId, MapItemSavedData> e : level.getAllMapData().entrySet()) {
                if (e.getValue() == data) return e.getKey();
            }
        }
        return OWN_IDS.computeIfAbsent(data, d -> new MapId(NEXT_OWN.getAndDecrement()));
    }

    /** {@code MapRenderer.render(poseStack, buffers, data, active, light)} of 1.16. */
    public static void render(MapRenderer renderer, PoseStack poseStack, MultiBufferSource buffers, MapItemSavedData data, boolean active, int light) {
        renderer.render(poseStack, buffers, mapId(data), data, active, light);
    }

    /** {@code MapRenderer.update(data)} of 1.16. */
    public static void update(MapRenderer renderer, MapItemSavedData data) {
        renderer.update(mapId(data), data);
    }

    /**
     * {@code MapRenderer.getMapInstanceIfExists(name)} of 1.16: the texture holder of the map named {@code map_<id>} (1.16 keyed them by the data's name,
     * 1.20.5 by the id), or null when the renderer has none (or the name is not a map's).
     */
    public static MapRenderer.MapInstance getMapInstanceIfExists(MapRenderer renderer, String name) {
        if (name == null || !name.startsWith("map_")) return null;
        try {
            return renderer.maps.get(Integer.parseInt(name.substring(4)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code MapRenderer.getData(instance)} of 1.16: the map data a texture holder draws, null for none. */
    public static MapItemSavedData getData(MapRenderer renderer, MapRenderer.MapInstance instance) {
        return instance != null ? instance.data : null;
    }

    /** {@code ClientLevel.setMapData(data)} of 1.16: the data under the id the world (or the layer) knows it by. */
    public static void setMapData(ClientLevel level, MapItemSavedData data) {
        level.setMapData(mapId(data), data);
    }

    // ---- ClientLevel (round 4)

    /** {@code ClientLevel.setKnownState(pos, state)} of 1.16: a plain block change with the flags 1.16 used (19: update, notify, no rerender). */
    public static void setKnownState(ClientLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 19);
    }

    /**
     * {@code ClientLevel.entitiesById} of 1.16 (1.17 keeps the client's entities in section storage): a read-only view, looked up by id and walked over the
     * entities the client world holds; changing it throws (1.16 mods only read it).
     */
    public static Int2ObjectMap<Entity> entitiesById(ClientLevel level) {
        return new EntityView(level);
    }

    static final class EntityView extends AbstractInt2ObjectMap<Entity> {
        private final ClientLevel level;

        EntityView(ClientLevel level) {
            this.level = level;
        }

        @Override public Entity get(int id) { return level.getEntity(id); }
        @Override public boolean containsKey(int id) { return level.getEntity(id) != null; }
        @Override public int size() { return level.getEntityCount(); }

        @Override
        public ObjectSet<Int2ObjectMap.Entry<Entity>> int2ObjectEntrySet() {
            ObjectArraySet<Int2ObjectMap.Entry<Entity>> entries = new ObjectArraySet<>();
            for (Entity e : level.entitiesForRendering()) entries.add(new BasicEntry<>(e.getId(), e));
            return ObjectSets.unmodifiable(entries);
        }
    }
}
