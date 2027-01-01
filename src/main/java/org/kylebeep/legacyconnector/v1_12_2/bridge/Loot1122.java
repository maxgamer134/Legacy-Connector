package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntry;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootPool;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootConditionManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryType;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.kylebeep.legacyconnector.core.data.CodeOnlyLoot;

/**
 * 1.12.2 loot in the modern loot system. A legacy entry becomes a modern pool entry with its own weight and quality that runs the
 * legacy entry (its conditions, item and functions: mods' own function and condition classes run unchanged) against a legacy view
 * of the modern loot context; a legacy pool becomes a modern pool of such entries; the modern {@code LootTableLoadEvent} is posted
 * as 1.12's with a view of the modern table.
 */
public final class Loot1122 {
    /** What today's game writes for a part 1.12.2 had no words for. */
    static <T> com.google.gson.JsonElement json(com.mojang.serialization.Codec<T> codec, T value) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops = server == null ? com.mojang.serialization.JsonOps.INSTANCE
                : server.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        return codec.encodeStart(ops, value).getOrThrow(IllegalArgumentException::new);
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Loot1122");
    private static final java.util.concurrent.atomic.AtomicInteger FAILURES = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger UNSAFE_REPLACEMENTS = new java.util.concurrent.atomic.AtomicInteger();
    private static boolean registered;

    private Loot1122() {}

    /** A modern entry that runs a legacy one. */
    public static final class LegacyEntry extends LootPoolSingletonContainer {
        private static final LootPoolEntryType TYPE = new LootPoolEntryType(CodeOnlyLoot.<LegacyEntry>codec("a 1.12.2 loot entry made in code"));

        final LootEntry legacy;

        LegacyEntry(LootEntry legacy, int weight, int quality, List<LootItemCondition> conditions, List<LootItemFunction> functions) {
            super(weight, quality, conditions, functions);
            this.legacy = legacy;
        }

        static Builder<?> builder(LootEntry legacy) {
            int weight = fieldInt(legacy, "weight", 1);
            int quality = fieldInt(legacy, "quality", 0);
            var builder = simpleBuilder((w, q, c, f) -> new LegacyEntry(legacy, w, q, c, f));
            builder.setWeight(weight).setQuality(quality);
            LootCondition[] conditions = conditionsOf(legacy);
            if (conditions.length > 0) builder.when(() -> condition(conditions));
            return builder;
        }

        @Override
        public LootPoolEntryType getType() {
            return TYPE;
        }

        @Override
        protected void createItemStack(Consumer<ItemStack> out, LootContext context) {
            try {
                List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks = new ArrayList<>();
                legacy.addLoot(stacks, random(context), legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext.mcc$of(context));
                for (var s : stacks) {
                    var modern = Stacks1122.toModern(s);
                    if (!modern.isEmpty()) out.accept(modern);
                }
            } catch (RuntimeException | LinkageError e) {
                failed(e);
            }
        }
    }

    private static java.util.Random random(LootContext context) {
        return new java.util.Random(context.getRandom().nextLong());
    }

    private static void failed(Throwable e) {
        int n = FAILURES.incrementAndGet();
        if (n <= 3 || n % 200 == 0) LOG.warn("A 1.12.2 loot entry failed ({} failures so far)", n, e);
    }

