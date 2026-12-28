package net.minecraft.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.kylebeep.legacyconnector.loader.resource.DataConverter1201;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 1.20.1 data census: runs every data file of a directory of 1.20.1 jars (optionally converted first) through the 1.21.1 codecs of its
 * folder, with the game's own registry loader for data pack registries, without loading any mod code. Run: {@code ./gradlew codecCensus1201 -PcensusJars=<dir> [-PcensusMode=converted|raw]}
 * (see docs/wiki/Development.md, "1.20.1 data census"). Mod-registered content (items, blocks, entities...) is stubbed by id so that
 * references resolve; anything else naming a non-vanilla type counts as "needs the mod".
 */
public final class Census1201 {
    static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    static final Set<String> VANILLA_NS = Set.of("minecraft", "neoforge", "c", "forge");

    record Row(String type, String mod, String path, String status, String shape, String raw) {
        Row(String type, String mod, String path, String status, String shape) { this(type, mod, path, status, shape, ""); }
    }
    static final java.util.concurrent.atomic.AtomicBoolean conditional = new java.util.concurrent.atomic.AtomicBoolean();

    static final List<Row> rows = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        boolean converted = !args[1].equals("raw");
        Path outDir = Path.of(args[2]);
        int limit = args.length > 3 ? Integer.parseInt(args[3]) : Integer.MAX_VALUE;
        Files.createDirectories(outDir);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        // 1. collect data files (path -> bytes, owner)
        Map<String, byte[]> files = new TreeMap<>();
        Map<String, String> owner = new HashMap<>();
        Map<String, Integer> modsWithData = new HashMap<>();
        List<Path> jars;
        try (var s = Files.list(dir)) { jars = s.filter(p -> p.toString().endsWith(".jar")).sorted().limit(limit).toList(); }
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        int nj = 0;
        for (Path jar : jars) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName();
                    if (e.isDirectory() || n.endsWith(".class") || !(n.startsWith("data/") || n.startsWith("assets/") || n.equals("pack.mcmeta"))) continue;
                    if (n.startsWith("assets/") && !n.contains("/shaders/")) continue;
                    entries.put(n, zip.getInputStream(e).readAllBytes());
                }
            } catch (Exception e) { System.out.println("skip " + jar.getFileName() + ": " + e); continue; }
            Map<String, byte[]> out;
            if (converted) {
                try { out = DataConverter1201.convertAll(entries, stats); }
                catch (Throwable t) { System.out.println("CONVERTER CRASH " + jar.getFileName() + ": " + t); rows.add(new Row("converter", jar.getFileName().toString(), "-", "fail", "converter crash " + t.getClass().getSimpleName())); continue; }
            } else {
                out = new LinkedHashMap<>();
                for (var e : entries.entrySet()) out.put(DataConverter1201.mapPath(e.getKey()), e.getValue());
            }
            String mod = jar.getFileName().toString().replaceAll("\\.jar$", "");
            for (var e : out.entrySet()) {
                if (!e.getKey().startsWith("data/") && !e.getKey().contains("/shaders/")) continue;
                if (e.getKey().startsWith("data/") && !e.getKey().endsWith(".json")) continue;
                files.put(mod + "|" + e.getKey(), e.getValue());
            }
            if (++nj % 50 == 0) System.out.println("read " + nj + " jars");
        }
        System.out.println("jars " + nj + ", files " + files.size() + ", converter stats " + stats);

        vanillaPrograms = new HashSet<>();
        try (ZipFile z = new ZipFile(Path.of(System.getProperty("census.vanilla")).toFile())) {
            for (var en = z.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.startsWith("assets/minecraft/shaders/core/") && n.endsWith(".json")) vanillaPrograms.add(n.substring(n.lastIndexOf('/') + 1, n.length() - 5));
                if (n.startsWith("assets/minecraft/shaders/core/") && (n.endsWith(".vsh") || n.endsWith(".fsh"))) vanillaPrograms.add(n.substring(n.lastIndexOf('/') + 1, n.length() - 4));
            }
        }
        // 2. stub mod registered ids
        Set<String> ids = new TreeSet<>();
        for (var e : files.entrySet()) {
            if (!e.getKey().contains("|data/")) continue;
            Matcher m = ID.matcher(new String(e.getValue(), StandardCharsets.UTF_8));
            while (m.find()) {
                String id = m.group();
                String ns = id.substring(0, id.indexOf(':'));
                if (!VANILLA_NS.contains(ns) && ResourceLocation.tryParse(id) != null) ids.add(id);
            }
        }
        System.out.println("distinct non-vanilla ids in data: " + ids.size());
        Stubs.register(ids);

        // 3. write registry folders to a temp pack, load them with the game's loader
        Path tmp = Files.createTempDirectory(outDir, "pack");
        Path vanilla = Files.createTempDirectory(outDir, "vanilla");
        try (ZipFile z = new ZipFile(Path.of(System.getProperty("census.vanilla")).toFile())) {
            for (var en = z.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || e.getName().endsWith(".mcassetsroot") || !(e.getName().startsWith("data/") || e.getName().equals("pack.mcmeta"))) continue;
                Path t = vanilla.resolve(e.getName());
                Files.createDirectories(t.getParent());
                Files.write(t, z.getInputStream(e).readAllBytes());
            }
        }
        if (!Files.exists(vanilla.resolve("pack.mcmeta"))) Files.writeString(vanilla.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"v\"}}");
        Files.writeString(tmp.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"t\"}}");
        Map<String, String> registryFolders = new HashMap<>();
        List<RegistryDataLoader.RegistryData<?>> all = new ArrayList<>(RegistryDataLoader.WORLDGEN_REGISTRIES);
        all.addAll(RegistryDataLoader.DIMENSION_REGISTRIES);
        for (var rd : all) registryFolders.put(Registries.elementsDirPath(rd.key()), rd.key().identifier().getPath());
        // owner of "data/ns/folder/path.json" in the temp pack (last writer wins)
        Map<String, String> ownerByLoc = new HashMap<>();
        for (var e : files.entrySet()) {
            String mod = e.getKey().substring(0, e.getKey().indexOf('|'));
            String path = e.getKey().substring(e.getKey().indexOf('|') + 1);
            if (!path.startsWith("data/")) continue;
            String[] p = splitData(path);
            if (p == null) continue;
            String folder = null;
            for (String f : registryFolders.keySet()) if (p[3].startsWith(f + "/")) { folder = f; break; }
            if (folder == null) continue;
            Path t = tmp.resolve(path);
            Files.createDirectories(t.getParent());
            Files.write(t, e.getValue());
            ownerByLoc.put(p[1] + ":" + p[3].substring(folder.length() + 1).replaceAll("\\.json$", "") + "@" + folder, mod);
        }
        List<PackResources> packs = List.of(
                new PathPackResources(new PackLocationInfo("vanilla", net.minecraft.network.chat.Component.literal("v"), PackSource.BUILT_IN, Optional.empty()), vanilla),
                new PathPackResources(new PackLocationInfo("census", net.minecraft.network.chat.Component.literal("c"), PackSource.BUILT_IN, Optional.empty()), tmp));
        ResourceManager rm = new MultiPackResourceManager(PackType.SERVER_DATA, packs);
        RegistryAccess base = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        Map<ResourceKey<?>, Exception> errors = new LinkedHashMap<>();
        List<RegistryDataLoader.Loader<?>> loaders = new ArrayList<>();
        RegistryAccess.Frozen world = loadAll(rm, base, RegistryDataLoader.WORLDGEN_REGISTRIES, errors, loaders);
        RegistryAccess.Frozen dims = loadAll(rm, new RegistryAccess.ImmutableRegistryAccess(java.util.stream.Stream.concat(
                base.registries().map(r -> (RegistryAccess.RegistryEntry<?>) r), world.registries().map(r -> (RegistryAccess.RegistryEntry<?>) r))).freeze(),
                RegistryDataLoader.DIMENSION_REGISTRIES, errors, loaders);
        Map<String, Integer> okPerFolder = new TreeMap<>();
        for (var l : loaders) {
            String folder = Registries.elementsDirPath(l.registry().key());
            okPerFolder.put(folder, l.registry().size());
        }
        Set<String> failedKeys = new HashSet<>();
        for (var e : errors.entrySet()) {
            String folder = Registries.elementsDirPath(ResourceKey.createRegistryKey(e.getKey().registry()));
            String loc = e.getKey().identifier().toString();
            failedKeys.add(loc + "@" + folder);
            String mod = ownerByLoc.getOrDefault(loc + "@" + folder, "?");
            rows.add(new Row(folder, mod, loc, "fail", folder.equals("census") ? "unbound references: " + String.valueOf(e.getValue().getMessage()).replaceAll("\\s+", " ") : shape(e.getValue())));
        }
        // ok rows per registry folder (count only)
        for (var e : ownerByLoc.entrySet()) {
            if (!failedKeys.contains(e.getKey())) {
                String folder = e.getKey().substring(e.getKey().indexOf('@') + 1);
                rows.add(new Row(folder, e.getValue(), e.getKey().substring(0, e.getKey().indexOf('@')), "ok", ""));
            }
        }
        // 4. registry level result
        System.out.println("registry loader: " + errors.size() + " failed elements of " + ownerByLoc.size());
        // 5. other reloadable types, decoded per file against the loaded registries
        List<RegistryAccess.RegistryEntry<?>> entries2 = new ArrayList<>();
        base.registries().forEach(entries2::add);
        world.registries().forEach(entries2::add);
        dims.registries().forEach(entries2::add);
        RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(entries2.stream()).freeze();
        Map<ResourceKey<? extends Registry<?>>, RegistryOps.RegistryInfo<?>> infos = new HashMap<>();
        access.registries().forEach(r -> infos.put(r.key(), info(r.value())));
        // tag adding lookups: a tag nobody defines resolves to an empty tag as it does in the game (tags are not bound at decode time)
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, new RegistryOps.RegistryInfoLookup() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<RegistryOps.RegistryInfo<T>> lookup(ResourceKey<? extends Registry<? extends T>> k) {
                return Optional.ofNullable((RegistryOps.RegistryInfo<T>) infos.get(k));
            }
        });
        Map<String, Codec<?>> types = new LinkedHashMap<>();
        types.put("recipe", net.minecraft.world.item.crafting.Recipe.CONDITIONAL_CODEC);
        types.put("advancement", net.minecraft.advancements.Advancement.CONDITIONAL_CODEC);
        types.put("loot_table", ConditionalOps.createConditionalCodecWithConditions(net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC));
        types.put("item_modifier", ConditionalOps.createConditionalCodecWithConditions(net.minecraft.world.level.storage.loot.functions.LootItemFunctions.ROOT_CODEC));
        types.put("predicate", ConditionalOps.createConditionalCodecWithConditions(net.minecraft.world.level.storage.loot.predicates.LootItemCondition.DIRECT_CODEC));
        for (var e : files.entrySet()) {
            String mod = e.getKey().substring(0, e.getKey().indexOf('|'));
            String path = e.getKey().substring(e.getKey().indexOf('|') + 1);
            if (!path.startsWith("data/")) continue;
            String[] p = splitData(path);
            if (p == null) continue;
            String rest = p[3];
            String kind = rest.substring(0, Math.max(0, rest.indexOf('/')));
            boolean tag = kind.equals("tags");
            if (tag) {
                String sub = rest.substring(5);
                if (sub.startsWith("worldgen/")) { /* tags of data registries: same format */ }
                check("tags", mod, path, e.getValue(), null, ops, true);
                continue;
            }
            Codec<?> codec = types.get(kind);
            if (codec == null) continue;
            check(kind, mod, path, e.getValue(), codec, ops, false);
        }
        // shaders
        for (var e : files.entrySet()) {
            String mod = e.getKey().substring(0, e.getKey().indexOf('|'));
            String path = e.getKey().substring(e.getKey().indexOf('|') + 1);
            if (path.startsWith("assets/") && path.contains("/shaders/core/") && path.endsWith(".json")) {
                shader(mod, path, e.getValue(), files);
            }
        }
        // write results
        try (var w = Files.newBufferedWriter(outDir.resolve("results.tsv"))) {
            for (Row r : rows) w.write(r.type + "\t" + r.mod + "\t" + r.path + "\t" + r.status + "\t" + r.shape.replace('\t', ' ').replace('\n', ' ') + "\t" + r.raw.replace('\t', ' ').replace('\n', ' ').replace("\r", " ") + "\n");
        }
        summary(outDir.resolve("summary.md"), stats, nj);
        System.out.println(Files.readString(outDir.resolve("summary.md")));
    }

    /** "data/ns/a/b/c.json" to {"data", "ns", "a", "a/b/c.json"}; p[3] is everything after the namespace. */
    static String[] splitData(String path) {
        String[] p = path.split("/", 3);
        if (p.length < 3) return null;
        return new String[] {p[0], p[1], p[2].substring(0, Math.max(0, p[2].indexOf('/'))), p[2]};
    }

    static RegistryAccess.Frozen loadAll(ResourceManager rm, RegistryAccess access, List<RegistryDataLoader.RegistryData<?>> data,
                                         Map<ResourceKey<?>, Exception> errors, List<RegistryDataLoader.Loader<?>> keep) {
        List<RegistryDataLoader.Loader<?>> list = new ArrayList<>();
        for (var d : data) list.add(d.create(Lifecycle.stable(), errors));
        Map<ResourceKey<? extends Registry<?>>, RegistryOps.RegistryInfo<?>> map = new HashMap<>();
        access.registries().forEach(r -> map.put(r.key(), info(r.value())));
        for (var l : list) map.put(l.registry().key(), newInfo(l.registry()));
        RegistryOps.RegistryInfoLookup lookup = new RegistryOps.RegistryInfoLookup() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<RegistryOps.RegistryInfo<T>> lookup(ResourceKey<? extends Registry<? extends T>> k) {
                return Optional.ofNullable((RegistryOps.RegistryInfo<T>) map.get(k));
            }
        };
        for (var l : list) l.loadFromResources(rm, lookup);
        keep.addAll(list);
        for (var l : list) {
            try { l.registry().freeze(); } catch (Exception e) {
                // unbound references: the elements that were referenced but never defined
                errors.put(ResourceKey.create(ResourceKey.createRegistryKey(ResourceLocation.parse("census")), ResourceLocation.parse("registry/" + l.registry().key().identifier().getPath().replace('/', '_'))), e);
            }
        }
        return new RegistryAccess.ImmutableRegistryAccess(list.stream().map(RegistryDataLoader.Loader::registry).toList()).freeze();
    }

    static <T> RegistryOps.RegistryInfo<T> newInfo(WritableRegistry<T> r) { return new RegistryOps.RegistryInfo<>(r, r.createRegistrationLookup(), r.registryLifecycle()); }
    static <T> RegistryOps.RegistryInfo<T> info(Registry<T> r) { return new RegistryOps.RegistryInfo<>(r, r.asTagAddingLookup(), r.registryLifecycle()); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void check(String type, String mod, String path, byte[] data, Codec<?> codec, RegistryOps<JsonElement> ops, boolean tag) {
        JsonElement root;
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("﻿")) text = text.substring(1);
            // the game's resource reload parses with Gson's strict-ish JsonParser.parseReader (lenient for most syntax in Gson 2.10)
            root = JsonParser.parseReader(new JsonReader(new StringReader(text)));
            conditional.set(hasConditions(root));
            stripConditions(root);
        } catch (Throwable t) {
            rows.add(new Row(type, mod, path, "fail", "malformed JSON: " + shapeText(String.valueOf(t.getMessage()))));
            return;
        }
        try {
            Codec c = tag ? ConditionalOps.createConditionalCodec(net.minecraft.tags.TagFile.CODEC) : codec;
            com.mojang.serialization.DataResult<?> r = (com.mojang.serialization.DataResult<?>) c.parse(ops, root);
            if (r.error().isPresent()) {
                String sh = shapeText(r.error().get().message());
                // an unknown id inside a file whose own type is vanilla is suspicious (a nested custom type or a renamed id), not just "needs the mod"
                if (needsMod(sh) && root.isJsonObject() && root.getAsJsonObject().get("type") instanceof com.google.gson.JsonPrimitive tp && tp.isString()
                        && VANILLA_NS.contains(tp.getAsString().contains(":") ? tp.getAsString().substring(0, tp.getAsString().indexOf(':')) : "minecraft"))
                    sh = sh + " [vanilla root type " + tp.getAsString() + "]";
                if (conditional.get()) sh = sh + " [conditional file]";
                rows.add(new Row(type, mod, path, "fail", sh, r.error().get().message()));
            }
            else rows.add(new Row(type, mod, path, "ok", ""));
        } catch (Throwable t) {
            rows.add(new Row(type, mod, path, "fail", "exception " + shapeText(String.valueOf(t))));
        }
    }

    /** The neoforge condition types are registered by NeoForge's mod loading, which this harness does not run: decode the body of every conditional entry. */
    static boolean hasConditions(JsonElement e) {
        if (e.isJsonObject()) {
            if (e.getAsJsonObject().has("neoforge:conditions")) return true;
            for (var en : e.getAsJsonObject().entrySet()) if (hasConditions(en.getValue())) return true;
        } else if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) if (hasConditions(x)) return true;
        return false;
    }

    static void stripConditions(JsonElement e) {
        if (e.isJsonObject()) {
            var o = e.getAsJsonObject();
            o.remove("neoforge:conditions");
            for (var en : o.entrySet()) stripConditions(en.getValue());
        } else if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) stripConditions(x);
    }

    static final Pattern CORE_REF = Pattern.compile("\"(vertex|fragment)\"\\s*:\\s*\"([^\"]+)\"");
    static Set<String> vanillaPrograms;

    static void shader(String mod, String path, byte[] json, Map<String, byte[]> files) {
        String text = new String(json, StandardCharsets.UTF_8);
        String ns = path.split("/")[1];
        Matcher m = CORE_REF.matcher(text);
        boolean bad = false;
        String why = "";
        while (m.find()) {
            String ref = m.group(2);
            String rns = ref.contains(":") ? ref.substring(0, ref.indexOf(':')) : "minecraft";
            String name = ref.contains(":") ? ref.substring(ref.indexOf(':') + 1) : ref;
            if (rns.equals("minecraft")) {
                boolean own = files.keySet().stream().anyMatch(k -> k.endsWith("|assets/minecraft/shaders/core/" + name + ".vsh") || k.endsWith("|assets/minecraft/shaders/core/" + name + ".fsh"));
                if (!vanillaPrograms.contains(name) && !own) { bad = true; why = "missing vanilla program " + name; }
            } else {
                String ext = m.group(1).equals("vertex") ? ".vsh" : ".fsh";
                String want = "assets/" + rns + "/shaders/core/" + name + ext;
                boolean found = files.containsKey(mod + "|" + want);
                if (!found) for (String k : files.keySet()) if (k.endsWith("|" + want)) { found = true; break; }
                if (!found) { bad = true; why = "missing own program file"; }
            }
        }
        rows.add(new Row("shader_core", mod, path, bad ? "fail" : "ok", why));
    }

    static String shape(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) c = c.getCause();
        return shapeText(String.valueOf(c.getMessage() == null ? c.toString() : c.getMessage()));
    }

    static String shapeText(String s) {
        if (s == null) return "null";
        s = s.replaceAll("\\{[^{}]*\\}", "{..}").replaceAll("\\{[^{}]*\\}", "{..}");
        s = ID.matcher(s).replaceAll(r -> {
            String id = r.group();
            return VANILLA_NS.contains(id.substring(0, id.indexOf(':'))) ? id : "<modid>";
        });
        s = s.replaceAll("-?\\d+(\\.\\d+)?", "N");
        s = s.replaceAll("\\[[^\\[\\]]*\\]", "[..]");
        s = s.replaceAll("\\s+", " ");
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    static boolean needsMod(String shape) {
        return shape.contains("<modid>") || shape.contains("Unknown registry key") || shape.contains("Unbound") || shape.contains("Unbound values") || shape.contains("has no property") || shape.contains("No such property");
    }

    static void summary(Path out, DataConverter1201.Stats stats, int jars) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# census ").append(jars).append(" jars; converter ").append(stats).append("\n\n");
        Map<String, int[]> perType = new TreeMap<>();
        Map<String, Map<String, int[]>> shapes = new TreeMap<>();
        Map<String, Map<String, Set<String>>> shapeMods = new TreeMap<>();
        Map<String, Set<String>> failMods = new TreeMap<>();
        for (Row r : rows) {
            int[] c = perType.computeIfAbsent(r.type, k -> new int[3]);
            if (r.status.equals("ok")) c[0]++;
            else if (needsMod(r.shape)) c[2]++; else c[1]++;
            if (r.status.equals("fail")) {
                shapes.computeIfAbsent(r.type, k -> new HashMap<>()).computeIfAbsent(r.shape, k -> new int[1])[0]++;
                shapeMods.computeIfAbsent(r.type, k -> new HashMap<>()).computeIfAbsent(r.shape, k -> new HashSet<>()).add(r.mod);
                if (!needsMod(r.shape)) failMods.computeIfAbsent(r.type, k -> new HashSet<>()).add(r.mod);
            }
        }
        sb.append("| type | ok | failing (real) | failing (needs mod) | mods with real failures |\n|---|---|---|---|---|\n");
        for (var e : perType.entrySet()) sb.append("| ").append(e.getKey()).append(" | ").append(e.getValue()[0]).append(" | ").append(e.getValue()[1]).append(" | ").append(e.getValue()[2]).append(" | ").append(failMods.getOrDefault(e.getKey(), Set.of()).size()).append(" |\n");
        sb.append("\n## top error shapes per type (files / mods)\n");
        for (var t : shapes.entrySet()) {
            sb.append("\n### ").append(t.getKey()).append("\n");
            t.getValue().entrySet().stream().sorted((a, b) -> b.getValue()[0] - a.getValue()[0]).limit(15).forEach(e ->
                    sb.append("- ").append(e.getValue()[0]).append(" files / ").append(shapeMods.get(t.getKey()).get(e.getKey()).size()).append(" mods").append(needsMod(e.getKey()) ? " [needs mod]" : "").append(": ").append(e.getKey()).append("\n"));
        }
        Files.writeString(out, sb.toString());
    }

    /** Registers placeholder content for mod ids into the frozen static registries so references in data resolve. */
    static final class Stubs {
        @SuppressWarnings({"unchecked", "rawtypes"})
        static void register(Set<String> ids) throws Exception {
            Field frozen = MappedRegistry.class.getDeclaredField("frozen");
            frozen.setAccessible(true);
            Field intrusive = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
            intrusive.setAccessible(true);
            List<Registry<?>> regs = List.of(BuiltInRegistries.ITEM, BuiltInRegistries.BLOCK, BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.FLUID,
                    BuiltInRegistries.MOB_EFFECT, BuiltInRegistries.SOUND_EVENT, BuiltInRegistries.POTION, BuiltInRegistries.PARTICLE_TYPE, BuiltInRegistries.ATTRIBUTE);
            for (Registry<?> r : regs) {
                frozen.setBoolean(r, false);
                if (intrusive.get(r) == null && (r == BuiltInRegistries.ITEM || r == BuiltInRegistries.BLOCK || r == BuiltInRegistries.FLUID || r == BuiltInRegistries.ENTITY_TYPE))
                    intrusive.set(r, new IdentityHashMap<>());
            }
            for (String id : ids) {
                ResourceLocation rl = ResourceLocation.parse(id);
                try { if (!BuiltInRegistries.ITEM.containsKey(rl)) Registry.register(BuiltInRegistries.ITEM, rl, new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties())); } catch (Throwable t) { err("item", t); }
                try { if (!BuiltInRegistries.BLOCK.containsKey(rl)) Registry.register(BuiltInRegistries.BLOCK, rl, new net.minecraft.world.level.block.Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of())); } catch (Throwable t) { err("block", t); }
                try { if (!BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) Registry.register(BuiltInRegistries.ENTITY_TYPE, rl, net.minecraft.world.entity.EntityType.Builder.of((a, b) -> null, net.minecraft.world.entity.MobCategory.MISC).build(id)); } catch (Throwable t) { err("entity", t); }
                try { if (!BuiltInRegistries.FLUID.containsKey(rl)) Registry.register(BuiltInRegistries.FLUID, rl, new net.minecraft.world.level.material.EmptyFluid()); } catch (Throwable t) { err("fluid", t); }
                try { if (!BuiltInRegistries.MOB_EFFECT.containsKey(rl)) Registry.register(BuiltInRegistries.MOB_EFFECT, rl, new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.NEUTRAL, 0) {}); } catch (Throwable t) { err("effect", t); }
                try { if (!BuiltInRegistries.SOUND_EVENT.containsKey(rl)) Registry.register(BuiltInRegistries.SOUND_EVENT, rl, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(rl)); } catch (Throwable t) { err("sound", t); }
                try { if (!BuiltInRegistries.POTION.containsKey(rl)) Registry.register(BuiltInRegistries.POTION, rl, new net.minecraft.world.item.alchemy.Potion()); } catch (Throwable t) { err("potion", t); }
                try { if (!BuiltInRegistries.PARTICLE_TYPE.containsKey(rl)) Registry.register(BuiltInRegistries.PARTICLE_TYPE, rl, new net.minecraft.core.particles.SimpleParticleType(false)); } catch (Throwable t) { err("particle", t); }
            }
            for (Registry<?> r : regs) frozen.setBoolean(r, true);
            System.out.println("stubbed; stub errors " + stubErrors);
        }
        static final Map<String, Integer> stubErrors = new TreeMap<>();
        static void err(String k, Throwable t) { stubErrors.merge(k + ":" + t.getClass().getSimpleName() + ":" + t.getMessage(), 1, Integer::sum); }
    }
}
