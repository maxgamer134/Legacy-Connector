package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.MissingMappingsEvent;
import legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.20.1's missing-mappings step. Forge kept a snapshot of every registry's names in {@code level.dat} ({@code fml} / {@code Registries}); opening a
 * world whose snapshot names entries the game no longer has posted {@link MissingMappingsEvent} per registry, and each {@code remap} became a registry alias
 * (saved with the snapshot, so chunks written before the rename keep reading the new entry). NeoForge 1.21.1 keeps no snapshot and has no event: mods
 * that renamed or merged blocks, items, fluids or block entities between versions lost those entries in old worlds (they read as air or nothing).
 *
 * <p>Here, on opening a world: the snapshot in {@code level.dat} (Forge's own, for a world first played on Forge, or the one this class writes) is read;
 * its saved aliases are applied; the names the running registries lack are posted as the event on the game bus; remaps become NeoForge registry aliases
 * ({@code IRegistryExtension.addAlias}), which every lookup by name follows. On saving: the names of the translated mods' namespaces and the aliases are
 * written back in Forge's format. Aliases are taken off again when the server stops, so the next world starts from its own save.</p>
 *
 * <p>{@code fail()} is logged as an error and the world opens (Forge 1.13.2 to 1.15.2 put such a name in a list it never read), names left unhandled are
 * logged as a warning, as Forge 1.16.5 to 1.20.1 did. Up to 1.15.2 Forge asked the player about the unhandled ones: the mods of those versions are named
 * beside the snapshot, and what is gone of them goes to {@link org.kylebeep.legacyconnector.core.WorldQuestion}. Only the translated mods' namespaces are
 * written to the snapshot (Forge wrote every registry).</p>
 *
 * <p>Compared for them is what their Forge saved ({@link Saved}, and the registries mods make without {@code disableSaving}). A registry no installed mod
 * makes any more is a question of its own; its entries went with it.</p>
 */
public final class MissingMappings1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MissingMappings");
    public static final String FML = "fml";
    public static final String REGISTRIES = "Registries";
    /** Beside {@link #REGISTRIES}: the namespaces of the mods made for a version that asked, with that version. */
    static final String ASKING = "LegacyConnectorAsking";
    /** Beside it: the registries mods made and Forge saved, with the mod that made each. */
    static final String MADE = "LegacyConnectorRegistries";
    /** What the mods answered with ignore, warn or fail, by registry; only while a world is read. */
    private static final Map<Identifier, Set<Identifier>> HANDLED = new java.util.HashMap<>();
    private static final Set<String> GAME_NAMESPACES = Set.of("minecraft", "forge", "neoforge");

    /** Aliases this class put into registries for the open world, taken off when it closes. */
    private static final Map<Registry<?>, Set<Identifier>> ADDED = new IdentityHashMap<>();
    /** The open world's aliases (applied from its save and made by remaps), written back with the snapshot. */
    private static final Map<Identifier, Map<Identifier, Identifier>> ALIASES = new LinkedHashMap<>();
    /** Names (with ids) of the translated mods' namespaces per registry; built once (built-in registries are frozen after mod loading). */
    private static volatile Map<Identifier, ListTag> names;

    /** The registries mods made with a Forge builder that did not say {@code disableSaving}, with their mod. */
    private static final Map<Identifier, String> OF_MODS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The game's registries Forge saved ({@code GameData.init} without {@code disableSaving}), by their name here, with the one 1.14.4 gave them. */
    private static final class Saved {
        private static final Map<Identifier, String> UP_TO_1152 = new LinkedHashMap<>();
        /** Not saved by 1.13.2. */
        private static final Set<Identifier> SINCE_1144 = new HashSet<>();

        static {
            for (var kind : org.kylebeep.legacyconnector.core.MissingContent.Kind.values()) UP_TO_1152.put(kind.registry().key().identifier(), kind.key);
            put(Registries.BIOME, "biome");
            put(Registries.SOUND_EVENT, "sound_event");
            put(Registries.POTION, "potion");
            put(LegacyEnchantments.KEY, "enchantment");
            put(Registries.VILLAGER_PROFESSION, "villager_profession");
            since1144(Registries.FLUID, "fluid");
            since1144(Registries.PAINTING_VARIANT, "motive");
            since1144(Registries.STAT_TYPE, "stat_type");
            since1144(Registries.POINT_OF_INTEREST_TYPE, "point_of_interest_type");
            since1144(Registries.MEMORY_MODULE_TYPE, "memory_module_type");
        }

        private static void put(ResourceKey<?> key, String name) {
            UP_TO_1152.put(key.identifier(), "minecraft:" + name);
        }

        private static void since1144(ResourceKey<?> key, String name) {
            put(key, name);
            SINCE_1144.add(key.identifier());
        }
    }

    /**
     * A registry of the game that is data in 1.21.1 (it comes with the world, after its {@code level.dat}): what mods registered into it in code. The
     * game's own names count as present, they are its data fixers' work.
     */
    private static final class InCode extends net.minecraft.core.MappedRegistry<Object> {
        private static final Map<Identifier, InCode> ALL = new LinkedHashMap<>();

        static {
            for (ResourceKey<?> key : List.of(Registries.BIOME, Registries.PAINTING_VARIANT)) ALL.put(key.identifier(), new InCode(key));
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private InCode(ResourceKey<?> key) {
            super((ResourceKey) key, com.mojang.serialization.Lifecycle.stable());
        }

        @Override
        public Set<Identifier> keySet() {
            Set<Identifier> names = new java.util.LinkedHashSet<>(org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recorded(key()).keySet());
            names.addAll(DataDrivenEntries1201.names(key()));
            return names;
        }

        @Override
        public boolean containsKey(Identifier name) {
            return name.getNamespace().equals("minecraft") || org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recordedValue(key(), name) != null
                    || DataDrivenEntries1201.has(key(), name);
        }

        @Override
        public Identifier getKey(Object value) {
            Identifier name = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(key(), value);
            if (name == null) name = DataDrivenEntries1201.nameOf(key(), value);
            return name != null ? name : org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaName(value);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registry<Object> registry(Identifier name) {
        Registry<Object> registry = (Registry<Object>) BuiltInRegistries.REGISTRY.getValue(name);
        if (registry != null) return registry;
        // the layer's own, which the game only has while there are mods for it
        return LegacyEnchantments.KEY.identifier().equals(name) ? (Registry) LegacyEnchantments.REGISTRY : InCode.ALL.get(name);
    }

    private MissingMappings1201() {
    }

    /** A mod's Forge builder made a registry whose names Forge kept in the world. */
    public static void made(Identifier registry) {
        String mod = null;
        if (net.neoforged.fml.ModList.get() != null) {
            var container = net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
            if (container != null && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(container.getModId())) mod = container.getModId();
        }
        OF_MODS.put(registry, mod != null ? mod : registry.getNamespace());
    }

    /** {@code CommonHooks.readAdditionalLevelSaveData}: the world's {@code level.dat} root, read before any chunk loads. */
    public static void onLevelRead(CompoundTag root) {
        HANDLED.clear();
        CompoundTag fml = org.kylebeep.legacyconnector.core.UnitWorlds.newerNames(root);
        read(fml);
        try {
            question(fml, id -> net.neoforged.fml.ModList.get().isLoaded(id)
                    && !org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.before1165(org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(id)));
            Set<String> failed = new HashSet<>(org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.failed().keySet());
            for (String id : org.kylebeep.legacyconnector.core.flags.Flags.FORGE1201_LEFT_OUT.get("").split(",")) if (!id.isBlank()) failed.add(id);
            questionFailed(fml, contentNamespaces(failed, legacyconnector.v1_20_1.ForgeApi1201::originalNamespace,
                    id -> net.neoforged.fml.ModList.get().isLoaded(id)));
        } catch (Throwable t) {
            LOG.error("Reading the missing names of the world failed", t);
        }
    }

    /**
     * Forge 1.16.5 to 1.20.1 only logged what was missing, and so does the layer for a mod that was taken out. A mod that is installed and did not load
     * (an update of the mod or of the layer broke it, or it was left out after that) is another matter: its blocks and items are asked about before the
     * world is written without them. {@code failed}: the namespaces of those mods.
     */
    static void questionFailed(CompoundTag fml, Set<String> failed) {
        if (failed.isEmpty()) return;
        Saved.UP_TO_1152.forEach((rn, kind) -> {
            Registry<?> registry = registry(rn);
            if (registry == null) return;
            ListTag ids = org.kylebeep.legacyconnector.core.OldNbt.list(fml.getCompoundOrEmpty(REGISTRIES).getCompoundOrEmpty(rn.toString()), "ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) {
                Identifier key = Identifier.tryParse(ids.getCompoundOrEmpty(i).getStringOr("K", ""));
                if (key == null || !failed.contains(key.getNamespace()) || registry.containsKey(registry.resolve(key))
                        || HANDLED.getOrDefault(rn, Set.of()).contains(key)) continue;
                org.kylebeep.legacyconnector.core.WorldQuestion.didNotLoad(key.getNamespace());
                org.kylebeep.legacyconnector.core.WorldQuestion.add(kind, key.toString());
            }
        });
    }

    /** {@code newer}: whether the namespace is now that of a mod for a version that did not ask. */
    static void question(CompoundTag fml, java.util.function.Predicate<String> newer) {
        CompoundTag asking = fml.getCompoundOrEmpty(ASKING), made = fml.getCompoundOrEmpty(MADE);
        if (asking.isEmpty()) return;
        Map<Identifier, String> compared = new LinkedHashMap<>(Saved.UP_TO_1152);
        for (String name : made.keySet()) {
            Identifier rn = Identifier.tryParse(name);
            if (rn == null) continue;
            String mod = made.getStringOr(name, "");
            if (registry(rn) != null) compared.put(rn, name);
            else if (asking.contains(mod) && !newer.test(mod)) org.kylebeep.legacyconnector.core.WorldQuestion.registry(name);
        }
        compared.forEach((rn, kind) -> {
            Registry<?> registry = registry(rn);
            if (registry == null) return;
            ListTag ids = org.kylebeep.legacyconnector.core.OldNbt.list(fml.getCompoundOrEmpty(REGISTRIES).getCompoundOrEmpty(rn.toString()), "ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) {
                Identifier key = Identifier.tryParse(ids.getCompoundOrEmpty(i).getStringOr("K", ""));
                if (key == null || !asking.contains(key.getNamespace()) || registry.containsKey(registry.resolve(key))) continue;
                if (Saved.SINCE_1144.contains(rn) && asking.getStringOr(key.getNamespace(), "").equals("1.13.2")) continue;
                if (newer.test(key.getNamespace()) || HANDLED.getOrDefault(rn, Set.of()).contains(key)) continue;
                org.kylebeep.legacyconnector.core.WorldQuestion.add(kind, key.toString());
            }
        });
    }

    /** What {@link #question} needs to know at the next opening; {@code asking}: namespace to version. */
    static void writeAsking(CompoundTag fml, Map<String, String> asking) {
        if (asking.isEmpty()) return;
        CompoundTag mods = new CompoundTag(), made = new CompoundTag();
        asking.forEach(mods::putString);
        // one whose register is on no event bus never reaches the game: it would be missed at every opening
        OF_MODS.forEach((registry, mod) -> {
            if (registry(registry) != null) made.putString(registry.toString(), mod);
        });
        fml.put(ASKING, mods);
        if (!made.isEmpty()) fml.put(MADE, made);
    }

    /** The registries that come with the world are there, no chunk or stack is read yet: the old names find the entries in them too. */
    public static void onServerStarting(net.minecraft.core.RegistryAccess registries) {
        if (ALIASES.isEmpty()) return;
        Map<Identifier, ResourceKey<? extends Registry<?>>> data = Map.of(Registries.BIOME.identifier(), Registries.BIOME,
                Registries.PAINTING_VARIANT.identifier(), Registries.PAINTING_VARIANT, LegacyEnchantments.KEY.identifier(), Registries.ENCHANTMENT);
        ALIASES.forEach((rn, aliases) -> {
            if (data.containsKey(rn)) registries.lookup(data.get(rn)).ifPresent(registry ->
                    aliases.forEach((from, to) -> org.kylebeep.legacyconnector.core.MissingContent.alias(registry, from, to)));
        });
    }

    private static void read(CompoundTag fml) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) return;
        try {
            clear();
            apply(fml.getCompoundOrEmpty(REGISTRIES), event -> {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
                // Forge 1.16.5-1.18.2 mods: the same names as RegistryEvent.MissingMappings on their own buses, before the remaps are read
                org.kylebeep.legacyconnector.v1_18_2.migrate.MissingMappings1182.post(event, org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds());
            });
        } catch (Throwable t) {
            LOG.error("Reading the registry snapshot of the world failed; missing entries are not remapped", t);
        }
    }

    /** {@code CommonHooks.writeAdditionalLevelSaveData}: adds the snapshot to the {@code fml} compound NeoForge just wrote. */
    public static void onLevelWrite(CompoundTag root) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) return;
        try {
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(root, FML, Tag.TAG_COMPOUND)) root.put(FML, new CompoundTag());
            root.getCompoundOrEmpty(FML).put(REGISTRIES, snapshot(contentNamespaces(org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds(),
                    legacyconnector.v1_20_1.ForgeApi1201::originalNamespace, id -> net.neoforged.fml.ModList.get().isLoaded(id))));
            Map<String, String> asking = new LinkedHashMap<>();
            for (String id : org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds()) {
                String source = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(id);
                if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.before1165(source)) continue;
                for (String ns : contentNamespaces(Set.of(id), legacyconnector.v1_20_1.ForgeApi1201::originalNamespace, i -> net.neoforged.fml.ModList.get().isLoaded(i))) asking.put(ns, source);
            }
            writeAsking(root.getCompoundOrEmpty(FML), asking);
        } catch (Throwable t) {
            LOG.error("Writing the registry snapshot of the world failed", t);
        }
    }

    /** The server stopped: the world's aliases come off the registries. */
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        clear();
    }

    /** Applies a snapshot ({@code Registries} compound): saved aliases, then one event per registry with names the game lacks, then the remaps. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void apply(CompoundTag registries, Consumer<MissingMappingsEvent> post) {
        for (String registryName : registries.keySet()) {
            Identifier rn = Identifier.tryParse(registryName);
            Registry<Object> registry = rn == null ? null : registry(rn);
            if (registry == null) continue;
            CompoundTag data = registries.getCompoundOrEmpty(registryName);
            ListTag aliases = org.kylebeep.legacyconnector.core.OldNbt.list(data, "aliases", Tag.TAG_COMPOUND);
            for (int i = 0; i < aliases.size(); i++) {
                CompoundTag a = aliases.getCompoundOrEmpty(i);
                Identifier from = Identifier.tryParse(a.getStringOr("K", ""));
                Identifier to = Identifier.tryParse(a.getStringOr("V", ""));
                if (from != null && to != null) alias(rn, registry, from, to);
            }
            IForgeRegistry<Object> forge = RegistryManager.ACTIVE.getRegistry(rn);
            if (forge == null) forge = new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper<>((ResourceKey) registry.key());
            List<MissingMappingsEvent.Mapping<?>> missing = new ArrayList<>();
            ListTag ids = org.kylebeep.legacyconnector.core.OldNbt.list(data, "ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) {
                CompoundTag e = ids.getCompoundOrEmpty(i);
                Identifier key = Identifier.tryParse(e.getStringOr("K", ""));
                if (key == null || registry.containsKey(registry.resolve(key))) continue;
                missing.add(new MissingMappingsEvent.Mapping<>(forge, registry, key, e.getIntOr("V", 0)));
            }
            if (missing.isEmpty()) continue;
            missing.sort(null);
            try {
                post.accept(new MissingMappingsEvent((ResourceKey) ResourceKey.createRegistryKey(rn), forge, missing));
            } catch (Throwable t) {
                LOG.error("A listener of the missing entries of {} failed", rn, t);
            }
            int remapped = 0;
            List<Identifier> failed = new ArrayList<>();
            List<Identifier> left = new ArrayList<>();
            for (MissingMappingsEvent.Mapping<?> m : missing) {
                switch (m.getAction()) {
                    case REMAP -> {
                        Identifier to = registry.getKey(m.getTarget());
                        if (to != null && alias(rn, registry, m.getKey(), to)) remapped++;
                    }
                    case FAIL -> failed.add(m.getKey());
                    // the game's own renames between versions are its data fixers' work, not a mod's
                    case DEFAULT, WARN -> {
                        if (!GAME_NAMESPACES.contains(m.getKey().getNamespace())) left.add(m.getKey());
                    }
                    case IGNORE -> {
                    }
                }
                if (m.getAction() != MissingMappingsEvent.Action.DEFAULT && m.getAction() != MissingMappingsEvent.Action.REMAP) HANDLED.computeIfAbsent(rn, k -> new HashSet<>()).add(m.getKey());
            }
            LOG.info("World registry snapshot: {} name(s) of {} are gone, {} remapped by their mods", missing.size(), rn, remapped);
            if (!left.isEmpty()) LOG.warn("Entries of {} missing from this world's mods (they load as nothing): {}", rn, sample(left));
            if (!failed.isEmpty()) LOG.error("Mods asked to refuse this world for missing entries of {}: {}", rn, sample(failed));
        }
    }

    /**
     * The namespaces the translated mods register in: their ids, and for a mod renamed because its id is reserved ({@code <id>_legacy}) the original one,
     * which its content keeps. A library copy beside its installed native build is left alone: that namespace is the native mod's.
     */
    public static Set<String> contentNamespaces(Set<String> modIds, java.util.function.UnaryOperator<String> original, java.util.function.Predicate<String> loaded) {
        Set<String> out = new HashSet<>(modIds);
        for (String id : modIds) {
            String own = original.apply(id);
            if (!own.equals(id) && !loaded.test(own)) out.add(own);
        }
        return out;
    }

    /** The snapshot to save: per registry the names of the given namespaces (with their ids) and the world's aliases. */
    public static CompoundTag snapshot(Set<String> namespaces) {
        Map<Identifier, ListTag> n = names;
        if (n == null) names = n = collectNames(namespaces);
        CompoundTag out = new CompoundTag();
        Set<Identifier> regs = new java.util.LinkedHashSet<>(n.keySet());
        regs.addAll(ALIASES.keySet());
        for (Identifier rn : regs) {
            CompoundTag data = new CompoundTag();
            ListTag ids = n.get(rn);
            data.put("ids", ids == null ? new ListTag() : ids); // only written to disk, never changed
            ListTag aliases = new ListTag();
            for (Map.Entry<Identifier, Identifier> a : ALIASES.getOrDefault(rn, Map.of()).entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putString("K", a.getKey().toString());
                t.putString("V", a.getValue().toString());
                aliases.add(t);
            }
            data.put("aliases", aliases);
            out.put(rn.toString(), data);
        }
        return out;
    }

    /** Takes the open world's aliases off the registries. */
    public static void clear() {
        synchronized (ADDED) {
            for (Map.Entry<Registry<?>, Set<Identifier>> e : ADDED.entrySet()) {
                Map<Identifier, Identifier> map = aliasMap(e.getKey());
                if (map != null) e.getValue().forEach(map::remove);
            }
            ADDED.clear();
            ALIASES.clear();
        }
    }

    /** For tests: forget the collected names. */
    static void resetNames() {
        names = null;
    }

    /** Adds a registry alias for the open world ({@link #clear} takes it off again). */
    public static boolean alias(Identifier rn, Registry<?> registry, Identifier from, Identifier to) {
        if (from.equals(to)) return false;
        synchronized (ADDED) {
            ALIASES.computeIfAbsent(rn, k -> new LinkedHashMap<>()).put(from, to);
            Map<Identifier, Identifier> map = aliasMap(registry);
            boolean had = map != null && map.containsKey(from);
            try {
                registry.addAlias(from, to);
            } catch (IllegalArgumentException e) {
                LOG.debug("Alias {} -> {} of {} not added: {}", from, to, rn, e.getMessage());
                return false;
            }
            if (!had) ADDED.computeIfAbsent(registry, k -> new HashSet<>()).add(from);
            return true;
        }
    }

    private static Map<Identifier, ListTag> collectNames(Set<String> namespaces) {
        Map<Identifier, ListTag> out = new LinkedHashMap<>();
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            ListTag ids = collect(registry, namespaces);
            if (!ids.isEmpty()) out.put(registry.key().identifier(), ids);
        }
        InCode.ALL.forEach((name, registry) -> {
            ListTag ids = collect(registry, namespaces);
            if (!ids.isEmpty()) out.put(name, ids);
        });
        return out;
    }

    private static <T> ListTag collect(Registry<T> registry, Set<String> namespaces) {
        ListTag ids = new ListTag();
        for (Identifier key : registry.keySet()) {
            if (!namespaces.contains(key.getNamespace())) continue;
            CompoundTag e = new CompoundTag();
            e.putString("K", key.toString());
            e.putInt("V", registry instanceof InCode ? ids.size() : registry.getId(key));
            ids.add(e);
        }
        return ids;
    }

    @SuppressWarnings("unchecked")
    private static Map<Identifier, Identifier> aliasMap(Registry<?> registry) {
        if (registry instanceof org.kylebeep.legacyconnector.mixin.BaseMappedRegistryAliasesAccessor a) return a.legacyconnector$aliases();
        try {
            var f = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("aliases");
            f.setAccessible(true);
            return (Map<Identifier, Identifier>) f.get(registry);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static String sample(List<Identifier> keys) {
        return keys.size() <= 12 ? keys.toString() : keys.subList(0, 12) + " and " + (keys.size() - 12) + " more";
    }
}
