package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Stands in for {@code net.minecraft.world.level.storage.loot.LootDataManager} (1.20.1, removed) and 1.19.2's {@code LootTables}: the loot tables
 * come from reloadable registries now (the running server's, or those of a data load just finished, before the server exists). Only the table lookups
 * mods used are offered.
 * <p>
 * A manager made with {@code new LootDataManager()} is also, as in 1.20.1, a reload listener of its own: a mod that registers it with a resource manager
 * it reloads itself (a recipe viewer showing loot on a remote client, where no server holds the tables) gets the loot data of those resources, parsed
 * with the codecs and the registries 1.21.1's own loot load uses. Mods subclass it (data generators override {@code getLootTable}).
 */
public class LegacyLootData implements net.minecraft.server.packs.resources.PreparableReloadListener {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    /** The registries read, each time (the server's change with every reload); null: an empty manager, or one that loads its own data. */
    private final Supplier<ReloadableServerRegistries.Holder> registries;
    /** What {@link #reload} loaded, by loot data type (null until a reload finished). */
    private volatile java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, Object>> loaded;

    /**
     * 1.20.1's map of the loaded loot data ({@code elements}) and its ids by type ({@code typeKeys}), filled by {@link #apply} on each loot load. Mods
     * hook {@code apply} and add entries of their own (a library registering loot tables it built in code); {@link #reloaded} registers what they added.
     */
    private java.util.Map<LegacyLootDataId<?>, ?> elements = java.util.Map.of();
    private com.google.common.collect.Multimap<net.minecraft.world.level.storage.loot.LootDataType<?>, ResourceLocation> typeKeys = com.google.common.collect.ImmutableMultimap.of();

    /** {@code new LootDataManager()}: an empty one that nothing loads into (mods make it where there is no server, on a remote client). */
    public LegacyLootData() {
        this.registries = null;
    }

    LegacyLootData(MinecraftServer server) {
        this.registries = server == null ? null : server::reloadableRegistries;
    }

    /** The loot data of one data load ({@code ReloadableServerResources.fullRegistries()}). */
    LegacyLootData(ReloadableServerRegistries.Holder holder) {
        this.registries = holder == null ? null : () -> holder;
    }

    private ReloadableServerRegistries.Holder holder() {
        return registries == null ? null : registries.get();
    }

    /** {@code getKeys(type)}: the ids of the loaded loot data of one type. */
    public java.util.Collection<ResourceLocation> getKeys(net.minecraft.world.level.storage.loot.LootDataType<?> type) {
        var own = loaded;
        if (own != null) return java.util.Collections.unmodifiableSet(own.getOrDefault(type, java.util.Map.of()).keySet());
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return java.util.List.of();
        return h.getKeys(type.registryKey());
    }

    /** {@code getElementOptional(type, id)}: one loaded loot table, predicate or modifier. */
    @SuppressWarnings("unchecked")
    public <T> java.util.Optional<T> getElementOptional(net.minecraft.world.level.storage.loot.LootDataType<T> type, ResourceLocation id) {
        var own = loaded;
        if (own != null) return java.util.Optional.ofNullable((T) own.getOrDefault(type, java.util.Map.of()).get(id));
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return java.util.Optional.empty();
        return (java.util.Optional<T>) h.get().registryOrThrow((ResourceKey<net.minecraft.core.Registry<T>>) type.registryKey()).getOptional(id);
    }

    /** {@code getElement(type, id)}: one loaded loot table, predicate or modifier, or null. */
    public <T> T getElement(net.minecraft.world.level.storage.loot.LootDataType<T> type, ResourceLocation id) {
        return getElementOptional(type, id).orElse(null);
    }

    /**
     * 1.20.1 {@code reload}: reads every loot table, predicate and item modifier of the resources (1.21.1's folders, as its own loot load reads them) and
     * keeps them for the lookups above. Entries that do not parse are skipped and counted in one log line, as 1.21.1 skips them.
     */
    @Override
    public java.util.concurrent.CompletableFuture<Void> reload(PreparationBarrier barrier, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller prepareProfiler, net.minecraft.util.profiling.ProfilerFiller applyProfiler,
            java.util.concurrent.Executor background, java.util.concurrent.Executor game) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> load(resources, MigrateContext.registries()), background)
                .thenCompose(barrier::wait)
                .thenAcceptAsync(data -> this.loaded = data, game);
    }

    /**
     * 1.20.1 {@code apply(collected)}: the loot data of one load, keyed by type and id, becomes {@link #elements} and {@link #typeKeys}. Mods inject
     * into this method (at its end) to add loot tables of their own; it runs once per 1.21.1 loot load, from {@link #reloaded}.
     */
    private void apply(java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, ?>> collected) {
        com.google.common.collect.ImmutableMap.Builder<LegacyLootDataId<?>, Object> all = com.google.common.collect.ImmutableMap.builder();
        com.google.common.collect.ImmutableMultimap.Builder<net.minecraft.world.level.storage.loot.LootDataType<?>, ResourceLocation> keys = com.google.common.collect.ImmutableMultimap.builder();
        collected.forEach((type, values) -> values.forEach((id, value) -> {
            all.put(new LegacyLootDataId<>(type, id), value);
            keys.put(type, id);
        }));
        this.elements = all.build();
        this.typeKeys = keys.build();
    }

    /** 1.20.1's loaded loot data by key, as {@link #apply} and the hooks on it left it (package-private for tests). */
    java.util.Map<LegacyLootDataId<?>, ?> elements() {
        return elements;
    }

    /**
     * Called by the layer at the start of 1.21.1's loot load, with the loot registries just parsed and not yet frozen: runs the 1.20.1 {@code apply} step
     * (and with it every mod's hook on it), then registers each loot table, predicate or item modifier a hook added, as a data pack entry of that id
     * would be. Entries the data packs already hold keep the data pack's value, as in 1.20.1, where such hooks skipped ids that were present. Returns how
     * many entries were added.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int reloaded(java.util.List<? extends net.minecraft.core.WritableRegistry<?>> registries) {
        java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, net.minecraft.core.WritableRegistry<?>> byType = new java.util.HashMap<>();
        java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, ?>> collected = new java.util.LinkedHashMap<>();
        net.minecraft.world.level.storage.loot.LootDataType.values().forEach(type -> {
            for (net.minecraft.core.WritableRegistry<?> r : registries) {
                if (!r.key().equals(type.registryKey())) continue;
                byType.put(type, r);
                java.util.Map<ResourceLocation, Object> values = new java.util.HashMap<>();
                for (var e : r.entrySet()) values.put(e.getKey().location(), e.getValue());
                collected.put(type, values);
            }
        });
        LegacyLootData load = new LegacyLootData();
        load.apply(collected);
        return register(load.elements, byType);
    }

    /** Registers the entries of {@code elements} the registries of {@code byType} do not hold yet (package-private for tests). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static int register(java.util.Map<LegacyLootDataId<?>, ?> elements,
            java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, net.minecraft.core.WritableRegistry<?>> byType) {
        int added = 0;
        for (var e : elements.entrySet()) {
            LegacyLootDataId<?> id = e.getKey();
            net.minecraft.core.WritableRegistry registry = byType.get(id.type());
            if (registry == null || e.getValue() == null) continue;
            ResourceKey key = ResourceKey.create(id.type().registryKey(), id.location());
            if (registry.containsKey(key)) continue;
            try {
                registry.register(key, e.getValue(), net.minecraft.core.RegistrationInfo.BUILT_IN);
                added++;
            } catch (RuntimeException ex) {
                LOGGER.warn("Legacy loot data {} of type {} could not be added: {}", id.location(), id.type().registryKey().location(), ex.toString());
            }
        }
        if (added > 0) LOGGER.info("Added {} loot entries that legacy mods registered in code", added);
        return added;
    }

    /** 1.20.1 {@code ValidationContext.enterElement(name, LootDataId)}: 1.21.1 names the element by its registry key. */
    public static net.minecraft.world.level.storage.loot.ValidationContext enterElement(net.minecraft.world.level.storage.loot.ValidationContext context,
            String name, LegacyLootDataId<?> id) {
        return context.enterElement(name, ResourceKey.create(id.type().registryKey(), id.location()));
    }

    /**
     * 1.20.1 {@code LootDataType.parser()}: the Gson that read and wrote that type's loot data (a script mod exports every loaded loot table as JSON
     * with it). 1.21.1 has codecs instead; this Gson writes and reads the type's values through its codec, with the current registries.
     */
    public static com.google.gson.Gson parser(net.minecraft.world.level.storage.loot.LootDataType<?> type) {
        return PARSERS.computeIfAbsent(type, LegacyLootData::newParser);
    }

    private static final java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, com.google.gson.Gson> PARSERS = new java.util.concurrent.ConcurrentHashMap<>();

    private static <T> com.google.gson.Gson newParser(net.minecraft.world.level.storage.loot.LootDataType<T> type) {
        Class<?> base = type == net.minecraft.world.level.storage.loot.LootDataType.TABLE ? LootTable.class
                : type == net.minecraft.world.level.storage.loot.LootDataType.PREDICATE ? net.minecraft.world.level.storage.loot.predicates.LootItemCondition.class
                : type == net.minecraft.world.level.storage.loot.LootDataType.MODIFIER ? net.minecraft.world.level.storage.loot.functions.LootItemFunction.class
                : Object.class;
        com.mojang.serialization.Codec<T> codec = type.codec();
        class Adapter implements com.google.gson.JsonSerializer<T>, com.google.gson.JsonDeserializer<T> {
            private com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops() {
                return net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, MigrateContext.registries());
            }

            @Override
            public com.google.gson.JsonElement serialize(T value, java.lang.reflect.Type t, com.google.gson.JsonSerializationContext c) {
                return codec.encodeStart(ops(), value).getOrThrow(com.google.gson.JsonParseException::new);
            }

            @Override
            public T deserialize(com.google.gson.JsonElement json, java.lang.reflect.Type t, com.google.gson.JsonDeserializationContext c) {
                return codec.parse(ops(), json).getOrThrow(com.google.gson.JsonParseException::new);
            }
        }
        return new com.google.gson.GsonBuilder().disableHtmlEscaping().registerTypeHierarchyAdapter(base, new Adapter()).create();
    }

    /** Parses the loot data of {@code resources} with the registries of {@code lookup} (package-private for tests). */
    static java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, Object>> load(
            net.minecraft.server.packs.resources.ResourceManager resources, net.minecraft.core.HolderLookup.Provider lookup) {
        net.minecraft.resources.RegistryOps<com.google.gson.JsonElement> ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, lookup);
        java.util.Map<net.minecraft.world.level.storage.loot.LootDataType<?>, java.util.Map<ResourceLocation, Object>> out = new java.util.HashMap<>();
        int[] failed = {0};
        net.minecraft.world.level.storage.loot.LootDataType.values().forEach(type -> {
            java.util.Map<ResourceLocation, com.google.gson.JsonElement> json = new java.util.HashMap<>();
            net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener.scanDirectory(resources, Registries.elementsDirPath(type.registryKey()), GSON, json);
            java.util.Map<ResourceLocation, Object> values = new java.util.HashMap<>();
            json.forEach((id, element) -> {
                try {
                    type.deserialize(id, ops, element).ifPresent(v -> values.put(id, v));
                } catch (RuntimeException e) {
                    failed[0]++;
                }
            });
            out.put(type, values);
        });
        if (failed[0] > 0) LOGGER.warn("Legacy loot data manager: {} loot entries did not parse", failed[0]);
        return out;
    }

    /** 1.19.2 {@code ItemModifierManager.get(id)}: a loaded item modifier, or null. */
    public net.minecraft.world.level.storage.loot.functions.LootItemFunction getItemModifier(ResourceLocation id) {
        if (loaded != null) return getElement(net.minecraft.world.level.storage.loot.LootDataType.MODIFIER, id);
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return null;
        return h.get().registryOrThrow(Registries.ITEM_MODIFIER).getOptional(id).orElse(null);
    }

    /** 1.19.2 {@code PredicateManager.get(id)}: a loaded predicate, or null. */
    public net.minecraft.world.level.storage.loot.predicates.LootItemCondition getPredicate(ResourceLocation id) {
        if (loaded != null) return getElement(net.minecraft.world.level.storage.loot.LootDataType.PREDICATE, id);
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return null;
        return h.get().registryOrThrow(Registries.PREDICATE).getOptional(id).orElse(null);
    }

    /** {@code getLootTable(id)} (1.19.2: {@code LootTables.get(id)}). */
    public LootTable getLootTable(ResourceLocation id) {
        if (loaded != null) return getElementOptional(net.minecraft.world.level.storage.loot.LootDataType.TABLE, id).orElse(LootTable.EMPTY);
        ReloadableServerRegistries.Holder h = holder();
        if (h == null) return LootTable.EMPTY;
        return h.getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }
}
