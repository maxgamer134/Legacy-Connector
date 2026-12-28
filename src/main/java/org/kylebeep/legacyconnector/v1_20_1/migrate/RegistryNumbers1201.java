package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * The numbers registry entries travel under in translated mods' packets. Both sides must give an entry the same one, and only the world's registries are the
 * same on both: 1.21.1 keeps enchantments, painting variants and banner patterns there, where 1.20.1 had them in static registries. A mod's own object of
 * such a registry is not the one the world holds (that was read from the generated file), so it is found by the name it was registered under.
 */
public final class RegistryNumbers1201 {
    private RegistryNumbers1201() {}

    /** The number of {@code value} in {@code real}, the current registry of {@code key}; -1 for a stranger. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int of(Registry real, ResourceKey<?> key, Object value) {
        Identifier inCode = DataDrivenEntries1201.registeredName(key, value);
        // a biome or feature registered in code (until 1.19.2): the world has its own object, read from the written file, under the same name
        if (inCode == null) inCode = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.keyBeforeWorld((ResourceKey) key, value);
        Object entry = inCode == null ? null : real.getValue(inCode);
        return real.getId(entry != null ? entry : value);
    }

    /** The registry a packet names, with the entries as a 1.20.1 mod knows them, or null: a static one, or one of the world the packet belongs to. */
    public static Registry<?> named(Identifier name) {
        if (name.equals(Registries.ENCHANTMENT.identifier())) return HolderCompat.enchantmentRegistry();
        Registry<?> fixed = BuiltInRegistries.REGISTRY.getValue(name);
        return fixed != null ? fixed : MigrateContext.registries().lookup(ResourceKey.createRegistryKey(name)).orElse(null);
    }

    /** The registry of the world that holds {@code entry} under a name mods register in code (painting variants, banner patterns), or null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Registry<?> holding(Object entry) {
        for (ResourceKey<? extends Registry<?>> key : DataDrivenEntries1201.EVENT_KEYS) {
            Registry real = (Registry) MigrateContext.registries().lookup((ResourceKey) key).orElse(null);
            if (real != null && of(real, key, entry) != -1) return real;
        }
        return null;
    }

    /** {@code buf.writeId(map, value)}: an entry the map does not hold is refused, as 1.20.1 did; -1 on the wire only failed on the other side, without a cause. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> void write(FriendlyByteBuf buf, IdMap<T> map, T value) {
        int id;
        if ((Object) value instanceof LegacyEnchantment) id = ((IdMap) HolderCompat.enchantmentRegistry()).getId(value);
        else id = map instanceof Registry registry ? of(registry, registry.key(), value) : map.getId(value);
        if (id == -1) throw new IllegalArgumentException("Can't find id for '" + value + "' in map " + map);
        buf.writeVarInt(id);
    }

    /** {@code buf.readById(map)}; an enchantment read from the world's own registry is handed out as mods know it. */
    @SuppressWarnings("unchecked")
    public static <T> T read(FriendlyByteBuf buf, IdMap<T> map) {
        int id = buf.readVarInt();
        T value = map.byId(id);
        return (Object) value instanceof Enchantment ? (T) (Object) HolderCompat.enchantmentRegistry().byId(id) : value;
    }

    /** {@code registry.asHolderIdMap()} of the enchantments: the world's numbers, holders with the values mods know. */
    static IdMap<Holder<Enchantment>> enchantmentHolders(Registry<Enchantment> real) {
        IdMap<Holder<Enchantment>> ids = real.asHolderIdMap();
        return new IdMap<>() {
            @Override
            public int getId(Holder<Enchantment> holder) {
                return holder.unwrapKey().flatMap(real::get).map(ids::getId).orElse(-1);
            }

            @Override
            public Holder<Enchantment> byId(int id) {
                Holder<Enchantment> holder = ids.byId(id);
                return holder == null ? null : HolderCompat.legacyValued(holder);
            }

            @Override
            public int size() {
                return ids.size();
            }

            @Override
            public java.util.Iterator<Holder<Enchantment>> iterator() {
                return com.google.common.collect.Iterators.transform(ids.iterator(), HolderCompat::legacyValued);
            }
        };
    }
}
