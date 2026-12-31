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
import net.minecraft.resources.ResourceLocation;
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
    private static final Map<ResourceLocation, Set<ResourceLocation>> HANDLED = new java.util.HashMap<>();
    private static final Set<String> GAME_NAMESPACES = Set.of("minecraft", "forge", "neoforge");

    /** Aliases this class put into registries for the open world, taken off when it closes. */
    private static final Map<Registry<?>, Set<ResourceLocation>> ADDED = new IdentityHashMap<>();
    /** The open world's aliases (applied from its save and made by remaps), written back with the snapshot. */
    private static final Map<ResourceLocation, Map<ResourceLocation, ResourceLocation>> ALIASES = new LinkedHashMap<>();
    /** Aliases of the open world this start has no use for, by registry: there is no mod of these versions now, or nobody makes the registry. */
    private static final Map<String, ListTag> UNUSED = new LinkedHashMap<>();
    /** Names (with ids) of the translated mods' namespaces per registry; built once (built-in registries are frozen after mod loading). */
    private static volatile Map<ResourceLocation, ListTag> names;

    /** The registries mods made with a Forge builder that did not say {@code disableSaving}, with their mod. */
    private static final Map<ResourceLocation, String> OF_MODS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The game's registries Forge saved ({@code GameData.init} without {@code disableSaving}), by their name here, with the one 1.14.4 gave them. */
    private static final class Saved {
        private static final Map<ResourceLocation, String> UP_TO_1152 = new LinkedHashMap<>();
        /** Not saved by 1.13.2. */
        private static final Set<ResourceLocation> SINCE_1144 = new HashSet<>();

        static {
            for (var kind : org.kylebeep.legacyconnector.core.MissingContent.Kind.values()) UP_TO_1152.put(kind.registry().key().location(), kind.key);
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
            UP_TO_1152.put(key.location(), "minecraft:" + name);
        }

        private static void since1144(ResourceKey<?> key, String name) {
            put(key, name);
            SINCE_1144.add(key.location());
        }
    }

    /**
     * A registry of the game that is data in 1.21.1 (it comes with the world, after its {@code level.dat}): what mods registered into it in code. The
     * game's own names count as present, they are its data fixers' work.
     */
    private static final class InCode extends net.minecraft.core.MappedRegistry<Object> {
        private static final Map<ResourceLocation, InCode> ALL = new LinkedHashMap<>();

        static {
            for (ResourceKey<?> key : List.of(Registries.BIOME, Registries.PAINTING_VARIANT)) ALL.put(key.location(), new InCode(key));
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private InCode(ResourceKey<?> key) {
            super((ResourceKey) key, com.mojang.serialization.Lifecycle.stable());
        }

        @Override
        public Set<ResourceLocation> keySet() {
            Set<ResourceLocation> names = new java.util.LinkedHashSet<>(org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recorded(key()).keySet());
            names.addAll(DataDrivenEntries1201.names(key()));
            return names;
        }

        @Override
        public boolean containsKey(ResourceLocation name) {
            return name.getNamespace().equals("minecraft") || org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recordedValue(key(), name) != null
                    || DataDrivenEntries1201.has(key(), name);
        }

        @Override
        public ResourceLocation getKey(Object value) {
            ResourceLocation name = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(key(), value);
            if (name == null) name = DataDrivenEntries1201.nameOf(key(), value);
            return name != null ? name : org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaName(value);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registry<Object> registry(ResourceLocation name) {
        Registry<Object> registry = (Registry<Object>) BuiltInRegistries.REGISTRY.get(name);
        if (registry != null) return registry;
        // the layer's own, which the game only has while there are mods for it
        return LegacyEnchantments.KEY.location().equals(name) ? (Registry) LegacyEnchantments.REGISTRY : InCode.ALL.get(name);
    }

    private MissingMappings1201() {
    }

    /** A mod's Forge builder made a registry whose names Forge kept in the world. */
    public static void made(ResourceLocation registry) {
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
        keepUnused(fml.getCompound(REGISTRIES), org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active());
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
            ListTag ids = fml.getCompound(REGISTRIES).getCompound(rn.toString()).getList("ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) {
                ResourceLocation key = ResourceLocation.tryParse(ids.getCompound(i).getString("K"));
                if (key == null || !failed.contains(key.getNamespace()) || registry.containsKey(registry.resolve(key))
                        || HANDLED.getOrDefault(rn, Set.of()).contains(key)) continue;
                org.kylebeep.legacyconnector.core.WorldQuestion.didNotLoad(key.getNamespace());
                org.kylebeep.legacyconnector.core.WorldQuestion.add(kind, key.toString());
            }
        });
    }

    /** {@code newer}: whether the namespace is now that of a mod for a version that did not ask. */
    static void question(CompoundTag fml, java.util.function.Predicate<String> newer) {
        CompoundTag asking = fml.getCompound(ASKING), made = fml.getCompound(MADE);
        if (asking.isEmpty()) return;
        Map<ResourceLocation, String> compared = new LinkedHashMap<>(Saved.UP_TO_1152);
        for (String name : made.getAllKeys()) {
            ResourceLocation rn = ResourceLocation.tryParse(name);
            if (rn == null) continue;
            String mod = made.getString(name);
            if (registry(rn) != null) compared.put(rn, name);
            else if (asking.contains(mod) && !newer.test(mod)) org.kylebeep.legacyconnector.core.WorldQuestion.registry(name);
        }
        compared.forEach((rn, kind) -> {
            Registry<?> registry = registry(rn);
            if (registry == null) return;
            ListTag ids = fml.getCompound(REGISTRIES).getCompound(rn.toString()).getList("ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) {
                ResourceLocation key = ResourceLocation.tryParse(ids.getCompound(i).getString("K"));
                if (key == null || !asking.contains(key.getNamespace()) || registry.containsKey(registry.resolve(key))) continue;
                if (Saved.SINCE_1144.contains(rn) && asking.getString(key.getNamespace()).equals("1.13.2")) continue;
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
        Map<ResourceLocation, ResourceKey<? extends Registry<?>>> data = Map.of(Registries.BIOME.location(), Registries.BIOME,
                Registries.PAINTING_VARIANT.location(), Registries.PAINTING_VARIANT, LegacyEnchantments.KEY.location(), Registries.ENCHANTMENT);
        ALIASES.forEach((rn, aliases) -> {
            if (data.containsKey(rn)) registries.registry(data.get(rn)).ifPresent(registry ->
                    aliases.forEach((from, to) -> org.kylebeep.legacyconnector.core.MissingContent.alias(registry, from, to)));
        });
    }

    /** Without them the next start with the mods would not know what was renamed long ago. */
    static void keepUnused(CompoundTag registries, boolean active) {
        UNUSED.clear();
        for (String name : registries.getAllKeys()) {
            ResourceLocation rn = ResourceLocation.tryParse(name);
            if (active && rn != null && registry(rn) != null) continue;
            ListTag aliases = registries.getCompound(name).getList("aliases", Tag.TAG_COMPOUND);
            if (!aliases.isEmpty()) UNUSED.put(name, aliases.copy());
        }
    }

    /** With no names beside them: what is gone was told when it went. */
    static void writeUnused(CompoundTag registries) {
        UNUSED.forEach((name, aliases) -> {
            if (registries.contains(name)) return;
            CompoundTag data = new CompoundTag();
            data.put("ids", new ListTag());
            data.put("aliases", aliases);
            registries.put(name, data);
        });
    }

    private static void read(CompoundTag fml) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) return;
        try {
            clear();
            apply(fml.getCompound(REGISTRIES), event -> {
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
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) {
            if (UNUSED.isEmpty()) return;
            if (!root.contains(FML, Tag.TAG_COMPOUND)) root.put(FML, new CompoundTag());
            CompoundTag registries = root.getCompound(FML).getCompound(REGISTRIES);
            writeUnused(registries);
            root.getCompound(FML).put(REGISTRIES, registries);
            return;
        }
        try {
            if (!root.contains(FML, Tag.TAG_COMPOUND)) root.put(FML, new CompoundTag());
            root.getCompound(FML).put(REGISTRIES, snapshot(contentNamespaces(org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds(),
                    legacyconnector.v1_20_1.ForgeApi1201::originalNamespace, id -> net.neoforged.fml.ModList.get().isLoaded(id))));
            writeUnused(root.getCompound(FML).getCompound(REGISTRIES));
            Map<String, String> asking = new LinkedHashMap<>();
            for (String id : org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds()) {
                String source = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(id);
                if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.before1165(source)) continue;
                for (String ns : contentNamespaces(Set.of(id), legacyconnector.v1_20_1.ForgeApi1201::originalNamespace, i -> net.neoforged.fml.ModList.get().isLoaded(i))) asking.put(ns, source);
            }
            writeAsking(root.getCompound(FML), asking);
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
        for (String registryName : registries.getAllKeys()) {
            ResourceLocation rn = ResourceLocation.tryParse(registryName);
            Registry<Object> registry = rn == null ? null : registry(rn);
            if (registry == null) continue;
            CompoundTag data = registries.getCompound(registryName);
            ListTag aliases = data.getList("aliases", Tag.TAG_COMPOUND);
            for (int i = 0; i < aliases.size(); i++) {
                CompoundTag a = aliases.getCompound(i);
                ResourceLocation from = ResourceLocation.tryParse(a.getString("K"));
                ResourceLocation to = ResourceLocation.tryParse(a.getString("V"));
                if (from != null && to != null) alias(rn, registry, from, to);
            }
            IForgeRegistry<Object> forge = RegistryManager.ACTIVE.getRegistry(rn);
            if (forge == null) forge = new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper<>((ResourceKey) registry.key());
            List<MissingMappingsEvent.Mapping<?>> missing = new ArrayList<>();
            ListTag ids = data.getList("ids", Tag.TAG_COMPOUND);
            for (int i = 0; i < ids.size(); i++) {
                CompoundTag e = ids.getCompound(i);
                ResourceLocation key = ResourceLocation.tryParse(e.getString("K"));
                if (key == null || registry.containsKey(registry.resolve(key))) continue;
                missing.add(new MissingMappingsEvent.Mapping<>(forge, registry, key, e.getInt("V")));
            }
            if (missing.isEmpty()) continue;
            missing.sort(null);
            try {
                post.accept(new MissingMappingsEvent((ResourceKey) ResourceKey.createRegistryKey(rn), forge, missing));
            } catch (Throwable t) {
                LOG.error("A listener of the missing entries of {} failed", rn, t);
            }
            int remapped = 0;
            List<ResourceLocation> failed = new ArrayList<>();
            List<ResourceLocation> left = new ArrayList<>();
            for (MissingMappingsEvent.Mapping<?> m : missing) {
                switch (m.getAction()) {
                    case REMAP -> {
                        ResourceLocation to = registry.getKey(m.getTarget());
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
            left.removeIf(key -> twin(rn, registry, key, org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime::upTo1165));
            LOG.info("World registry snapshot: {} name(s) of {} are gone, {} remapped by their mods", missing.size(), rn, remapped);
            if (!left.isEmpty()) LOG.warn("Entries of {} missing from this world's mods (they load as nothing): {}", rn, sample(left));
            if (!failed.isEmpty()) LOG.error("Mods asked to refuse this world for missing entries of {}: {}", rn, sample(failed));
        }
    }

    /**
     * Whether a name that is gone is found all the same: as the layer's deepslate form of an ore that was renamed, or of one that has no such form any more (then it
     * is the ore). {@code ours}: a mod of a version without deepslate, in which only the layer gives such names.
     */
    static boolean twin(ResourceLocation rn, Registry<?> registry, ResourceLocation key, java.util.function.Predicate<String> ours) {
        if (registry.containsKey(registry.resolve(key))) return true;
        String path = key.getPath(), suffix = org.kylebeep.legacyconnector.core.TwinNames.SUFFIX;
        if (registry != BuiltInRegistries.BLOCK && registry != BuiltInRegistries.ITEM || !path.endsWith(suffix) || !ours.test(key.getNamespace())) return false;
        ResourceLocation ore = key.withPath(path.substring(0, path.length() - suffix.length()));
        return registry.containsKey(registry.resolve(ore)) && alias(rn, registry, key, ore);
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
        Map<ResourceLocation, ListTag> n = names;
        if (n == null) names = n = collectNames(namespaces);
        CompoundTag out = new CompoundTag();
        Set<ResourceLocation> regs = new java.util.LinkedHashSet<>(n.keySet());
        regs.addAll(ALIASES.keySet());
        for (ResourceLocation rn : regs) {
            CompoundTag data = new CompoundTag();
            ListTag ids = n.get(rn);
            data.put("ids", ids == null ? new ListTag() : ids); // only written to disk, never changed
            ListTag aliases = new ListTag();
            for (Map.Entry<ResourceLocation, ResourceLocation> a : ALIASES.getOrDefault(rn, Map.of()).entrySet()) {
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

    /** The world is closed. */
    public static void clear() {
        UNUSED.clear();
        clearAliases();
    }

    /** Takes the open world's aliases off the registries. */
    public static void clearAliases() {
        synchronized (ADDED) {
            for (Map.Entry<Registry<?>, Set<ResourceLocation>> e : ADDED.entrySet()) {
                Map<ResourceLocation, ResourceLocation> map = aliasMap(e.getKey());
                if (map != null) e.getValue().forEach(map::remove);
            }
            ADDED.clear();
            FOLLOWED.clear();
            ALIASES.clear();
        }
    }

    /** For tests: forget the collected names. */
    static void resetNames() {
        names = null;
    }

    /** Aliases no mod made: the deepslate forms that went with their ore. What a mod or the save says of such a name comes first. */
    private static final Map<Registry<?>, Set<ResourceLocation>> FOLLOWED = new IdentityHashMap<>();

    /** Adds a registry alias for the open world ({@link #clear} takes it off again). */
    public static boolean alias(ResourceLocation rn, Registry<?> registry, ResourceLocation from, ResourceLocation to) {
        if (!add(rn, registry, from, to)) return false;
        // mods for versions with deepslate have their own such ores and answer for them
        String mod = from.getNamespace();
        if (org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(mod) && !org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.upTo1165(mod)) return true;
        org.kylebeep.legacyconnector.core.TwinNames.following(registry, from, to).forEach((old, now) -> {
            if (!registry.containsKey(registry.resolve(now)) || !add(rn, registry, old, now)) return;
            synchronized (ADDED) {
                FOLLOWED.computeIfAbsent(registry, k -> new HashSet<>()).add(old);
            }
        });
        return true;
    }

    private static boolean add(ResourceLocation rn, Registry<?> registry, ResourceLocation from, ResourceLocation to) {
        if (from.equals(to)) return false;
        synchronized (ADDED) {
            ALIASES.computeIfAbsent(rn, k -> new LinkedHashMap<>()).put(from, to);
            Map<ResourceLocation, ResourceLocation> map = aliasMap(registry);
            if (map != null && FOLLOWED.getOrDefault(registry, Set.of()).contains(from)) {
                FOLLOWED.get(registry).remove(from);
                map.remove(from);
            }
            boolean had = map != null && map.containsKey(from);
            try {
                registry.addAlias(from, to);
            } catch (RuntimeException e) { // a second target, or a ring (NeoForge 21.1.222: IllegalStateException)
                LOG.debug("Alias {} -> {} of {} not added: {}", from, to, rn, e.getMessage());
                return false;
            }
            if (!had) ADDED.computeIfAbsent(registry, k -> new HashSet<>()).add(from);
            return true;
        }
    }

    private static Map<ResourceLocation, ListTag> collectNames(Set<String> namespaces) {
        Map<ResourceLocation, ListTag> out = new LinkedHashMap<>();
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            ListTag ids = collect(registry, namespaces);
            if (!ids.isEmpty()) out.put(registry.key().location(), ids);
        }
        InCode.ALL.forEach((name, registry) -> {
            ListTag ids = collect(registry, namespaces);
            if (!ids.isEmpty()) out.put(name, ids);
        });
        return out;
    }

    private static <T> ListTag collect(Registry<T> registry, Set<String> namespaces) {
        ListTag ids = new ListTag();
        for (ResourceLocation key : registry.keySet()) {
            if (!namespaces.contains(key.getNamespace())) continue;
            CompoundTag e = new CompoundTag();
            e.putString("K", key.toString());
            e.putInt("V", registry instanceof InCode ? ids.size() : registry.getId(key));
            ids.add(e);
        }
        return ids;
    }

    @SuppressWarnings("unchecked")
    public static Map<ResourceLocation, ResourceLocation> aliasMap(Registry<?> registry) {
        if (registry instanceof org.kylebeep.legacyconnector.mixin.BaseMappedRegistryAliasesAccessor a) return a.legacyconnector$aliases();
        try {
            var f = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("aliases");
            f.setAccessible(true);
            return (Map<ResourceLocation, ResourceLocation>) f.get(registry);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static String sample(List<ResourceLocation> keys) {
        return keys.size() <= 12 ? keys.toString() : keys.subList(0, 12) + " and " + (keys.size() - 12) + " more";
    }
}
