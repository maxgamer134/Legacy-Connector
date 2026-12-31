package legacyconnector.v1_20_1.net.minecraftforge.registries;

import com.mojang.serialization.Codec;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.ITagManager;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Forge 1.20.1's concrete registry class (mods cast {@code ForgeRegistries.X} to it for the numeric ids). The facade is {@link ForgeRegistryWrapper}. */
public abstract class ForgeRegistry<V> implements IForgeRegistryInternal<V>, IForgeRegistryModifiable<V> {
    /** Forge's log marker for registry messages (mods log their own registry lines with it). */
    public static final org.apache.logging.log4j.Marker REGISTRIES = org.apache.logging.log4j.MarkerManager.getMarker("REGISTRIES");

    /** Whether this is the enchantments' handle: 1.20.1 had vanilla's, native mods' and legacy mods' in it, the layer's registry holds the last alone. */
    private boolean mcc$enchantments() {
        return ((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY;
    }

    /**
     * The number an entry travels under in a packet ({@code FriendlyByteBuf.writeRegistryIdUnsafe}), -1 for a stranger. Enchantments: the number in the
     * world's registry, which the client has from the server. The layer's registry gave -1 for each vanilla one, the client read null, and a packet with a
     * map of enchantments (Tinkers' modifiers) failed there as a whole: the client never had what it carried.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public final int mcc$wireId(V value) {
        return mcc$enchantments() ? ((Registry) org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.enchantmentRegistry()).getId(value)
                : org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryNumbers1201.of(mcc$wireRegistry(), mcc$key(), mcc$raw(value));
    }

    /** The entry a number of {@link #mcc$wireId} stands for, or null. */
    @SuppressWarnings("unchecked")
    public final V mcc$byWireId(int id) {
        return mcc$enchantments() ? (V) (Object) org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.enchantmentRegistry().byId(id) : mcc$legacy(mcc$wireRegistry().byId(id));
    }

    /** The registry a packet's numbers belong to: this one's, or while no world is known here the one the running call brought along. */
    private Registry<V> mcc$wireRegistry() {
        Registry<V> r = mcc$registryOrNull();
        return r != null ? r : org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries().registry(mcc$key()).orElseGet(this::mcc$registry);
    }

    public int getID(V value) {
        if (mcc$enchantments()) return value == null ? -1 : mcc$wireId(value);
        Registry<V> r = mcc$registryOrNull();
        // a data-driven world generation registry before any world: the number among mods' entries so far (-1 for the game's)
        if (r == null) return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.idBeforeWorld(mcc$key(), mcc$raw(value));
        int id = org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryNumbers1201.of(r, mcc$key(), mcc$raw(value));
        if (id != -1) return id;
        V none = org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultEntry(r); // an unknown or null value: the number of the default entry, as Forge 40 and 47
        return none == null ? -1 : r.getId(none);
    }

    public int getID(ResourceLocation key) {
        if (mcc$enchantments()) return getID(getValue(key));
        V v = mcc$get(mcc$registry(), key);
        return v == null ? -1 : mcc$registry().getId(v);
    }

    public V getValue(int id) {
        if (mcc$enchantments()) return mcc$byWireId(id);
        if (mcc$beforeWorld()) return getValue(getKey(id));
        V v = mcc$byId(mcc$registry(), id);
        return v == null ? null : mcc$legacy(v);
    }

    /** Forge 36's tag folder of this registry ({@code RegistryBuilder.tagFolder}), or null when it was given none. */
    public String getTagFolder() {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.TagFolders1165.folder(mcc$key());
    }

    /** Whether this is a data-driven world generation registry before any world: its numbers are those {@link #getID(Object)} gives the mods' entries then. */
    private boolean mcc$beforeWorld() {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.isStandInKey(mcc$key()) && mcc$registryOrNull() == null;
    }

    public ResourceLocation getKey(int id) {
        if (mcc$enchantments()) return getKey(mcc$byWireId(id));
        if (mcc$beforeWorld()) return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.keyBeforeWorld(mcc$key(), id);
        V v = mcc$byId(mcc$registry(), id);
        return v == null ? null : mcc$registry().getKey(v);
    }

    /** {@code ForgeRegistry.addAlias(old, new)}: NeoForge keeps the aliases in the registry itself. */
    public void addAlias(ResourceLocation from, ResourceLocation to) {
        mcc$registry().addAlias(from, to);
    }

    /** The vanilla registry, or null while a data-driven one has no world to answer from. */
    protected Registry<V> mcc$registryOrNull() {
        try {
            return mcc$registry();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    /** {@link #mcc$registryOrNull}; for the biomes before any world what mods registered so far and the game's own, as {@code ForgeRegistries.BIOMES} held them up to 1.19.2. */
    @SuppressWarnings("unchecked")
    private Registry<V> mcc$listed() {
        Registry<V> r = mcc$registryOrNull();
        return r == null && ((Object) mcc$key()) == net.minecraft.core.registries.Registries.BIOME
                && org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.biomesInRegistry(org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor())
                ? (Registry<V>) org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("BIOME") : r;
    }

    // Forge's ForgeRegistry declares the queries itself: mixins that shadow or inject into them (getValues, getKey, isEmpty) look for them in this class
    public boolean containsKey(ResourceLocation k) {
        k = mcc$currentBiomeName(k);
        if (mcc$particles() && org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.byOldName(k) != null) return true;
        if (mcc$view() != null) return getRaw(k) != null;
        // enchantments: a vanilla or native one (data-driven in 1.21.1, never in the legacy registry) is known when getValue finds it, as on 1.20.1 where
        // they shared one registry; a loot function checking containsKey before getValue rejected every vanilla enchantment
        if (k != null && ((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) return getValue(k) != null;
        Registry<V> r = mcc$registryOrNull();
        // an alias (a Forge id NeoForge renamed, registered by ForgeIds1201) answers like the id it stands for, as Forge's registry did. Followed with
        // resolve, never get(k) != null: a defaulted registry (items, blocks, fluids, entity types) answers an unknown id with its default, and every
        // id then looked taken (mods that register a block item for each of their blocks the item registry lacks registered none)
        if (r == null) {
            // a data-driven world generation registry before any world (a mod checking a biome at registration): mods' entries so far and the game's own
            Boolean known = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.containsBeforeWorld(mcc$key(), k);
            if (known != null && known) return true;
            if (k != null && org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.beforeWorld(mcc$key(), k) != null) return true;
        } else if (k != null && (r.containsKey(k) || r.containsKey(r.resolve(k)))) {
            return true;
        }
        // a vanilla or native enchantment (data-driven in 1.21.1): known when the registries of the running reload or server have it, as getValue reads it
        return k != null && ((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY
                && org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.lookupLegacy(
                        (ResourceLocation) org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.renamedEnchantmentId(k)) != null;
    }

    public boolean containsValue(V value) {
        Registry<V> r = mcc$listed();
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.registeredName(mcc$key(), value) != null) return true;
        if (r == null || value == null) return false;
        if (mcc$particles() && org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.oldName(value) != null) return true;
        V raw = mcc$raw(value);
        // getKey answers the default's id for a stranger (items, blocks, fluids, entity types); Forge asked the names it had
        return r.getResourceKey(raw).isPresent() && (mcc$view() == null || mcc$legacy(raw) != null);
    }

    public boolean isEmpty() {
        if (mcc$view() != null) return getValues().isEmpty();
        Registry<V> r = mcc$listed();
        return r == null || r.keySet().isEmpty();
    }

    @SuppressWarnings("unchecked")
    /** A vanilla biome asked for under the name it had before 1.18 ({@code minecraft:mountains}): the name it has now. */
    private ResourceLocation mcc$currentBiomeName(ResourceLocation k) {
        if (k == null || ((Object) mcc$key()) != net.minecraft.core.registries.Registries.BIOME) return k;
        ResourceLocation now = org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165.currentName(k);
        return now == null ? k : now;
    }

    public V getValue(ResourceLocation k) {
        k = mcc$currentBiomeName(k);
        if (mcc$particles()) {
            Object old = org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.byOldName(k);
            if (old != null) return (V) old;
        }
        Registry<V> r = mcc$registryOrNull();
        // a data-driven world generation registry before any world (a mod reading a biome at registration): mods' entries so far and the game's own
        if (r == null && k != null) {
            Object early = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.getBeforeWorld(mcc$key(), k);
            if (early == null) early = org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.beforeWorld(mcc$key(), k);
            if (early == null) early = org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.beforeWorld(mcc$key(), getDefaultKey());
            if (early != null) return (V) early;
        }
        V v = r == null ? null : mcc$get(r, k);
        if (v != null && mcc$view() != null) return mcc$legacy(v);
        if (v == null && ((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) {
            // a vanilla or native enchantment: data-driven in 1.21.1, read from the registries of the running reload (recipes parse before any server exists);
            // under its 1.21.1 name when 1.21 renamed it (sweeping)
            k = (ResourceLocation) org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.renamedEnchantmentId(k);
            @SuppressWarnings("unchecked")
            V found = (V) org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.lookupLegacy(k);
            // no world yet (a mod's setup or config parse): a stand-in bound to the world's entry once one exists
            if (found == null) found = (V) org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.deferred(k);
            return found;
        }
        return v;
    }

    /**
     * Forge 36-47's {@code getRaw(key)}: the entry, or null when there is none; unlike {@link #getValue(ResourceLocation)} never the default of a
     * defaulted registry (air, pig), so a mod's "unknown id" check still sees the miss.
     */
    public V getRaw(ResourceLocation k) {
        if (k == null) return null;
        Registry<V> r = mcc$registryOrNull();
        if (r != null && org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultKey(r) != null && !org.kylebeep.legacyconnector.core.host.HostRegistries.has(r, k)) return null;
        if (r == null && org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.droppedDefault(mcc$key()) != null && !containsKey(k)) return null;
        return getValue(k);
    }

    /** Forge 36-47's {@code getRaw(id)}: the entry of a numeric id; for an unknown one the default entry, null in a registry without one. */
    public V getRaw(int id) {
        if (mcc$enchantments()) return mcc$byWireId(id);
        Registry<V> r = mcc$registryOrNull();
        V v = r == null ? null : mcc$byId(r, id);
        return v == null ? null : mcc$legacy(v);
    }

    /**
     * {@code registry.get(id)} as Forge's registry answered it: the entry, else the registry's default entry, else null. A 1.21.1 defaulted registry
     * whose default id has no entry threw on every absent name ("this.defaultValue is null"): mods declared a default id they never registered as a
     * "none" marker (Forbidden Arcanus' modifiers, read for every item name; the integrated server stopped at start).
     */
    static <V> V mcc$get(Registry<V> r, ResourceLocation k) {
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultKey(r) == null) return r.get(k);
        Optional<V> v = k == null ? Optional.empty() : r.getOptional(k);
        return v.isPresent() ? v.get() : org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultEntry(r);
    }

    /** {@code registry.byId(id)} as {@link #mcc$get}: the entry, else the default entry, else null. */
    static <V> V mcc$byId(Registry<V> r, int id) {
        if (org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultKey(r) == null) return r.byId(id);
        Optional<? extends net.minecraft.core.Holder<V>> h = r.getHolder(id);
        if (h.isPresent() && h.get().isBound()) return h.get().value();
        return org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultEntry(r);
    }

    public ResourceLocation getKey(V value) {
        if (mcc$particles()) {
            ResourceLocation old = org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.oldName(value);
            if (old != null) return old;
        }
        Registry<V> r = mcc$registryOrNull();
        ResourceLocation standIn = org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.of(r, value);
        if (standIn != null) return standIn;
        // paintings and banner patterns: the mod's object is not the one a world reads from the written data
        ResourceLocation inCode = org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.registeredName(mcc$key(), value);
        if (inCode != null) return inCode;
        ResourceLocation id = r == null || value == null ? null : r.getKey(mcc$raw(value));
        // a wrapper of a data-driven (vanilla or native) enchantment is not an entry of the legacy registry: its own id answers
        if (id == null && value instanceof org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment e) return e.wrappedId();
        // a data-driven world generation registry before any world: a mod's entry registered in code so far (the reverse of getValue)
        if (id == null && r == null && value != null) id = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.keyBeforeWorld(mcc$key(), mcc$raw(value));
        if (id == null && r == null) id = org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.gameNameBeforeWorld(mcc$key(), value);
        // a value the registry does not know, null included: the default id (ForgeRegistry.getKey of 1.18.2 to 1.20.1), so a mod's save never meets null
        return id != null ? id : getDefaultKey();
    }

    public ResourceLocation getDefaultKey() {
        Registry<V> r = mcc$registryOrNull();
        // a data-driven registry without a world yet has its default all the same (paintings: kebab)
        return r != null ? org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.defaultKey(r)
                : org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.droppedDefault(mcc$key());
    }

    public Optional<ResourceKey<V>> getResourceKey(V value) {
        Registry<V> r = mcc$registryOrNull();
        if (value == null) return Optional.empty();
        if (mcc$particles()) {
            ResourceLocation old = org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.oldName(value);
            if (old != null) return Optional.of(ResourceKey.create(getRegistryKey(), old));
        }
        ResourceLocation standIn = org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.of(r, value);
        if (standIn != null) return Optional.of(ResourceKey.create(getRegistryKey(), standIn));
        ResourceLocation inCode = org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.registeredName(mcc$key(), value);
        if (inCode != null) return Optional.of(ResourceKey.create(getRegistryKey(), inCode));
        if (r != null) return r.getResourceKey(mcc$raw(value));
        // a data-driven world generation registry before any world: a mod's entry registered in code so far (Forge 40 answered from its registry)
        ResourceLocation id = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.keyBeforeWorld(mcc$key(), mcc$raw(value));
        if (id == null) id = org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.gameNameBeforeWorld(mcc$key(), value);
        return id == null ? Optional.empty() : Optional.of(ResourceKey.create(getRegistryKey(), id));
    }

    public Set<ResourceLocation> getKeys() {
        if (mcc$particles()) {
            Set<ResourceLocation> names = new java.util.LinkedHashSet<>();
            for (V v : getValues()) names.add(getKey(v));
            return Collections.unmodifiableSet(names);
        }
        // enchantments: vanilla's and native ones too, as 1.20.1 listed them (LegacyEnchantments.all)
        if (((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.allIds();
        Registry<V> r = mcc$listed();
        if (r == null) return Set.of();
        if (mcc$view() == null) return mcc$keysView(r);
        Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
        for (var e : r.entrySet()) if (mcc$legacy(e.getValue()) != null) out.add(e.getKey().location());
        return Collections.unmodifiableSet(out);
    }

    @SuppressWarnings("unchecked")
    public Collection<V> getValues() {
        if (mcc$particles()) return (Collection<V>) org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.listed();
        // enchantments: vanilla's and native ones too, as 1.20.1 listed them (LegacyEnchantments.all)
        if (((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) return (Collection<V>) org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.all();
        Registry<V> r = mcc$listed();
        if (r == null) return java.util.List.of();
        // Forge 47's getValues is a read-only view of its map, not a copy: mods call it once per creative tab build (a loop over every item to
        // find their own); a fresh list of the whole item registry per call froze large packs for seconds while the tabs were built
        if (mcc$view() == null) return mcc$valuesView(r);
        return r.stream().map(this::mcc$legacy).filter(java.util.Objects::nonNull).collect(Collectors.toList());
    }

    /** The names as a live read-only set, as Forge's: a set a mod keeps shows what is registered later. Walks and lookups as in {@link #mcc$valuesView}. */
    public static Set<ResourceLocation> mcc$keysView(Registry<?> r) {
        return Collections.unmodifiableSet(new java.util.AbstractSet<ResourceLocation>() {
            @Override
            public java.util.Iterator<ResourceLocation> iterator() {
                var hidden = org.kylebeep.legacyconnector.v1_20_1.RegistrationWalk1201.hidden(r.key());
                return hidden == null ? r.keySet().iterator() : r.keySet().stream().filter(hidden.negate()).iterator();
            }

            @Override
            public int size() {
                var hidden = org.kylebeep.legacyconnector.v1_20_1.RegistrationWalk1201.hidden(r.key());
                return hidden == null ? r.keySet().size() : (int) r.keySet().stream().filter(hidden.negate()).count();
            }

            @Override
            public boolean contains(Object o) {
                return r.keySet().contains(o);
            }
        });
    }

    /**
     * A live read-only set of a registry's entries (iteration in id order, size and lookup answered by the registry). While the mods register, a
     * walk leaves out the game's entries the asking mod's version did not have (RegistrationWalk1201); {@code contains} is a lookup and does not.
     */
    private static <V> Collection<V> mcc$valuesView(Registry<V> r) {
        return Collections.unmodifiableSet(new java.util.AbstractSet<V>() {
            @Override
            public java.util.Iterator<V> iterator() {
                var hidden = org.kylebeep.legacyconnector.v1_20_1.RegistrationWalk1201.hidden(r.key());
                return hidden == null ? r.iterator() : r.stream().filter(v -> !hidden.test(r.getKey(v))).iterator();
            }

            @Override
            public int size() {
                var hidden = org.kylebeep.legacyconnector.v1_20_1.RegistrationWalk1201.hidden(r.key());
                return hidden == null ? r.size() : (int) r.keySet().stream().filter(hidden.negate()).count();
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean contains(Object o) {
                if (o == null) return false;
                try {
                    // getResourceKey, not getKey: a defaulted registry answers getKey of a stranger with its default id
                    return r.getResourceKey((V) o).isPresent();
                } catch (ClassCastException e) {
                    return false;
                }
            }
        });
    }

    @SuppressWarnings("unchecked")
    public Set<Map.Entry<ResourceKey<V>, V>> getEntries() {
        Registry<V> r = mcc$listed();
        Map<ResourceKey<V>, V> out = new LinkedHashMap<>();
        if (mcc$particles()) {
            for (V v : getValues()) out.put(getResourceKey(v).orElseThrow(), v);
            return Collections.unmodifiableSet(out.entrySet());
        }
        if (((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) {
            for (var e : org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.all()) {
                ResourceLocation id = getKey((V) e);
                if (id != null) out.putIfAbsent(ResourceKey.create(mcc$key(), id), (V) e);
            }
            return Collections.unmodifiableSet(out.entrySet());
        }
        if (r != null) {
            var hidden = org.kylebeep.legacyconnector.v1_20_1.RegistrationWalk1201.hidden(r.key());
            for (var e : r.entrySet()) {
                V v = mcc$legacy(e.getValue());
                if (v != null && (hidden == null || !hidden.test(e.getKey().location()))) out.put(e.getKey(), v);
            }
        }
        return Collections.unmodifiableSet(out.entrySet());
    }

    public Codec<V> getCodec() {
        if (((Object) mcc$key()) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY) {
            // the legacy registry holds only the mods' own enchantments; a vanilla or native one (data-driven in 1.21.1, "minecraft:efficiency" in a
            // mod's data file) is found the way getValue finds it, and written back under its own id
            return ResourceLocation.CODEC.comapFlatMap(id -> {
                V v = getValue(id);
                return v != null ? com.mojang.serialization.DataResult.success(v)
                        : com.mojang.serialization.DataResult.error(() -> "Unknown enchantment: " + id);
            }, this::getKey);
        }
        if (mcc$particles()) {
            return ResourceLocation.CODEC.comapFlatMap(id -> {
                V v = getValue(id);
                return v != null ? com.mojang.serialization.DataResult.success(v) : com.mojang.serialization.DataResult.error(() -> "Unknown registry key in " + getRegistryName() + ": " + id);
            }, this::getKey);
        }
        Codec<V> codec = mcc$registry().byNameCodec();
        if (mcc$view() == null) return codec;
        return codec.flatXmap(raw -> {
            V v = mcc$legacy(raw);
            return v != null ? com.mojang.serialization.DataResult.success(v)
                    : com.mojang.serialization.DataResult.error(() -> "Not an entry of " + getRegistryName() + ": " + raw);
        }, legacy -> com.mojang.serialization.DataResult.success(mcc$raw(legacy)));
    }

    public Optional<Holder.Reference<V>> getHolder(ResourceKey<V> k) {
        Registry<V> r = mcc$registryOrNull();
        if (mcc$particles() && k != null) {
            var old = org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.byOldName(k.location());
            if (old != null) k = (ResourceKey<V>) (Object) org.kylebeep.legacyconnector.v1_20_1.migrate.EffectParticles1201.realKey(old);
            if (k == null) return Optional.empty();
        }
        return r == null ? Optional.empty() : r.getHolder(k);
    }

    public Optional<Holder.Reference<V>> getHolder(ResourceLocation location) {
        return getHolder(ResourceKey.create(mcc$key(), location));
    }

    public Optional<Holder.Reference<V>> getHolder(V value) {
        // the game's registry has the layer's stand-ins under other names than getResourceKey answers
        Registry<V> r = mcc$registryOrNull();
        if (r != null && value != null && (mcc$particles() || org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.of(r, value) != null))
            return r.getResourceKey(mcc$raw(value)).flatMap(key -> r.getHolder(key));
        return getResourceKey(value).flatMap(this::getHolder);
    }

    public Iterator<V> iterator() {
        return getValues().iterator();
    }

    /**
     * A legacy registry whose entries are not the 1.21.1 registry's own objects, or narrower than it: Forge 1.18.2's {@code STRUCTURE_FEATURES} lives in
     * 1.21.1's structure type registry, whose vanilla types are no 1.18.2 structure features. {@link #legacy} answers the legacy registry's entry for an
     * entry of the 1.21.1 registry (itself, a view of it, or null when the legacy registry has none); {@link #raw} the 1.21.1 entry behind a legacy one.
     * Both must be O(1): mods look names up by the thousand.
     */
    public interface View {
        Object legacy(Object raw);

        Object raw(Object legacy);

        /** A legacy registry narrower than the 1.21.1 registry: the entries {@code visible} accepts, as themselves. */
        static View filter(java.util.function.Predicate<Object> visible) {
            return new View() {
                @Override
                public Object legacy(Object raw) {
                    return visible.test(raw) ? raw : null;
                }

                @Override
                public Object raw(Object legacy) {
                    return legacy;
                }
            };
        }
    }

    /** The view of this legacy registry, or null: its entries are the 1.21.1 registry's. The queries apply it here, in the methods mods' mixins target. */
    protected View mcc$view() {
        return null;
    }

    /** The legacy registry's entry for an entry of the 1.21.1 registry (null when it holds none). */
    @SuppressWarnings("unchecked")
    protected final V mcc$legacy(Object raw) {
        View view = mcc$view();
        return raw == null || view == null ? (V) raw : (V) view.legacy(raw);
    }

    /** The 1.21.1 registry's entry behind a legacy entry. */
    @SuppressWarnings("unchecked")
    protected final V mcc$raw(Object legacy) {
        View view = mcc$view();
        return legacy == null || view == null ? (V) legacy : (V) view.raw(legacy);
    }

    /** The registry's key, also while a data-driven registry has no world to answer from. */
    protected abstract ResourceKey<? extends Registry<V>> mcc$key();

    /** The particle types: two of the old game's are types of the layer now, which keep their old names here (EffectParticles1201). */
    private boolean mcc$particles() {
        return ((Object) mcc$key()) == net.minecraft.core.registries.Registries.PARTICLE_TYPE;
    }

    protected abstract ITagManager<V> mcc$tags();

    /**
     * The registry's key as Forge answered it. Enchantments: Forge 37-47's enchantment registry was the game's {@code minecraft:enchantment}; the
     * layer keeps the mods' enchantments in a registry of its own ({@code LegacyEnchantments.KEY}, {@link #mcc$key}), but a library comparing this key
     * with the vanilla one (Registrate files its entries under {@code Registries.ENCHANTMENT} and registers the ones under the event registry's key)
     * must see the vanilla key, or it registers nothing.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public ResourceKey<? extends Registry<V>> getRegistryKey() {
        ResourceKey<? extends Registry<V>> key = mcc$key();
        return ((Object) key) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.KEY
                ? (ResourceKey) net.minecraft.core.registries.Registries.ENCHANTMENT : key;
    }

    public ResourceLocation getRegistryName() {
        return getRegistryKey().location();
    }

    public ITagManager<V> tags() {
        return mcc$tags();
    }

    @SuppressWarnings("unchecked")
    public void register(ResourceLocation k, V value) {
        // a side-by-side copy registering in its installed native build's namespace: the native build registers its own entry (it may come later)
        if (org.kylebeep.legacyconnector.v1_20_1.SideBySideRegistry1201.leaveOut(k)) return;
        // a view of a 1.21.1 entry registers that entry
        value = mcc$raw(value);
        // a plain Codec for a registry whose entries are MapCodecs now (global loot modifier serializers registered through the forge registry handle)
        value = (V) legacyconnector.v1_20_1.ForgeApi1201.legacyCodecValue(mcc$key(), value);
        Registry<V> registry;
        try {
            registry = mcc$registry();
        } catch (IllegalStateException noWorld) {
            // a registry Forge 1.19.2 and older let mods fill in code (ForgeRegistries.BIOMES) and 1.21.1 reads from data: the entry becomes a data file
            if (org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registerData(mcc$key(), k, value)) return;
            throw noWorld;
        }
        if (registry instanceof WritableRegistry<V> w) {
            // Forge's registry ignores the same object registered twice under one name (a mod registers the menu types its add-ons build, the add-on does too)
            if (w.containsKey(k) && w.get(k) == value) return;
            // a Forge override of a vanilla entry: NeoForge has none, the vanilla entry stays
            if (legacyconnector.v1_20_1.ForgeApi1201.vanillaOverride(w, k, value)) return;
            // a side-by-side copy registering an id its native build holds: the native entry stays
            if (legacyconnector.v1_20_1.ForgeApi1201.copyDuplicate(w, k)) return;
            // another object under a name already taken: Forge 1.16 to 1.20.1 let it override, NeoForge throws ("Adding duplicate key"), which ended the
            // mod's whole register handler (Immersive Engineering registers the items its add-ons' blocks build through its classes, Immersive Petroleum
            // registers its own item for the same block: IE lost every item). The entry already there stays, which is the one Forge kept when the
            // owner of the name loaded after the mod that registered it too; the caller goes on with the rest of its entries
            if (w.containsKey(k)) {
                duplicate(k);
                return;
            }
            try {
                Registry.register(w, k, value);
            } catch (IllegalStateException frozen) {
                // Forge's registries are open while mods construct; NeoForge's are frozen until RegisterEvent: queue the entry for that event
                if (!String.valueOf(frozen.getMessage()).contains("frozen")) throw frozen;
                synchronized (DEFERRED) {
                    DEFERRED.computeIfAbsent(mcc$key(), x -> new java.util.ArrayList<>()).add(new Object[] {k, value});
                }
            }
        } else throw new UnsupportedOperationException("The registry " + mcc$key().location() + " cannot be written directly");
    }

    private static final java.util.Set<String> DUPLICATES_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private void duplicate(ResourceLocation k) {
        if (DUPLICATES_LOGGED.add(mcc$key().location() + " " + k))
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registries").warn(
                    "Registry {}: a legacy mod registered another object under {}, which is taken; the first entry stays (Forge overrode it, NeoForge has no overrides)",
                    mcc$key().location(), k);
    }

    /** Entries registered directly while their registry was frozen, per registry; {@link ForgeRegistryWrapper#flushDeferred} writes them. */
    static final Map<ResourceKey<?>, java.util.List<Object[]>> DEFERRED = new java.util.HashMap<>();

    /** Forge's {@code GameData.checkPrefix}: a name without a namespace is the ACTIVE mod's entry ({@code register("arcane_core", block)} in Ars Nouveau's RegisterEvent handler is {@code ars_nouveau:arcane_core}). */
    public void register(String k, V value) {
        register(checkPrefix(k), value);
    }

    static ResourceLocation checkPrefix(String name) {
        if (name.indexOf(':') >= 0) return ResourceLocation.parse(name);
        // a side-by-side copy registers under the original mod's namespace
        String ns = legacyconnector.v1_20_1.ForgeApi1201.originalNamespace(net.neoforged.fml.ModLoadingContext.get().getActiveNamespace());
        return ResourceLocation.fromNamespaceAndPath(ns == null || ns.isEmpty() ? "minecraft" : ns, name);
    }

    /** Registries a mod opened with {@link #unfreeze} (Forge's lock off until its {@link #freeze}). */
    private static final java.util.Set<ResourceKey<?>> UNLOCKED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Of those, the ones whose 1.21.1 registry was frozen and {@link #unfreeze} opened: {@link #freeze} closes them again. */
    private static final java.util.Set<ResourceKey<?>> REOPENED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Forge 1.20.1's {@code isLocked()}: Forge opened its registries at the UNFREEZE_DATA loading state (before the register events) and locked them at
     * FREEZE_DATA (after load complete); a mod's {@link #unfreeze} opened one until its {@link #freeze}. NeoForge's registries are open only during their
     * register event, so in between the answer follows Forge's states (the layer queues direct registrations made then).
     */
    public boolean isLocked() {
        if (UNLOCKED.contains(mcc$key())) return false;
        legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader loader = legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.get();
        if (loader.hasCompletedState("LOAD_REGISTRIES") && !loader.hasCompletedState("FREEZE_DATA")) return false;
        try {
            return !(mcc$registry() instanceof net.minecraft.core.MappedRegistry<V> m) || m.frozen;
        } catch (IllegalStateException noWorld) {
            return true;
        }
    }

    /** Forge 1.20.1's {@code unfreeze()}: a mod registering after loading opens the registry (the 1.21.1 registry too, so the entries go in). */
    public void unfreeze() {
        UNLOCKED.add(mcc$key());
        try {
            if (mcc$registry() instanceof net.minecraft.core.MappedRegistry<V> m && m.frozen) {
                m.unfreeze();
                REOPENED.add(mcc$key());
            }
        } catch (IllegalStateException noWorld) {
            // a registry 1.21.1 reads from data: nothing to open
        }
    }

    /** Forge 1.20.1's {@code freeze()}: locks the registry again; a 1.21.1 registry {@link #unfreeze} opened is frozen again (its ids are rebuilt). */
    public void freeze() {
        UNLOCKED.remove(mcc$key());
        if (!REOPENED.remove(mcc$key())) return;
        try {
            if (mcc$registry() instanceof net.minecraft.core.MappedRegistry<V> m) m.freeze();
        } catch (IllegalStateException e) {
            // an entry made while open but never registered (1.20.1's Forge lock did not check): the registry stays frozen, the check is logged
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Registry {} closed again after a late registration: {}", mcc$key().location(), e.getMessage());
        }
    }

    @Override
    public abstract Registry<V> mcc$registry();
}
