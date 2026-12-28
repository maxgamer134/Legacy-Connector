package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;

/**
 * The baked model map of {@code ModelEvent.ModifyBakingResult} / {@code BakingCompleted} as 1.20.1 had it ({@code Map<Identifier, BakedModel>}, keyed by
 * model locations): a LIVE view of NeoForge's {@code Map<ModelResourceLocation, BakedModel>}. Nothing is copied; writes go through to the real map.
 *
 * <p>Keys (see {@link ModelLocationCompat} for the mapping): iteration yields {@link LegacyModelResourceLocation}s for models with a variant and plain
 * {@link Identifier}s for standalone ones; {@code get}/{@code containsKey}/{@code remove} take a legacy location (exact variant), a plain location
 * (the standalone model, else the {@code inventory} variant: lookups only) or a record. {@code put} with a plain location writes the standalone entry.
 */
public final class LegacyModelMap extends AbstractMap<Identifier, BakedModel> {
    private final Map<ModelResourceLocation, BakedModel> real;
    /** Told of every write: the BakingCompleted map's writes reach the block-state cache (BakedStateModels1201). */
    private final Runnable onWrite;

    public LegacyModelMap(Map<ModelResourceLocation, BakedModel> real) {
        this(real, null);
    }

    public LegacyModelMap(Map<ModelResourceLocation, BakedModel> real, Runnable onWrite) {
        this.real = real;
        this.onWrite = onWrite;
    }

    private void written() {
        if (onWrite != null) onWrite.run();
    }

    /** The record a lookup of this key finds in the real map, or null when there is none. */
    private ModelResourceLocation find(Object key) {
        ModelResourceLocation m = ModelLocationCompat.modern(key);
        if (m == null) return null;
        if (real.containsKey(m)) return m;
        ModelResourceLocation side = ModelLocationCompat.sideLoaded(m);
        if (side != null && real.containsKey(side)) return side;
        if (!(key instanceof LegacyModelResourceLocation) && !(key instanceof ModelResourceLocation) && key instanceof Identifier r) {
            ModelResourceLocation inv = ModelResourceLocation.inventory(m.id());
            if (real.containsKey(inv)) return inv;
        }
        return null;
    }

    @Override
    public BakedModel get(Object key) {
        ModelResourceLocation m = find(key);
        return m == null ? null : real.get(m);
    }

    @Override
    public boolean containsKey(Object key) {
        return find(key) != null;
    }

    @Override
    public BakedModel put(Identifier key, BakedModel value) {
        ModelResourceLocation m = ModelLocationCompat.written(real, key);
        if (m == null) throw new NullPointerException("model location");
        written();
        return real.put(m, value);
    }

    @Override
    public BakedModel remove(Object key) {
        ModelResourceLocation m = find(key);
        if (m == null) return null;
        written();
        return real.remove(m);
    }

    @Override
    public void clear() {
        written();
        real.clear();
    }

    @Override
    public int size() {
        return real.size();
    }

    @Override
    public boolean isEmpty() {
        return real.isEmpty();
    }

    @Override
    public Set<Entry<Identifier, BakedModel>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<Identifier, BakedModel>> iterator() {
                Iterator<Entry<ModelResourceLocation, BakedModel>> it = real.entrySet().iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    @Override
                    public Entry<Identifier, BakedModel> next() {
                        Entry<ModelResourceLocation, BakedModel> e = it.next();
                        return new Entry<>() {
                            private final Identifier key = ModelLocationCompat.legacy(e.getKey());

                            @Override
                            public Identifier getKey() {
                                return key;
                            }

                            @Override
                            public BakedModel getValue() {
                                try {
                                    return e.getValue();
                                } catch (RuntimeException failed) {
                                    traceOnce(key, failed);
                                    throw failed;
                                }
                            }

                            @Override
                            public BakedModel setValue(BakedModel value) {
                                written();
                                return e.setValue(value);
                            }

                            @Override
                            public boolean equals(Object o) {
                                return o instanceof Map.Entry<?, ?> x && key.equals(x.getKey()) && java.util.Objects.equals(getValue(), x.getValue());
                            }

                            @Override
                            public int hashCode() {
                                return key.hashCode() ^ java.util.Objects.hashCode(getValue());
                            }

                            @Override
                            public String toString() {
                                return key + "=" + getValue();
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
                return real.size();
            }

            @Override
            public void clear() {
                real.clear();
            }
        };
    }

    private static final java.util.Set<String> TRACED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A model that fails to load while a legacy mod walks the model registry: a lazy registry (ModernFix's dynamic resources) logs only the message, so
     * the stack is logged here once per failure site (exception type and first frame); the failure still goes to the caller unchanged.
     */
    static void traceOnce(Object key, RuntimeException failed) {
        StackTraceElement[] st = failed.getStackTrace();
        String site = failed.getClass().getName() + "@" + (st.length > 0 ? st[0] : "?");
        if (TRACED.size() < 64 && TRACED.add(site)) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Models").warn("Model {} failed to load while a legacy mod read the model registry (stack logged once per failure site)", key, failed);
        }
    }
}
