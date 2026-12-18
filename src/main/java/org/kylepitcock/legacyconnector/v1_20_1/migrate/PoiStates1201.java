package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@code PoiType.TYPE_BY_STATE} of 1.16 to 1.18 ({@code Map<BlockState, PoiType>}, read by reflection: Apotheosis 1.16.5 maps the fletching table's
 * state to the fletcher's POI). 1.21.1 keeps the map in {@code PoiTypes} as {@code Map<BlockState, Holder<PoiType>>}, NeoForge's
 * {@code GameData.getBlockStatePointOfInterestTypeMap()} (the same map {@code PoiTypes.forState} reads). This is a live view of it in the old shape:
 * reads unwrap the holder, writes wrap the POI type in its registry holder (a holder or a registry key of one is taken as is), so a write reaches the
 * game, and registry overrides that rebind the POI holders show through.
 */
public final class PoiStates1201 extends AbstractMap<BlockState, Object> {
    public static final PoiStates1201 VIEW = new PoiStates1201();

    private PoiStates1201() {}

    private static Map<BlockState, Holder<PoiType>> backing() {
        return net.neoforged.neoforge.registries.GameData.getBlockStatePointOfInterestTypeMap();
    }

    /** The registry holder of a value a 1.16 mod puts: a {@code PoiType}, a holder of one, or the registry key of one; null when it is none. */
    @SuppressWarnings("unchecked")
    static Holder<PoiType> holder(Object value) {
        if (value instanceof Holder<?> h && h.value() instanceof PoiType) return (Holder<PoiType>) h;
        if (value instanceof ResourceKey<?> key && key.isFor(net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE)) {
            return BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolder((ResourceKey<PoiType>) key).orElse(null);
        }
        if (value instanceof PoiType poi) return BuiltInRegistries.POINT_OF_INTEREST_TYPE.wrapAsHolder(poi);
        return null;
    }

    private static PoiType unwrap(Holder<PoiType> h) {
        return h == null ? null : h.value();
    }

    @Override
    public PoiType get(Object key) {
        return unwrap(backing().get(key));
    }

    @Override
    public boolean containsKey(Object key) {
        return backing().containsKey(key);
    }

    /** Takes a value of any of the shapes {@link #holder} takes (the value type is Object so the erased {@code Map.put} of mod code casts nothing). */
    @Override
    public PoiType put(BlockState state, Object value) {
        Holder<PoiType> h = holder(value);
        if (h == null) throw new IllegalArgumentException("Legacy Connector: not a point of interest type: " + value);
        return unwrap(backing().put(state, h));
    }

    @Override
    public PoiType remove(Object key) {
        return unwrap(backing().remove(key));
    }

    @Override
    public int size() {
        return backing().size();
    }

    @Override
    public Set<Entry<BlockState, Object>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<BlockState, Object>> iterator() {
                Iterator<Entry<BlockState, Holder<PoiType>>> it = backing().entrySet().iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    @Override
                    public Entry<BlockState, Object> next() {
                        Entry<BlockState, Holder<PoiType>> e = it.next();
                        return new Entry<BlockState, Object>() {
                            @Override
                            public BlockState getKey() {
                                return e.getKey();
                            }

                            @Override
                            public Object getValue() {
                                return unwrap(e.getValue());
                            }

                            @Override
                            public Object setValue(Object value) {
                                Holder<PoiType> h = holder(value);
                                if (h == null) throw new IllegalArgumentException("Legacy Connector: not a point of interest type: " + value);
                                return unwrap(e.setValue(h));
                            }
                        };
                    }

                    @Override
                    public void remove() {
                        it.remove();
                    }
                };
            }

            @Override
            public int size() {
                return backing().size();
            }
        };
    }
}