    private static int fieldInt(LootEntry entry, String name, int fallback) {
        try {
            var f = LootEntry.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(entry);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    private static LootCondition[] conditionsOf(LootEntry entry) {
        try {
            var f = LootEntry.class.getDeclaredField("conditions");
            f.setAccessible(true);
            LootCondition[] c = (LootCondition[]) f.get(entry);
            return c == null ? new LootCondition[0] : c;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new LootCondition[0];
        }
    }

    /** A modern condition testing legacy conditions. */
    public static LootItemCondition condition(LootCondition[] conditions) {
        return new LegacyConditions(conditions);
    }

    /**
     * The legacy conditions a modern condition of a pool stands for: the mod's own objects when it is a translated one, else a view of it. A mod that
     * runs its tables itself asks a pool's conditions for their class.
     */
    public static List<LootCondition> conditionViews(LootItemCondition modern) {
        return modern instanceof LegacyConditions translated ? java.util.Arrays.asList(translated.conditions) : List.of(new NativeLootCondition1122(modern));
    }

    private record LegacyConditions(LootCondition[] conditions) implements LootItemCondition {
        private static final LootItemConditionType TYPE = new LootItemConditionType(CodeOnlyLoot.<LegacyConditions>codec("a 1.12.2 loot condition made in code"));

        @Override
        public LootItemConditionType getType() {
            return TYPE;
        }

        @Override
        public boolean test(LootContext context) {
            try {
                return LootConditionManager.testAllConditions(conditions, random(context),
                        legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext.mcc$of(context));
            } catch (RuntimeException | LinkageError e) {
                failed(e);
                return false;
            }
        }
    }

    /** The modern pool of a pool a mod built. */
    public static net.minecraft.world.level.storage.loot.LootPool modernPool(LootPool legacy) {
        return modernPool(legacy, true);
    }

    /** {@code named} false leaves the modern pool unnamed (1.12 tolerates two pools of one name in a table's JSON; the modern table does not). */
    public static net.minecraft.world.level.storage.loot.LootPool modernPool(LootPool legacy, boolean named) {
        var b = net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(legacy.getRolls().mcc$modern())
                .setBonusRolls(legacy.getBonusRolls().mcc$modern());
        String name = legacy.getName();
        if (legacy.mcc$sourcePool() != null && LootPoolProvenance1122.isAlias(legacy.mcc$sourcePool(), name))
            name = legacy.mcc$sourcePool().getName();
        else if (legacy.mcc$sourcePool() != null && "pool0".equals(legacy.mcc$sourcePool().getName()) && "main".equals(name)
                && !LootPoolProvenance1122.isWritten(legacy.mcc$sourcePool()))
            name = "pool0"; // the name the old mod saw is no new name for the game's pool
        if (named && name != null) b.name(name);
        for (LootEntry e : legacy.mcc$entries()) {
            if (e instanceof OpaqueNativeLootEntry nativeEntry) b.add(new ExactEntryBuilder(nativeEntry.mcc$nativeEntry()));
            else b.add(LegacyEntry.builder(e));
        }
        for (LootCondition c : legacy.mcc$conditions()) {
            if (c instanceof NativeLootCondition1122 nativeCondition) b.when(nativeCondition::modern);
            else b.when(() -> condition(new LootCondition[] { c }));
        }
        if (legacy.mcc$sourcePool() != null) {
            for (var function : LootMetadata1122.functions(legacy.mcc$sourcePool())) b.apply(() -> function);
        }
        return "pool0".equals(legacy.getName()) ? LootPoolProvenance1122.written(b.build()) : b.build();
    }

    @SuppressWarnings("unchecked")
    private static List<LootPoolEntryContainer> entries(net.minecraft.world.level.storage.loot.LootPool pool) throws ReflectiveOperationException {
        var f = net.minecraft.world.level.storage.loot.LootPool.class.getDeclaredField("entries");
        f.setAccessible(true);
        return (List<LootPoolEntryContainer>) f.get(pool);
    }

    /**
     * Returns the original entries when a modern pool contains only translated legacy entries.
     * Reusing those instances preserves the mod's functions and conditions. An empty optional
     * means a native entry or inaccessible pool prevented a lossless legacy representation;
     * callers must retain the original modern pool rather than rebuilding it from a partial list.
     */
    public static java.util.Optional<List<LootEntry>> legacyEntries(net.minecraft.world.level.storage.loot.LootPool pool) {
        try {
            return legacyEntriesFromContainers(entries(pool));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return java.util.Optional.empty();
        }
    }

    static java.util.Optional<List<LootEntry>> legacyEntriesFromContainers(List<LootPoolEntryContainer> containers) {
        List<LootEntry> result = new ArrayList<>();
        for (LootPoolEntryContainer entry : containers) {
            if (!(entry instanceof LegacyEntry translated)) return java.util.Optional.empty();
            result.add(translated.legacy);
        }
        return java.util.Optional.of(List.copyOf(result));
    }

    /**
     * A lossless entry view for a pool containing legacy, native, or mixed entries. Known native
     * item and table references use their registry name; entries without a stable legacy name get
     * explicitly marked snapshot-local names. Duplicate known names are rejected because legacy
     * mutable-pool implementations commonly key entries by name and would otherwise discard one.
     */
    public static java.util.Optional<List<LootEntry>> entryViews(net.minecraft.world.level.storage.loot.LootPool pool, boolean detached, boolean vanilla) {
        try {
            List<LootPoolEntryContainer> containers = entries(pool);
            List<String> names = new ArrayList<>(containers.size());
            java.util.Set<String> used = new java.util.HashSet<>();
            for (LootPoolEntryContainer entry : containers) {
                String name = entry instanceof LegacyEntry translated ? translated.legacy.getEntryName() : nativeName(entry);
                if (entry instanceof LegacyEntry && name == null) return java.util.Optional.empty();
                if (name != null && !used.add(name)) {
                    // Forge numbered the duplicates of vanilla's tables; a modern mod's table has them as well (the entries keep their identity)
                    String base = name;
                    int suffix = 0;
                    do { name = base + "#" + suffix++; } while (!used.add(name));
                }
                names.add(name);
            }
            List<LootEntry> result = new ArrayList<>(containers.size());
            for (int i = 0; i < containers.size(); i++) {
                LootPoolEntryContainer entry = containers.get(i);
                if (entry instanceof LegacyEntry translated && !detached) {
                    result.add(translated.legacy);
                    continue;
                }
                String name = names.get(i);
                boolean synthetic = name == null;
                if (synthetic) {
                    name = "legacyconnector:opaque_native_" + i;
                    while (!used.add(name)) name += "_";
                }
                result.add(OpaqueNativeLootEntry.create(entry, name, synthetic));
            }
            return java.util.Optional.of(List.copyOf(result));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return java.util.Optional.empty();
        }
    }

    private static String nativeName(LootPoolEntryContainer entry) {
        if (entry instanceof net.minecraft.world.level.storage.loot.entries.LootItem item)
            return item.item.unwrapKey().map(key -> key.location().toString()).orElse(null);
        if (entry instanceof net.minecraft.world.level.storage.loot.entries.NestedLootTable nested)
            return nested.contents.left().map(key -> key.location().toString()).orElse(null);
        return null;
    }

    /** Call before replacing a modern pool reconstructed through legacy mutable wrappers. */
    public static boolean canRebuildEntries(Iterable<LootEntry> entries) {
        for (LootEntry entry : entries)
            if (entry instanceof OpaqueNativeLootEntry nativeEntry && !nativeEntry.mcc$canRebuild()) return false;
        return true;
    }

    /** A pool builder normally rebuilds entries; this builder retains the exact native object. */
    private static final class ExactEntryBuilder extends LootPoolEntryContainer.Builder<ExactEntryBuilder> {
        private final LootPoolEntryContainer original;
        private ExactEntryBuilder(LootPoolEntryContainer original) { this.original = original; }
        @Override protected ExactEntryBuilder getThis() { return this; }
        @Override public LootPoolEntryContainer build() { return original; }
    }

    private static void setEntries(net.minecraft.world.level.storage.loot.LootPool pool, List<LootPoolEntryContainer> entries) throws ReflectiveOperationException {
        var f = net.minecraft.world.level.storage.loot.LootPool.class.getDeclaredField("entries");
        f.setAccessible(true);
        try {
            f.set(pool, entries);
        } catch (IllegalAccessException e) {
            // final field: through Unsafe
            var u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            u.setAccessible(true);
            var unsafe = (sun.misc.Unsafe) u.get(null);
            unsafe.putObject(pool, unsafe.objectFieldOffset(f), entries);
        }
    }

    /** Adds a legacy entry to a modern pool (a mod editing a vanilla or data pack table in the load event). */
    public static void appendEntry(net.minecraft.world.level.storage.loot.LootPool pool, LootEntry entry) {
        try {
            List<LootPoolEntryContainer> list = new ArrayList<>(entries(pool));
            list.add(entry instanceof OpaqueNativeLootEntry nativeEntry ? nativeEntry.mcc$nativeEntry() : LegacyEntry.builder(entry).build());
            setEntries(pool, com.google.common.collect.ImmutableList.copyOf(list));
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Cannot add legacy loot entry to native pool", e);
        }
    }

    public static void removeEntry(net.minecraft.world.level.storage.loot.LootPool pool, LootEntry entry) {
        try {
            List<LootPoolEntryContainer> list = new ArrayList<>(entries(pool));
            if (!list.removeIf(e -> e instanceof LegacyEntry l && l.legacy == entry
                    || entry instanceof OpaqueNativeLootEntry nativeEntry && e == nativeEntry.mcc$nativeEntry()))
                throw new IllegalStateException("Native loot entry is no longer present");
            setEntries(pool, com.google.common.collect.ImmutableList.copyOf(list));
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Cannot remove legacy loot entry from native pool", e);
        }
    }

    /** Posts 1.12's LootTableLoadEvent for each modern table load (only when a legacy handler listens). */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, (net.neoforged.neoforge.event.LootTableLoadEvent e) -> {
            var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (!bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent.class)) return;
            try {
                var result = mcc$applyLegacyEvent(e.getTable(), e.getName(), bus::post);
                if (result != null) e.setTable(result);
            } catch (RuntimeException | LinkageError ex) {
                failed(ex);
            }
        });
    }
    /** The original table and the pools legacy listeners added, or null when they cannot stand together (a name that is taken). */
    private static net.minecraft.world.level.storage.loot.LootTable withAdditions(net.minecraft.world.level.storage.loot.LootTable original,
            legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable additions) {
        for (LootPool pool : additions.mcc$pools())
            if (pool.mcc$sourcePool() != null || pool.mcc$conflictingSources() || !canRebuildEntries(pool.mcc$entries())) return null;
        try {
            var result = LootMetadata1122.withReplacementPools(original, original);
            for (var pool : LootMetadata1122.pools(additions.mcc$modern())) result.addPool(pool);
            return result;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Stage all legacy edits and publish only after successful dispatch and reconstruction. */
    public static net.minecraft.world.level.storage.loot.LootTable mcc$applyLegacyEvent(
            net.minecraft.world.level.storage.loot.LootTable original, net.minecraft.resources.ResourceLocation nativeName,
            java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent> dispatch) {
        var names = LootPoolProvenance1122.names(original);
        var source = legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable.mcc$stagedView(original, "minecraft".equals(nativeName.getNamespace()), names);
        var view = legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable.mcc$stagedView(original, "minecraft".equals(nativeName.getNamespace()), names);
        var name = legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$registeredName(
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(nativeName.getNamespace(), nativeName.getPath()));
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent(name, view,
                legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager.mcc$loading());
        if (dispatch.test(event) || event.getTable() == null) return LootTables1122.named(null, nativeName);
        var replacement = event.getTable();
        if (names != null && !java.util.Objects.equals(names, LootPoolProvenance1122.names(original))) {
            LOG.warn("Loot table {} changed during legacy event; discarding staged edits", nativeName);
            return null;
        }
        if (replacement != view && replacement.mcc$canBuildStandalone())
            return LootTables1122.named(replacement.mcc$modern(), nativeName);
        if (replacement == view && !source.mcc$hasCompleteSnapshot()) {
            // a table 1.12 cannot show (rolls of a kind it never had): the listeners saw it empty, so all it holds now is what they added
            if (view.mcc$pools().isEmpty()) return null;
            var added = withAdditions(original, view);
            if (added != null) return LootTables1122.named(added, nativeName);
        }
        if (!replacement.mcc$canRebuildFrom(source)) {
            int count = UNSAFE_REPLACEMENTS.incrementAndGet();
            if (count <= 3 || count % 200 == 0) LOG.warn("Cannot safely rebuild loot table {} through the legacy API; discarding staged edits and retaining original loot ({} refusals so far)", nativeName, count);
            return null;
        }
        return LootTables1122.named(LootMetadata1122.withReplacementPools(original, replacement.mcc$modern()), nativeName);
    }

}
