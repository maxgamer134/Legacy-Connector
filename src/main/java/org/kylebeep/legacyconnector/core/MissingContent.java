package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.backport.BackportWorlds;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Blocks, items, entities and potion effects a world was saved with that its legacy mods (1.7.10 to 1.12.2) do not register any more, and for 1.12.2 the
 * entries of every other registry Forge saved (biomes, sounds, potions, enchantments, villager professions, mods' own). FML kept the names in {@code level.dat} and asked
 * the mods when the world was opened ({@code FMLMissingMappingsEvent}, 1.12 {@code RegistryEvent.MissingMappings}); what was renamed stayed in the world
 * (entities and effects: 1.12 only, the older event knew blocks and items).
 *
 * <p>Here {@code level.dat} gets the modern id, the mod's own name and the subtype of every one of a legacy mod. On opening a world the names
 * that are gone are handed to the platform of their version ({@link Lane#ask}), once per legacy name as in FML, and what the mods answer becomes a registry
 * alias of every subtype (see {@link MissingMappings1201}, which does the same for the in-place versions). The aliases are saved and leave with the world.</p>
 *
 * <p>A name no mod answers for is one the player is asked about before the world opens ({@link WorldQuestion}); one that a mod still has under another
 * modern id (the layer named it differently in an earlier version) gets an alias instead.</p>
 *
 * <p>The other registries go by the name they had in Forge ({@code minecraft:biomes}) and are compared by the mods' own names; a world that was saved before
 * they were written down says nothing about them. A registry no mod makes any more was a question of its own.</p>
 */
public final class MissingContent {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MissingMappings");
    static final String KEY = "legacyconnector_names";

    /** What has names in a world; the save's name of the kind is the lower case one. */
    public enum Kind {
        BLOCK(BuiltInRegistries.BLOCK), ITEM(BuiltInRegistries.ITEM), ENTITY(BuiltInRegistries.ENTITY_TYPE), EFFECT(BuiltInRegistries.MOB_EFFECT);

        final Registry<?> registry;
        public final String key = name().toLowerCase(java.util.Locale.ROOT);

        Kind(Registry<?> registry) {
            this.registry = registry;
        }

        public Registry<?> registry() {
            return registry;
        }
    }

    /** One name that is gone; {@link #target} is what a mod named instead (its version's block, item, entity entry or potion). */
    public static final class Missing {
        /** Null for an entry of another {@link #registry}. */
        public final Kind kind;
        /** The registry's name in its version; null for one of a {@link #kind}. */
        public final String registry;
        public final String name;
        public final int id;
        public Object target;
        /** A mod dealt with it without a replacement (ignore, warn, or only the item of a block is gone). */
        public boolean handled;
        /** A mod does not want the world opened without it. */
        public boolean refused;
        /** The registry made something to stand in for it: its name stays in the world. */
        public boolean kept;

        public Missing(Kind kind, String name, int id) {
            this(kind, null, name, id);
        }

        public Missing(String registry, String name, int id) {
            this(null, registry, name, id);
        }

        private Missing(Kind kind, String registry, String name, int id) {
            this.kind = kind;
            this.registry = registry;
            this.name = name;
            this.id = id;
        }
    }

    public interface Names {
        void add(Kind kind, ResourceLocation modern, String legacyName, int meta);
    }

    /** The other registries a version saved; {@code modern}: the id of the entry in the modern game, null when it has none. */
    public interface Entries {
        void registry(String registry);

        void add(String registry, String name, ResourceLocation modern);
    }

    /** The registries Forge itself made and saved, besides those of a {@link Kind}: there with or without mods. */
    private static final List<String> FORGES = List.of("minecraft:biomes", "minecraft:soundevents", "minecraft:potiontypes", "minecraft:enchantments", "minecraft:villagerprofessions");

    /** What a legacy version's platform knows of its own content. */
    public interface Lane {
        void collect(Names out);

        /** Posts the version's event to its mods and writes the answers into {@code missing}. */
        void ask(List<Missing> missing);

        /** The modern id of the target a mod named, or null. */
        ResourceLocation idOf(Kind kind, Object target, int meta);

        /** The Minecraft version each of its mods was made for, by the namespace of the mod's names; empty for a version whose mods all asked alike. */
        default Map<String, String> sources() {
            return Map.of();
        }

        /** Whether a mod still registers an entry that is not in the modern game: the layer lost it, the mod did not give it up. */
        default boolean registers(Kind kind, String name) {
            return false;
        }

        /** Whether the mod is there and did not load, or not all of it: what it has is not lost yet. */
        default boolean failed(String namespace) {
            return WorldQuestion.failed(namespace);
        }

        /** Every other registry the version saved, and what its mods registered there. Nothing for a version that did not ask about them. */
        default void entries(Entries out) {}

        default boolean hasRegistry(String registry) {
            return FORGES.contains(registry);
        }

        default boolean has(String registry, String name) {
            return false;
        }

        /** The name of the entry a mod named instead, in the registry of {@code missing}; null for none. */
        default String nameOf(Missing missing) {
            return null;
        }

        /** Lets the old name find the entry of the new one in the version's own registry until {@code undo} is run; the entry's modern id, or null. */
        default ResourceLocation alias(String registry, String from, String to, java.util.function.Consumer<Runnable> undo) {
            return null;
        }

        /** The modern registry the entries are in, or null. */
        default net.minecraft.resources.ResourceKey<? extends Registry<?>> modern(String registry) {
            return null;
        }
    }

    /** A name of the open world that is another entry's now; {@code modern}: the id it had in the modern game, or null. */
    private record Moved(String version, String registry, String from, String to, ResourceLocation modern) {}

    private static final List<Moved> MOVED = new ArrayList<>();
    /** Names of the open world with a stand-in, by version and registry. */
    private static final Map<String, Map<String, List<CompoundTag>>> KEPT = new LinkedHashMap<>();
    /** The version each stand-in's mod was made for, as in {@link #SOURCES}: that mod may be gone. */
    private static final Map<String, Map<String, String>> KEPT_SOURCES = new LinkedHashMap<>();
    /** Modern aliases for the registries that come with the world. */
    private static final Map<net.minecraft.resources.ResourceKey<? extends Registry<?>>, Map<ResourceLocation, ResourceLocation>> WORLDS = new LinkedHashMap<>();
    /** What closing the world takes off the versions' registries again. */
    private static final List<Runnable> UNDO = new ArrayList<>();

    /**
     * Versions hosted as 1.12.2 whose Forge asked about missing blocks and items alone ({@code PersistentRegistryManager.injectSnapshot} fired the event for
     * those two): an entry of another registry was dropped without a word. About a whole registry that is gone 1.10.2 and 1.11.2 asked; 1.8.9 and 1.9.4
     * closed the world with no choice, where the layer asks on purpose: that leaves the player one.
     */
    private static final java.util.Set<String> BLOCKS_AND_ITEMS_ONLY = java.util.Set.of("1.8.9", "1.9.4", "1.10.2", "1.11.2");
    /** Beside the names: hosting version to namespace to the version the mod was made for. */
    private static final String SOURCES = "sources";
    private static CompoundTag sources;

    /** The open world's aliases. */
    private static final Map<Kind, Map<ResourceLocation, ResourceLocation>> ALIASES = new LinkedHashMap<>();
    /** Aliases of the open world that lead to nothing now, by {@link Kind#key}: their mod may come back, or rename the target. */
    private static final Map<String, Map<ResourceLocation, ResourceLocation>> WAITING = new LinkedHashMap<>();
    /** The same for the entries of the other registries. */
    private static final List<Moved> WAITING_MOVED = new ArrayList<>();
    /** What a later build wrote beside the parts known here, by the compound it was in ("" for the whole). */
    private static final Map<String, CompoundTag> UNKNOWN = new LinkedHashMap<>();
    /** Lists of the open world that could not be read, as they were. */
    static final String UNREADABLE = KEY + "_unreadable";
    private static final CompoundTag UNREAD = new CompoundTag();
    /** The names to save; the registries do not change once a world opens. */
    private static CompoundTag names;

    private MissingContent() {}

    public static void onLevelRead(CompoundTag root) {
        try {
            if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) MissingMappings1201.clearAliases();
            readFile(root, lanes());
        } catch (Throwable t) {
            LOG.error("Reading the legacy names of the world failed; renamed content is not remapped", t);
        }
    }

    static void readFile(CompoundTag root, Map<String, Lane> lanes) {
        forgetUnread();
        for (String key : root.getAllKeys()) if (key.startsWith(UNREADABLE)) UNREAD.put(key, root.get(key).copy());
        Tag saved = root.get(KEY);
        String wrong = saved == null ? null : SavedNames.problem(saved);
        if (wrong != null) unread(saved, wrong);
        CompoundTag names = saved instanceof CompoundTag c ? c : new CompoundTag();
        try {
            BackportWorlds.opened(names);
            read(names, lanes);
        } catch (RuntimeException | LinkageError e) {
            if (wrong == null) unread(saved, e.toString());
            throw e;
        }
    }

    /** The world is saved with a new list from now on; the old one stays beside it for whoever can still make something of it. */
    private static void unread(Tag saved, String why) {
        if (saved == null) return;
        String keep = UNREADABLE;
        for (int n = 2; UNREAD.contains(keep); n++) {
            if (saved.equals(UNREAD.get(keep))) return;
            keep = UNREADABLE + n;
        }
        UNREAD.put(keep, saved.copy());
        LOG.error("The names of old blocks and items saved with this world cannot be read completely ({}). What can be read is used; content a mod renamed may be"
                + " missing. The list as it was stays in level.dat as {}", why, keep);
    }

    private static void forgetUnread() {
        for (String key : List.copyOf(UNREAD.getAllKeys())) UNREAD.remove(key);
    }

    public static void onLevelWrite(CompoundTag root) {
        for (String key : UNREAD.getAllKeys()) root.put(key, UNREAD.get(key));
        try {
            CompoundTag out = write(lanes());
            BackportWorlds.saved(out);
            if (!out.isEmpty()) root.put(KEY, out);
        } catch (Throwable t) {
            LOG.error("Writing the legacy names of the world failed", t);
        }
    }

    /** The world's own registries (biomes, enchantments) are there, no chunk or stack is read yet. */
    public static void onServerStarting(net.minecraft.core.RegistryAccess registries) {
        WORLDS.forEach((key, aliases) -> registries.registry(key).ifPresent(registry -> aliases.forEach((from, to) -> alias(registry, from, to))));
        MissingMappings1201.onServerStarting(registries);
    }

    public static void alias(Registry<?> registry, ResourceLocation from, ResourceLocation to) {
        if (from.equals(to) || registry.containsKey(from) || !registry.containsKey(registry.resolve(to))) return;
        try {
            registry.addAlias(from, to);
        } catch (RuntimeException e) { // a second target, or a ring (NeoForge 21.1.222: IllegalStateException)
            LOG.debug("Alias {} -> {} of {} not added: {}", from, to, registry.key().location(), e.getMessage());
        }
    }

    /** What a version changed for the open world alone, taken back when it closes. */
    public static void undo(Runnable run) {
        UNDO.add(run);
    }

    private static void clear() {
        ALIASES.clear();
        WAITING.clear();
        WAITING_MOVED.clear();
        UNKNOWN.clear();
        MOVED.clear();
        KEPT.clear();
        KEPT_SOURCES.clear();
        WORLDS.clear();
        UNDO.forEach(Runnable::run);
        UNDO.clear();
    }

    public static void onServerStopped() {
        clear();
        forgetUnread();
        MissingMappings1201.clear();
        WorldNotes.clear();
        UnreadWorld.forget();
    }

    private static Map<String, Lane> lanes() {
        Map<String, Lane> out = new LinkedHashMap<>();
        for (LegacyPlatform p : LegacyMods.platforms()) {
            Lane lane = p.missingContent();
            if (lane != null) out.put(p.version(), lane);
        }
        return out;
    }

    /** The lists of this start, by version as they are saved. */
    static CompoundTag today() {
        return collect(lanes())[0]; // not kept: the registries may still change until the world is saved
    }

    /** Whether a name only leads somewhere because the open world says so. */
    static boolean ofAWorld(Kind kind, ResourceLocation name) {
        return ALIASES.getOrDefault(kind, Map.of()).containsKey(name);
    }

    /** What is in the game now: the lists and, for 1.7.10 and its like, where each mod came from. */
    private static CompoundTag[] collect(Map<String, Lane> lanes) {
        CompoundTag names = new CompoundTag();
        CompoundTag sources = new CompoundTag();
        lanes.forEach((version, lane) -> {
            CompoundTag made = new CompoundTag();
            lane.sources().forEach(made::putString);
            if (!made.isEmpty()) sources.put(version, made);
            CompoundTag kinds = new CompoundTag();
            lane.collect((kind, modern, legacyName, meta) -> {
                if (!kinds.contains(kind.key)) kinds.put(kind.key, new ListTag());
                CompoundTag e = new CompoundTag();
                e.putString("K", modern.toString());
                if (!legacyName.equals(modern.toString())) e.putString("N", legacyName);
                if (meta != 0) e.putInt("M", meta);
                ((ListTag) kinds.get(kind.key)).add(e);
            });
            CompoundTag registries = new CompoundTag();
            lane.entries(new Entries() {
                @Override
                public void registry(String registry) {
                    if (!registries.contains(registry)) registries.put(registry, new ListTag());
                }

                @Override
                public void add(String registry, String name, ResourceLocation modern) {
                    registry(registry);
                    ((ListTag) registries.get(registry)).add(entry(name, modern));
                }
            });
            if (!registries.isEmpty()) kinds.put(REGISTRIES, registries);
            CompoundTag twins = TwinNames.saved(version);
            if (!twins.isEmpty()) kinds.put(TWINS, twins);
            if (!kinds.isEmpty()) names.put(version, kinds);
        });
        return new CompoundTag[] {names, sources};
    }

    static synchronized CompoundTag write(Map<String, Lane> lanes) {
        if (names == null) {
            CompoundTag[] now = collect(lanes);
            names = now[0];
            sources = now[1];
        }
        CompoundTag out = new CompoundTag();
        CompoundTag all = withUnknown(KEPT.isEmpty() ? names : withKept());
        if (!all.isEmpty()) out.put("names", all); // only written to disk, never changed
        CompoundTag of = KEPT_SOURCES.isEmpty() ? sources : sources.copy();
        KEPT_SOURCES.forEach((version, mods) -> mods.forEach((mod, from) -> {
            CompoundTag made = of.getCompound(version);
            if (!made.contains(mod)) made.putString(mod, from); // an installed mod says it itself
            of.put(version, made);
        }));
        if (!of.isEmpty()) out.put(SOURCES, of);
        ListTag moved = new ListTag();
        List<Moved> moves = new ArrayList<>(MOVED);
        moves.addAll(WAITING_MOVED);
        for (Moved m : moves) {
            CompoundTag e = entry(m.from, m.modern);
            e.putString("Version", m.version);
            e.putString("Registry", m.registry);
            e.putString("To", m.to);
            moved.add(e);
        }
        if (!moved.isEmpty()) out.put("moved", moved);
        CompoundTag aliases = new CompoundTag();
        Map<String, Map<ResourceLocation, ResourceLocation>> byKind = new LinkedHashMap<>();
        ALIASES.forEach((kind, map) -> byKind.put(kind.key, new LinkedHashMap<>(map)));
        WAITING.forEach((kind, map) -> map.forEach(byKind.computeIfAbsent(kind, k -> new LinkedHashMap<>())::putIfAbsent));
        byKind.forEach((kind, map) -> {
            ListTag list = new ListTag();
            map.forEach((from, to) -> {
                CompoundTag e = new CompoundTag();
                e.putString("K", from.toString());
                e.putString("V", to.toString());
                list.add(e);
            });
            aliases.put(kind, list);
        });
        addMissing(aliases, UNKNOWN.get("aliases"));
        if (!aliases.isEmpty()) out.put("aliases", aliases);
        addMissing(out, UNKNOWN.get(""));
        return out;
    }

    /** What a later build keeps for a version, beside what is known here. */
    private static CompoundTag withUnknown(CompoundTag names) {
        CompoundTag out = names;
        for (String version : UNKNOWN.keySet()) {
            if (!version.startsWith("names.")) continue;
            if (out == names) out = shallow(names);
            CompoundTag kinds = shallow(out.getCompound(version.substring(6)));
            addMissing(kinds, UNKNOWN.get(version));
            out.put(version.substring(6), kinds);
        }
        return out;
    }

    private static CompoundTag shallow(CompoundTag tag) {
        CompoundTag out = new CompoundTag();
        for (String key : tag.getAllKeys()) out.put(key, tag.get(key));
        return out;
    }

    private static void addMissing(CompoundTag into, CompoundTag from) {
        if (from != null) for (String key : from.getAllKeys()) if (!into.contains(key)) into.put(key, from.get(key));
    }

    /** Beside the kinds of a version: its other registries. */
    static final String REGISTRIES = "registries";
    /** Beside them: the deepslate forms the layer gave the version's ores. Not among the kinds: no mod has ever had these names. */
    static final String TWINS = "twins";

    private static CompoundTag entry(String name, ResourceLocation modern) {
        CompoundTag e = new CompoundTag();
        e.putString("N", name);
        if (modern != null && !modern.toString().equals(name)) e.putString("K", modern.toString());
        return e;
    }

    private static CompoundTag withKept() {
        CompoundTag all = names.copy();
        KEPT.forEach((version, registries) -> registries.forEach((registry, entries) -> {
            CompoundTag saved = all.getCompound(version).getCompound(REGISTRIES);
            if (saved.get(registry) instanceof ListTag list) list.addAll(entries);
        }));
        return all;
    }

    private record Saved(ResourceLocation modern, int meta) {}

    static void read(CompoundTag saved, Map<String, Lane> lanes) {
        clear();
        UNKNOWN.putAll(SavedNames.unknown(saved));
        ListTag moves = saved.getList("moved", Tag.TAG_COMPOUND);
        List<Moved> open = new ArrayList<>(); // the name it moved to is gone as well by now
        for (int i = 0; i < moves.size(); i++) {
            CompoundTag e = moves.getCompound(i);
            Moved m = new Moved(e.getString("Version"), e.getString("Registry"), e.getString("N"), e.getString("To"), modernOf(e));
            if (!move(lanes.get(m.version), m)) open.add(m);
        }
        CompoundTag aliases = saved.getCompound("aliases");
        for (Kind kind : Kind.values()) {
            ListTag list = aliases.getList(kind.key, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation from = ResourceLocation.tryParse(list.getCompound(i).getString("K")), to = ResourceLocation.tryParse(list.getCompound(i).getString("V"));
                if (from != null && to != null && !from.equals(to) && !alias(kind, from, to)) WAITING.computeIfAbsent(kind.key, k -> new LinkedHashMap<>()).put(from, to);
            }
        }
        // a version none of whose mods is left has names here all the same
        java.util.Set<String> versions = new java.util.LinkedHashSet<>(lanes.keySet());
        versions.addAll(saved.getCompound("names").getAllKeys());
        versions.forEach(version -> {
            Lane lane = lanes.get(version);
            CompoundTag kinds = saved.getCompound("names").getCompound(version);
            Map<Kind, Map<String, Map<Integer, ResourceLocation>>> current = new java.util.EnumMap<>(Kind.class);
            int renamed = 0;
            List<Missing> missing = new ArrayList<>();
            Map<Missing, List<Saved>> gone = new LinkedHashMap<>();
            for (Kind kind : Kind.values()) {
                Registry<?> registry = kind.registry;
                Map<String, Missing> byName = new LinkedHashMap<>();
                ListTag list = kinds.getList(kind.key, Tag.TAG_COMPOUND);
                java.util.Set<Integer> forms = formsIn(list);
                java.util.Set<String> present = new java.util.HashSet<>(); // only a subtype is gone: the mod still has the item
                for (int i = 0; i < list.size(); i++) {
                    ResourceLocation key = ResourceLocation.tryParse(list.getCompound(i).getString("K"));
                    if (key != null && !forms.contains(i) && org.kylebeep.legacyconnector.core.host.HostRegistries.has(registry, key)) present.add(nameOf(list.getCompound(i)));
                }
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag e = list.getCompound(i);
                    ResourceLocation key = ResourceLocation.tryParse(e.getString("K"));
                    if (key == null || forms.contains(i) || registry.containsKey(registry.resolve(key))) continue;
                    String name = nameOf(e);
                    if (current.isEmpty()) collect(lane, current);
                    Map<Integer, ResourceLocation> now = current.get(kind).get(name);
                    if (now != null) {
                        ResourceLocation to = now.get(e.getInt("M"));
                        if (to != null && alias(kind, key, to)) renamed++;
                        continue;
                    }
                    if (present.contains(name)) continue;
                    Missing m = byName.get(name);
                    if (m == null) {
                        byName.put(name, m = new Missing(kind, name, i));
                        missing.add(m);
                    }
                    gone.computeIfAbsent(m, k -> new ArrayList<>()).add(new Saved(key, e.getInt("M")));
                }
            }
            CompoundTag registries = kinds.getCompound(REGISTRIES);
            Map<Missing, CompoundTag> others = new LinkedHashMap<>();
            for (String registry : registries.getAllKeys()) {
                if (lane == null ? !FORGES.contains(registry) : !lane.hasRegistry(registry)) {
                    WorldQuestion.registry(registry);
                    continue; // its entries went with it, without a question of their own
                }
                ListTag list = registries.getList(registry, Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    String name = list.getCompound(i).getString("N");
                    if (lane != null && lane.has(registry, name) || MOVED.stream().anyMatch(m -> m.version.equals(version) && m.registry.equals(registry) && m.from.equals(name))) continue;
                    Missing m = new Missing(registry, name, i);
                    missing.add(m);
                    others.put(m, list.getCompound(i));
                }
            }
            int copies = version.equals("1.7.10") ? takeBackports(missing, gone) : 0;
            if (copies > 0) LOG.info("{} name(s) of this world are the game's own blocks and items now (mods.disableBackportCopies)", copies);
            if (renamed > 0) LOG.info("{} saved id(s) of this world's {} mods have another name now", renamed, version);
            if (missing.isEmpty()) return;
            if (lane != null) lane.ask(missing);
            int remapped = 0;
            List<String> left = new ArrayList<>();
            Map<String, List<String>> dropped = new LinkedHashMap<>();
            CompoundTag made = saved.getCompound(SOURCES).getCompound(version);
            for (Missing m : missing) {
                boolean done = false;
                if (m.kind == null) {
                    String to = m.target == null ? null : lane.nameOf(m);
                    done = to != null && move(lane, new Moved(version, m.registry, m.name, to, modernOf(others.get(m))));
                    if (m.kept) {
                        KEPT.computeIfAbsent(version, k -> new LinkedHashMap<>()).computeIfAbsent(m.registry, k -> new ArrayList<>()).add(others.get(m));
                        if (made.contains(namespace(m))) KEPT_SOURCES.computeIfAbsent(version, k -> new LinkedHashMap<>()).put(namespace(m), made.getString(namespace(m)));
                    }
                } else if (m.target != null) {
                    for (Saved s : gone.get(m)) {
                        ResourceLocation to = lane.idOf(m.kind, m.target, s.meta());
                        done |= to != null && alias(m.kind, s.modern(), to);
                    }
                }
                if (done) remapped++;
                else if (m.refused) WorldQuestion.refused(m.kind == null ? m.registry : m.kind.key, m.name);
                else if (!m.handled && dropsQuietly(m, made, lane)) {
                    dropped.computeIfAbsent(namespace(m), k -> new ArrayList<>()).add(m.name + " (" + (m.kind == null ? m.registry : m.kind.key) + ")");
                } else if (!m.handled) {
                    left.add(m.name);
                    WorldQuestion.gone(m.kind == null ? m.registry : m.kind.key, m.name);
                }
            }
            LOG.info("{} name(s) of this world's {} mods are gone, {} remapped by their mods", missing.size(), version, remapped);
            dropped.forEach((mod, entries) -> LOG.warn("Gone from this world with {}, a mod for {}, whose Forge asked about blocks and items only: {}", mod, made.getString(mod),
                    String.join(", ", entries)));
            if (!left.isEmpty()) LOG.warn("Missing from this world's {} mods (they load as nothing): {}", version, sample(left));
        });
        settle();
        for (String version : saved.getCompound("names").getAllKeys()) twins(version, saved.getCompound("names").getCompound(version));
        for (Moved m : open) {
            boolean moved = false;
            for (Moved n : List.copyOf(MOVED)) {
                if (!moved && n.version.equals(m.version) && n.registry.equals(m.registry) && n.from.equals(m.to)) {
                    moved = move(lanes.get(m.version), new Moved(m.version, m.registry, m.from, n.to, m.modern));
                }
            }
            Lane lane = lanes.get(m.version);
            if (!moved && (lane == null || !lane.has(m.registry, m.from))) WAITING_MOVED.add(m);
        }
    }

    /** The deepslate forms go where their ores went; a form this build does not make any more is the ore. */
    private static void twins(String version, CompoundTag kinds) {
        int renamed = 0;
        for (Kind kind : List.of(Kind.BLOCK, Kind.ITEM)) {
            Registry<?> registry = kind.registry;
            java.util.Set<String> asked = new java.util.HashSet<>();
            ListTag ores = kinds.getList(kind.key, Tag.TAG_COMPOUND), list = kinds.getCompound(TWINS).getList(kind.key, Tag.TAG_COMPOUND);
            for (int i = 0; i < ores.size(); i++) asked.add(ores.getCompound(i).getString("K"));
            list = list.copy();
            for (int i : formsIn(ores)) {
                String form = ores.getCompound(i).getString("K");
                CompoundTag e = new CompoundTag();
                e.putString("K", form);
                e.putString("B", form.substring(0, form.length() - TwinNames.SUFFIX.length()));
                list.add(e);
            }
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation twin = ResourceLocation.tryParse(list.getCompound(i).getString("K")), base = ResourceLocation.tryParse(list.getCompound(i).getString("B"));
                if (twin == null || base == null || registry.containsKey(registry.resolve(twin))) continue;
                ResourceLocation now = registry.resolve(base);
                if (registry.containsKey(now)) {
                    if (alias(kind, twin, TwinNames.twinOf(registry, now))) renamed++;
                } else if (!asked.contains(base.toString())) {
                    WorldQuestion.gone(kind.key, twin.toString()); // else the question about the ore is the question about this
                }
            }
        }
        if (version.equals("1.7.10") && !kinds.contains(TWINS)) renamed += unlistedTwins(kinds.getList(Kind.BLOCK.key, Tag.TAG_COMPOUND));
        if (renamed > 0) LOG.info("{} deepslate ore(s) of this world's {} mods have another name now", renamed, version);
    }

    /** The deepslate forms among the entries: earlier builds listed those of 1.7.10's items like subtypes of the ore's item, under its name. */
    static java.util.Set<Integer> formsIn(ListTag list) {
        java.util.Set<Integer> out = new java.util.LinkedHashSet<>();
        java.util.Set<String> all = new java.util.HashSet<>();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < list.size(); i++) {
                String key = list.getCompound(i).getString("K"), name = nameOf(list.getCompound(i));
                if (pass == 0) all.add(key + " " + name);
                else if (key.endsWith(TwinNames.SUFFIX) && all.contains(key.substring(0, key.length() - TwinNames.SUFFIX.length()) + " " + name)) out.add(i);
            }
        }
        return out;
    }

    /**
     * Builds that did not list the forms: those of an ore's subtypes are called after its first block and the subtype's number, which the list of blocks tells.
     * The others were found with the ore's own name ({@link TwinNames#following}).
     */
    private static int unlistedTwins(ListTag blocks) {
        Registry<?> registry = Kind.BLOCK.registry;
        Map<String, ResourceLocation> first = new java.util.HashMap<>();
        for (int i = 0; i < blocks.size(); i++) {
            ResourceLocation key = ResourceLocation.tryParse(blocks.getCompound(i).getString("K"));
            if (key != null && blocks.getCompound(i).getInt("M") == 0) first.put(nameOf(blocks.getCompound(i)), key);
        }
        int renamed = 0;
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag e = blocks.getCompound(i);
            ResourceLocation key = ResourceLocation.tryParse(e.getString("K")), stem = first.get(nameOf(e));
            if (key == null || stem == null || e.getInt("M") == 0 || registry.containsKey(key) || !registry.containsKey(registry.resolve(key))) continue;
            ResourceLocation twin = stem.withSuffix(TwinNames.SUFFIX + "_" + e.getInt("M")), ore = registry.resolve(key), now = TwinNames.twinOf(registry, ore);
            if (now.equals(ore) && !TwinNames.soundsLikeOre(key) && !TwinNames.soundsLikeOre(stem) || registry.containsKey(registry.resolve(twin))) continue;
            if (alias(Kind.BLOCK, twin, now)) renamed++;
        }
        return renamed;
    }

    /**
     * An alias of an earlier opening whose target was renamed since then leads to what the target is now. One that still leads nowhere is kept, not
     * applied; one whose old name is taken again is dropped, what is saved under it from now on is the new thing.
     */
    private static void settle() {
        for (boolean more = true; more;) {
            more = false;
            for (Kind kind : Kind.values()) {
                Map<ResourceLocation, ResourceLocation> waiting = WAITING.getOrDefault(kind.key, Map.of());
                for (var e : List.copyOf(waiting.entrySet())) {
                    if (!kind.registry.containsKey(e.getKey()) && !alias(kind, e.getKey(), kind.registry.resolve(e.getValue()))) continue;
                    waiting.remove(e.getKey());
                    more = true;
                }
            }
        }
        WAITING.values().removeIf(Map::isEmpty);
    }

    private static String namespace(Missing m) {
        return m.name.substring(0, Math.max(0, m.name.indexOf(':'))).toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * An entry the Forge of its mod dropped without a question. The world has to say which version the mod was made for; asked is all the same when the mod is
     * one for 1.12.2 by now, whose Forge did ask, and when it is there and only did not load, which no Forge opened a world with.
     */
    private static boolean dropsQuietly(Missing m, CompoundTag made, Lane lane) {
        String mod = namespace(m);
        if (m.kind == Kind.BLOCK || m.kind == Kind.ITEM || !BLOCKS_AND_ITEMS_ONLY.contains(made.getString(mod))) return false;
        if (lane != null && m.kind != null && lane.registers(m.kind, m.name)) return false;
        String now = lane == null ? null : lane.sources().get(mod);
        return (now == null || BLOCKS_AND_ITEMS_ONLY.contains(now)) && !(lane == null ? WorldQuestion.failed(mod) : lane.failed(mod));
    }

    private static ResourceLocation modernOf(CompoundTag entry) {
        return ResourceLocation.tryParse(entry.getString(entry.contains("K") ? "K" : "N"));
    }

    /** The world's old name finds the new entry, in the version's registry and in the modern one. */
    private static boolean move(Lane lane, Moved m) {
        if (lane == null || !lane.hasRegistry(m.registry) || !lane.has(m.registry, m.to)) return false;
        ResourceLocation to = lane.alias(m.registry, m.from, m.to, UNDO::add);
        MOVED.add(m);
        var key = lane.modern(m.registry);
        if (key == null || m.modern == null || to == null || to.equals(m.modern)) return true;
        Registry<?> registry = BuiltInRegistries.REGISTRY.get(key.location());
        if (registry == null) WORLDS.computeIfAbsent(key, k -> new LinkedHashMap<>()).put(m.modern, to);
        else if (!registry.containsKey(m.modern) && registry.containsKey(registry.resolve(to))) MissingMappings1201.alias(key.location(), registry, m.modern, to);
        return true;
    }

    /** What the version's mods have now: the modern id of every subtype, by legacy name. */
    private static void collect(Lane lane, Map<Kind, Map<String, Map<Integer, ResourceLocation>>> into) {
        for (Kind kind : Kind.values()) into.put(kind, new java.util.HashMap<>());
        if (lane == null) return;
        lane.collect((kind, modern, name, meta) -> {
            if (kind.registry.containsKey(modern)) into.get(kind).computeIfAbsent(name, k -> new java.util.HashMap<>()).putIfAbsent(meta, modern);
        });
    }

    /** Copies of the game's content that are switched off now: aliases to the game's, without asking the mods. */
    private static int takeBackports(List<Missing> missing, Map<Missing, List<Saved>> gone) {
        int before = missing.size();
        missing.removeIf(m -> {
            if (m.kind != Kind.BLOCK && m.kind != Kind.ITEM) return false;
            boolean done = false;
            for (Saved s : gone.get(m)) {
                ResourceLocation to = BackportWorlds.idOf(m.kind == Kind.BLOCK, m.name, s.meta());
                done |= to != null && alias(m.kind, s.modern(), to);
            }
            return done;
        });
        return before - missing.size();
    }

    static String nameOf(CompoundTag saved) {
        return saved.contains("N") ? saved.getString("N") : saved.getString("K");
    }

    private static boolean alias(Kind kind, ResourceLocation from, ResourceLocation to) {
        Registry<?> registry = kind.registry;
        if (registry.containsKey(from) || !registry.containsKey(registry.resolve(to))) return false;
        if (!MissingMappings1201.alias(registry.key().location(), registry, from, to)) return false;
        ALIASES.computeIfAbsent(kind, k -> new LinkedHashMap<>()).put(from, to);
        return true;
    }

    private static String sample(Collection<String> names) {
        return names.size() <= 12 ? names.toString() : names.stream().limit(12).toList() + " and " + (names.size() - 12) + " more";
    }

    /** For tests. */
    static synchronized void resetNames() {
        names = null;
    }
}
