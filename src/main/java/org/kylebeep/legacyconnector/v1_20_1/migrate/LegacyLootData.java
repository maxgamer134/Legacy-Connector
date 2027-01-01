package org.kylebeep.legacyconnector.v1_20_1.migrate;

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

    /**
     * The members 1.18.2/1.19.2 LootTables had from its superclass SimpleJsonResourceReloadListener (its Gson, its data folder): a mod's accessor of that
     * class reads them from the loot tables (stand-in-old-members.tsv; Enhanced Celestials parses its appended pools with the Gson).
     */
    private final com.google.gson.Gson gson = GSON;
    private final String directory = "loot_tables";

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

    /**
     * 1.14-1.19.2's {@code PredicateManager.conditions} and 1.17-1.19.2's {@code ItemModifierManager.functions} (both managers are this class): the
     * loaded predicates and item modifiers by id, which mods read by reflection to walk them all. Views of what this manager answers from, read each
     * time; the values are the game's own objects, so what a mod changes in one of them counts. Empty where there is no loot data.
     */
    private final java.util.Map<ResourceLocation, net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditions =
            new Loaded<>(() -> net.minecraft.world.level.storage.loot.LootDataType.PREDICATE);
    private final java.util.Map<ResourceLocation, net.minecraft.world.level.storage.loot.functions.LootItemFunction> functions =
            new Loaded<>(() -> net.minecraft.world.level.storage.loot.LootDataType.MODIFIER);

    /** The loaded entries of one type, read-only. The type is asked for late: a manager can be made before the game's registries exist. */
    private final class Loaded<T> extends java.util.AbstractMap<ResourceLocation, T> {
        private final Supplier<net.minecraft.world.level.storage.loot.LootDataType<T>> type;

        Loaded(Supplier<net.minecraft.world.level.storage.loot.LootDataType<T>> type) {
            this.type = type;
        }

        @Override
        public java.util.Set<Entry<ResourceLocation, T>> entrySet() {
            java.util.Map<ResourceLocation, T> now = new java.util.LinkedHashMap<>();
            for (ResourceLocation id : getKeys(type.get())) getElementOptional(type.get(), id).ifPresent(value -> now.put(id, value));
            return java.util.Collections.unmodifiableMap(now).entrySet();
        }
    }

    /** {@code new LootDataManager()}: an empty one that nothing loads into (mods make it where there is no server, on a remote client). */
    public LegacyLootData() {
        this.registries = null;
    }

    /**
     * 1.16's {@code new LootTableManager(LootPredicateManager)} (both map to this class): an empty manager; predicates are part of the host's loot data,
     * so the predicate manager is not needed.
     */
    public LegacyLootData(LegacyLootData predicates) {
        this();
    }

    LegacyLootData(MinecraftServer server) {
        this.registries = server == null ? null : server::reloadableRegistries;
    }

    /** The loot data of one data load ({@code ReloadableServerResources.fullRegistries()}). */
    LegacyLootData(ReloadableServerRegistries.Holder holder) {
        this.registries = holder == null ? null : () -> holder;
    }

    /** A manager answering from a registry of loot tables (the ones a load just finished). */
    public static LegacyLootData of(net.minecraft.core.Registry<LootTable> tables) {
        return new LegacyLootData(new ReloadableServerRegistries.Holder(
                new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(java.util.List.of(tables)).freeze()));
    }

    /** The resources of the loot load that ran last or is running (weak: a reload replaces them). */
    private static volatile java.lang.ref.WeakReference<net.minecraft.server.packs.resources.ResourceManager> loading = new java.lang.ref.WeakReference<>(null);

    /** The resources the current loot load reads; null before the first one. */
    public static net.minecraft.server.packs.resources.ResourceManager loadingResources() {
        return loading.get();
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
        // a loop, not Map.forEach: 1.19.2 hooks redirect the Map.forEach of every "apply" method of the loot class, meant for the one below
        for (var byType : collected.entrySet()) {
            for (var value : byType.getValue().entrySet()) {
                all.put(new LegacyLootDataId<>(byType.getKey(), value.getKey()), value.getValue());
                keys.put(byType.getKey(), value.getKey());
            }
        }
        this.elements = all.build();
        this.typeKeys = keys.build();
        java.util.Map<ResourceLocation, net.minecraft.world.level.storage.loot.LootTable> tables = new java.util.HashMap<>();
        collected.getOrDefault(net.minecraft.world.level.storage.loot.LootDataType.TABLE, java.util.Map.of())
                .forEach((id, value) -> tables.put(id, (net.minecraft.world.level.storage.loot.LootTable) value));
        this.tables = tables;
    }

    /**
     * 1.16's {@code LootTableManager.tables} (the loot tables by id; mods read it through an access transformer, and libraries that build loot tables in
     * code copy it, add theirs and set it back from a hook on the load): the loot tables of this load, filled by {@link #apply}; what it holds when the
     * hooks are done is added to {@link #elements()} (a table in both: this map's).
     */
    public java.util.Map<ResourceLocation, net.minecraft.world.level.storage.loot.LootTable> tables;

    /** What parses one loot table's JSON during {@link #apply(java.util.Map, net.minecraft.server.packs.resources.ResourceManager, net.minecraft.util.profiling.ProfilerFiller)}. */
    private java.util.function.BiConsumer<ResourceLocation, com.google.gson.JsonElement> tableParser = (id, json) -> {};

    /** The parser of this load (package-private: a test's hook passes tables on as a 1.19.2 hook of the parse loop does). */
    java.util.function.BiConsumer<ResourceLocation, com.google.gson.JsonElement> tableParser() {
        return tableParser;
    }

    /**
     * 1.19.2 {@code LootTables.apply(json, resources, profiler)}: the loot tables' JSON by id, each handed to the parser with {@code json.forEach}. Mods
     * hook that call (a script mod's loot table events read and change the JSON, add tables and remove them, then pass each on); it runs at each 1.21.1
     * loot load on the loot tables' JSON, before 1.21.1 parses it ({@link #applyTables}).
     */
    protected void apply(java.util.Map<ResourceLocation, com.google.gson.JsonElement> json, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller profiler) {
        json.forEach(tableParser);
    }

    /** The map a type's parsed entries went into in 1.20.1; here it takes the JSON the hooks let through, for 1.21.1's own parser. */
    private static final class ParseStep extends java.util.HashMap<ResourceLocation, Object> {
        final java.util.Map<ResourceLocation, com.google.gson.JsonElement> json;
        final java.util.Map<ResourceLocation, com.google.gson.JsonElement> passed = new java.util.LinkedHashMap<>();

        ParseStep(java.util.Map<ResourceLocation, com.google.gson.JsonElement> json) {
            this.json = json;
        }
    }

    /**
     * 1.20.1 {@code scheduleElementParse}: one type's JSON is read from the resources and each entry parsed. The compiler named its two steps
     * {@code lambda$scheduleElementParse$5} (read, then hand each on) and {@code $4} (one entry; Forge gave it the resources as well), and mods inject into
     * them by these names: a script mod changes the map once it is read, another mod cancels single entries. Runs at each 1.21.1 loot load, for each type,
     * on the JSON 1.21.1 has read; what the hooks leave is what 1.21.1 parses.
     */
    public static void parseHooks(net.minecraft.world.level.storage.loot.LootDataType<?> type, java.util.Map<ResourceLocation, com.google.gson.JsonElement> json,
            net.minecraft.server.packs.resources.ResourceManager resources) {
        ParseStep step = new ParseStep(json);
        try {
            lambda$scheduleElementParse$5(resources, type, step);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.error("A legacy hook on the loading of {} failed; the data packs' entries are loaded as they are", type.registryKey().location(), e);
            return;
        }
        json.clear();
        json.putAll(step.passed);
    }

    private static void lambda$scheduleElementParse$5(net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.world.level.storage.loot.LootDataType<?> type, java.util.Map<ResourceLocation, Object> parsed) {
        java.util.Map<ResourceLocation, com.google.gson.JsonElement> json = new java.util.HashMap<>(((ParseStep) parsed).json);
        // hooks stand behind this call; 1.21.1 has read the resources already, so it is given none
        net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener.scanDirectory(net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE,
                net.minecraft.core.registries.Registries.elementsDirPath(type.registryKey()), GSON, json);
        for (var e : json.entrySet()) lambda$scheduleElementParse$4(type, resources, parsed, e.getKey(), e.getValue());
    }

    private static void lambda$scheduleElementParse$4(net.minecraft.world.level.storage.loot.LootDataType<?> type,
            net.minecraft.server.packs.resources.ResourceManager resources, java.util.Map<ResourceLocation, Object> parsed, ResourceLocation id,
            com.google.gson.JsonElement json) {
        ((ParseStep) parsed).passed.put(id, json);
    }

    /**
     * Called by the layer where 1.21.1 parses the loot tables' JSON ({@code ReloadableServerRegistries}): runs the 1.19.2 step above with 1.21.1's own
     * parser, so what mods' hooks on it do to the JSON reaches the loot table registry. Without such hooks it is 1.21.1's own {@code json.forEach(parse)}.
     */
    public static void applyTables(java.util.Map<ResourceLocation, com.google.gson.JsonElement> json,
            java.util.function.BiConsumer<ResourceLocation, com.google.gson.JsonElement> parse, net.minecraft.server.packs.resources.ResourceManager resources) {
        applyTables(json, parse, resources, com.mojang.serialization.JsonOps.INSTANCE);
    }

    /**
     * As above. 1.19.2's step ended by setting {@code tables} from the JSON, and hooks at its end copy that map and add tables a mod builds in code
     * (a library's loot system): the step starts with an empty map, and each table a hook put there under an id the JSON does not have goes to
     * 1.21.1's parser as JSON ({@code ops} encodes holders by id), so it is registered with the others.
     */
    public static void applyTables(java.util.Map<ResourceLocation, com.google.gson.JsonElement> json,
            java.util.function.BiConsumer<ResourceLocation, com.google.gson.JsonElement> parse, net.minecraft.server.packs.resources.ResourceManager resources,
            com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops) {
        loading = new java.lang.ref.WeakReference<>(resources);
        run(new LegacyLootData(), json, parse, resources, ops);
    }

    /** {@link #applyTables} on a given step object (package-private: a test's subclass stands in for a hook at the method's end). */
    static void run(LegacyLootData step, java.util.Map<ResourceLocation, com.google.gson.JsonElement> json,
            java.util.function.BiConsumer<ResourceLocation, com.google.gson.JsonElement> parse, net.minecraft.server.packs.resources.ResourceManager resources,
            com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops) {
        // the tables handed to 1.21.1's parser: a hook that throws part way must not take the tables after it with it
        java.util.Set<ResourceLocation> passed = new java.util.HashSet<>();
        step.tableParser = (id, table) -> {
            passed.add(id);
            LootRegistryRefs.prune(table);
            parse.accept(id, table);
        };
        step.tables = new java.util.HashMap<>();
        try {
            step.apply(json, resources, net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        } catch (RuntimeException | LinkageError e) {
            // a hook the loader could not guard on its own (an @Inject is: LootHookGuard1201) failed: the tables not passed on yet go to the parser as
            // the hooks before it left them, once each
            int rest = 0;
            for (var e2 : json.entrySet()) {
                if (e2.getKey() == null || e2.getValue() == null || !passed.add(e2.getKey())) continue;
                parse.accept(e2.getKey(), e2.getValue());
                rest++;
            }
            LOGGER.error("A legacy loot table hook failed; {} table(s) not yet loaded were loaded as the hooks before it left them", rest, e);
        }
        if (step.tables == null) return;
        int added = 0;
        for (var e : step.tables.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || json.containsKey(e.getKey())) continue;
            var encoded = LootTable.DIRECT_CODEC.encodeStart(ops, e.getValue());
            if (encoded.isError()) {
                LOGGER.warn("Loot table {} a legacy hook added could not be written for the loot registry: {}", e.getKey(),
                        encoded.error().map(x -> x.message()).orElse("?"));
                continue;
            }
            parse.accept(e.getKey(), encoded.getOrThrow());
            added++;
        }
        if (added > 0) LOGGER.info("{} loot table(s) legacy hooks built in code added to the loot registry", added);
    }

    /** 1.20.1's loaded loot data by key, as {@link #apply} and the hooks on it left it, with the 1.16 table map's changes (package-private for tests). */
    java.util.Map<LegacyLootDataId<?>, ?> elements() {
        if (tables == null) return elements;
        // the 1.20.1 hooks' additions (to elements) and the 1.16 hooks' (to tables) both count; a table the 1.16 map holds wins
        java.util.Map<LegacyLootDataId<?>, Object> merged = new java.util.LinkedHashMap<>(elements);
        tables.forEach((id, table) -> merged.put(new LegacyLootDataId<>(net.minecraft.world.level.storage.loot.LootDataType.TABLE, id), table));
        return merged;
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
        return register(load.elements(), byType);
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
    /** 1.20.1 {@code ValidationContext.hasVisitedElement(LootDataId)}. */
    public static boolean hasVisitedElement(net.minecraft.world.level.storage.loot.ValidationContext context, LegacyLootDataId<?> id) {
        return context.hasVisitedElement(key(id));
    }

    /** 1.20.1 {@code LootDataResolver.getElementOptional(id)} of a validation or loot context's resolver: 1.21.1's registry lookup. */
    public static <T> java.util.Optional<T> getElementOptional(net.minecraft.core.HolderGetter.Provider resolver, LegacyLootDataId<T> id) {
        return resolver.get(id.type().registryKey(), key(id)).map(net.minecraft.core.Holder::value);
    }

    /** 1.20.1 {@code LootDataResolver.getElement(id)}: null when there is none. */
    public static <T> T getElement(net.minecraft.core.HolderGetter.Provider resolver, LegacyLootDataId<T> id) {
        return getElementOptional(resolver, id).orElse(null);
    }

    public static <T> java.util.Optional<T> getElementOptional(net.minecraft.core.HolderGetter.Provider resolver,
            net.minecraft.world.level.storage.loot.LootDataType<T> type, ResourceLocation id) {
        return getElementOptional(resolver, new LegacyLootDataId<T>(type, id));
    }

    public static <T> T getElement(net.minecraft.core.HolderGetter.Provider resolver, net.minecraft.world.level.storage.loot.LootDataType<T> type, ResourceLocation id) {
        return getElement(resolver, new LegacyLootDataId<T>(type, id));
    }

    /** The manager is a resolver too. */
    public <T> java.util.Optional<T> getElementOptional(LegacyLootDataId<T> id) {
        return getElementOptional(id.type(), id.location());
    }

    public <T> T getElement(LegacyLootDataId<T> id) {
        return getElement(id.type(), id.location());
    }

    private static <T> ResourceKey<T> key(LegacyLootDataId<T> id) {
        return ResourceKey.create(id.type().registryKey(), id.location());
    }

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
