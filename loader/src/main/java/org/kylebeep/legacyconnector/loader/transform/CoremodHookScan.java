package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.mapping.NotchNames;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The hooks the coremods of a mod set put into the own classes of their Minecraft version (1.7.10; 1.6.4, 1.5.2 and 1.4.7 the same way). Those classes do not exist at run time, so the transformers are shown the
 * original ones (that version's client jar, {@link VanillaJar}) once, when the mod set is translated: first under the obfuscated name, as LaunchWrapper did
 * before FML's deobfuscation, and when a transformer leaves that alone, in SRG names; a transformer whose plugin sorts after the deobfuscation is shown the SRG form only. What they add is
 * read off by {@link CoremodHookDiscovery} and written to a list the run time replays on the modern game ({@code CoremodSites}).
 *
 * <p>Known limit: Forge's full patches are not applied first, so a transformer that looks for most Forge-added instructions finds nothing. A small 1.12.2
 * overlay supplies selected Forge methods for post-deobfuscation scanning; it is not a full Forge-patched class set.
 */
public final class CoremodHookScan {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    private CoremodHookScan() {}

    /** One transformed class: which transformer, the class (SRG name), the form it was shown in, before and after (both in SRG names). */
    public record Change(String transformer, String className, boolean obfuscated, ClassNode before, ClassNode after) {}

    /** Every change the transformers make to the classes of {@code vanillaJar}. */
    public static List<Change> changes(LegacyCoreModTransformers transformers, Path vanillaJar, String mc) throws IOException {
        return changes(transformers, vanillaJar, mc, ForgeBinPatches.NONE);
    }

    /**
     * Every change the transformers make to the classes of {@code vanillaJar} as {@code forge} patched them: legacy coremods were written
     * against Forge's Minecraft (its added methods and calls), and a patch that misses its target makes some coremods drop every other
     * patch of that class.
     */
    public static List<Change> changes(LegacyCoreModTransformers transformers, Path vanillaJar, String mc, ForgeBinPatches forge) throws IOException {
        return changes(transformers, oldClasses(vanillaJar, mc, forge), mc, name -> {});
    }

    /** The same over classes already read; {@code next} hears the name of each class before it is shown (the offline reports). */
    public static List<Change> changes(LegacyCoreModTransformers transformers, OldClasses old, String mc, java.util.function.Consumer<String> next) {
        return changes(transformers, old, old.classes(), mc, next);
    }

    /** Shows {@code shown}, by the names they have in their jar; {@code old}: what a transformer finds when it reads a class of the game itself. */
    private static List<Change> changes(LegacyCoreModTransformers transformers, OldClasses old, Map<String, byte[]> shown, String mc, java.util.function.Consumer<String> next) {
        Remapper srg = old.srg();
        List<Change> out = new ArrayList<>();
        transformers.obfuscatedClasses(old);
        try {
            for (var e : shown.entrySet()) {
                String obf = e.getKey();
                String deobf = srg.map(obf);
                next.accept(deobf);
                byte[] original = e.getValue();
                byte[] originalSrg = remap(original, srg);
                java.util.Set<String> seen = new java.util.HashSet<>();
                transformers.applyToVanilla(obf.replace('/', '.'), deobf.replace('/', '.'), original, false, mc, true, (name, result) -> {
                    seen.add(name);
                    out.add(new Change(name, deobf, true, node(originalSrg), node(remap(result, srg))));
                });
                transformers.applyToVanilla(deobf.replace('/', '.'), deobf.replace('/', '.'), originalSrg, false, mc, false, java.util.Set.copyOf(seen), (name, result) -> {
                    if (seen.add(name)) out.add(new Change(name, deobf, false, node(originalSrg), node(result)));
                });
                // a plugin without a sorting index whose transformer still expects the deobfuscated class under its obfuscated name
                if (!obf.equals(deobf)) transformers.applyToVanilla(obf.replace('/', '.'), deobf.replace('/', '.'), originalSrg, false, mc, false, java.util.Set.copyOf(seen), (name, result) -> {
                    if (seen.add(name)) out.add(new Change(name, deobf, false, node(originalSrg), node(result)));
                });
                // sorted after the deobfuscation: once, the class in SRG names under the name it has in the jar (some run only once per class)
                byte[] forgeSrg = Forge1122ScanOverlay.apply(mc, deobf, originalSrg);
                transformers.applyToVanilla(obf.replace('/', '.'), deobf.replace('/', '.'), forgeSrg, true, mc, false, (name, result) -> {
                    out.add(new Change(name, deobf, false, node(forgeSrg), node(result)));
                });
            }
        } finally {
            transformers.obfuscatedClasses(null);
        }
        return out;
    }

    /** The classes of an old client jar as Forge patched them ({@code obfuscated name -> bytes}), the names FML's deobfuscation gave them, and that jar. */
    public record OldClasses(Map<String, byte[]> classes, Remapper srg, Path jar) {}

    /** Reads {@code vanillaJar} with the patches of {@code forge} applied; also what the offline copy survey ({@code tools/copysurvey}) reads. */
    public static OldClasses oldClasses(Path vanillaJar, String mc, ForgeBinPatches forge) throws IOException {
        NotchNames notch = NotchNames.get(mc);
        Map<String, byte[]> vanilla = new TreeMap<>();
        Map<String, String[]> supers = new HashMap<>();
        try (ZipFile zip = new ZipFile(vanillaJar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName().endsWith(".class")) continue;
                String name = e.getName().substring(0, e.getName().length() - 6);
                if (name.contains("/") && !name.startsWith("net/minecraft/")) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    vanilla.put(name, forge.apply(name, in.readAllBytes()));
                }
            }
        }
        // classes Forge adds to Minecraft's own packages
        for (String added : forge.addedClasses()) {
            if (added.contains("/") && !added.startsWith("net/minecraft/") || vanilla.containsKey(added)) continue;
            byte[] bytes = forge.apply(added, new byte[0]);
            if (bytes.length > 0) vanilla.put(added, bytes);
        }
        // with Forge's own classes that are shown too: a method such a class overrides has its name from the class of the game above it
        Map<String, byte[]> named = new HashMap<>(vanilla);
        for (String name : FORGE_CLASSES.getOrDefault(mc, List.of())) {
            byte[] bytes = forge.forgeClass(name);
            if (bytes != null) named.put(name, bytes);
        }
        for (var v : named.entrySet()) {
            ClassReader r = new ClassReader(v.getValue());
            String[] ifaces = r.getInterfaces();
            String[] sup = new String[ifaces.length + 1];
            sup[0] = r.getSuperName();
            System.arraycopy(ifaces, 0, sup, 1, ifaces.length);
            supers.put(v.getKey(), sup);
        }
        Remapper srg = new Remapper() {
            @Override
            public String map(String name) {
                String mcp = notch.mcpClass(name);
                return mcp != null ? mcp : name;
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                String s = notch.field(owner, name, desc, supers);
                return s != null ? s : name;
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                String s = notch.method(owner, name, desc, supers);
                return s != null ? s : name;
            }
        };
        return new OldClasses(vanilla, srg, vanillaJar);
    }

    /**
     * Forge's own classes with a place in the run time ({@code CoremodSites1122.SPLASH_COLOUR}, {@code CoremodSitesPictures1122.MODELS},
     * {@code CoremodSitesEdits.Client.GUI_FACTORY}, {@code MOD_LIST}), or whose methods the run time calls where the old game did
     * ({@code TerrainGen}: {@link CoremodMethodEnds} copies code at the start and the returns into the shim's). Nothing else is taken from them: their shim
     * classes keep their methods.
     */
    private static final Map<String, List<String>> FORGE_CLASSES = Map.of("1.12.2", List.of("net/minecraftforge/fml/client/SplashProgress",
            "net/minecraftforge/client/model/ModelLoader", "net/minecraftforge/event/terraingen/TerrainGen"),
            "1.7.10", List.of("net/minecraftforge/event/terraingen/TerrainGen", "cpw/mods/fml/client/FMLClientHandler", "cpw/mods/fml/client/GuiModList"));

    /** The classes of {@link #FORGE_CLASSES} for a version: a place in any other class of Forge's never gets a hook. */
    public static List<String> forgeClasses(String mc) {
        return FORGE_CLASSES.getOrDefault(mc, List.of());
    }

    /**
     * What the transformers change in {@link #FORGE_CLASSES}. In Forge's jar these name Minecraft's classes and members by the obfuscated names, so they are
     * shown as Minecraft's own are, before and after the deobfuscation; only the class itself has one name.
     */
    static List<Change> forgeChanges(LegacyCoreModTransformers transformers, ForgeBinPatches forge, OldClasses old, String mc) {
        Map<String, byte[]> own = new java.util.LinkedHashMap<>();
        for (String name : FORGE_CLASSES.getOrDefault(mc, List.of())) {
            byte[] bytes = forge.forgeClass(name);
            if (bytes != null) own.put(name, bytes);
        }
        return own.isEmpty() ? List.of() : changes(transformers, old, own, mc, name -> {});
    }

    /** The libraries of the old game the shim has classes for: LaunchWrapper offered those to the transformers too (LWJGL's and the loggers' it did not). */
    private static final List<String> LIBRARIES = List.of("paulscode/sound/");

    /** Whether {@code name} (legacy, internal) is a class of those libraries: what the transformers were shown is then the very class the run time has. */
    static boolean ofLibrary(String name) {
        return LIBRARIES.stream().anyMatch(name::startsWith);
    }

    /**
     * What the transformers change in the stand-ins of the old game's libraries. The stand-in itself is shown, not the library's class: code at the start and
     * the returns of a method is taken as for {@link #forgeChanges}, and a method changed inside as a whole ({@link CoremodInPlaceSwaps#changedInside}).
     */
    static List<Change> libraryChanges(LegacyCoreModTransformers transformers, org.kylebeep.legacyconnector.loader.shim.ShimIndex shim, OldClasses old, String mc) {
        String prefix = null;
        for (var v : List.of(org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10, org.kylebeep.legacyconnector.loader.LegacyVersion.V1_12_2)) if (v.id().equals(mc)) prefix = v.shimPrefix();
        if (shim == null || prefix == null) return List.of();
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (var c : shim.all()) {
            if (!c.name.startsWith(prefix)) continue;
            String name = c.name.substring(prefix.length());
            if (ofLibrary(name)) names.add(name);
        }
        Map<String, byte[]> own = new java.util.LinkedHashMap<>();
        for (String name : names) {
            byte[] bytes = transformers.standIn(name);
            if (bytes != null) own.put(name, bytes);
        }
        return own.isEmpty() ? List.of() : changes(transformers, old, own, mc, name -> {});
    }

    /** The hooks of every change, each once. */
    public static List<CoremodHookDiscovery.Hook> hooks(List<Change> changes) {
        Map<String, CoremodHookDiscovery.Hook> out = new LinkedHashMap<>();
        for (Change c : changes) {
            try {
                for (CoremodHookDiscovery.Hook h : CoremodHookDiscovery.hooks(c.before(), c.after())) out.putIfAbsent(h.toString(), h);
                for (CoremodHookDiscovery.Hook h : CoremodHookDiscovery.everyReturn(c.before(), c.after())) out.putIfAbsent(h.toString(), h);
            } catch (RuntimeException e) {
                LOG.debug("Legacy Connector: the changes of {} to {} could not be read", c.transformer(), c.className(), e);
            }
        }
        return new ArrayList<>(out.values());
    }

    /**
     * Scans and writes the hook list ({@code site TAB owner TAB name TAB descriptor} per line); an empty list removes the file. Never throws: without the list
     * the mods load as before, without their hooks in Minecraft's classes.
     */
    public static void write(LegacyCoreModTransformers transformers, Path vanillaJar, Path file, String mc) {
        write(transformers, vanillaJar, ForgeBinPatches.NONE, file, mc);
    }

    public static void write(LegacyCoreModTransformers transformers, Path vanillaJar, ForgeBinPatches forge, Path file, String mc) {
        try {
            long start = System.nanoTime();
            transformers.statics().begin();
            OldClasses old = oldClasses(vanillaJar, mc, forge);
            List<Change> changes = changes(transformers, old, mc, name -> {}), ofForge = new ArrayList<>(forgeChanges(transformers, forge, old, mc));
            ofForge.addAll(libraryChanges(transformers, CoremodInPlaceSwaps.shim(), old, mc));
            transformers.statics().write(file.resolveSibling(file.getFileName().toString().replace("coremod-hooks-", "coremod-state-")));
            // a method a coremod replaced and the shim class declares is swapped in place (CoremodInPlaceSwaps): its hooks would run the dispatch twice at
            // the places keyed by that method, so they are keyed apart (only a place outside the shim method asks for them)
            transformers.srgSources(mc).forEach((name, source) -> {
                List<Change> own = changes.stream().filter(c -> c.transformer().equals(name)).toList();
                LOG.info("Legacy Connector: {} (a Minecraft {} coremod, targets named by SRG id) was shown Minecraft {}'s classes: {} class(es) patched {}, {} hook call(s)",
                        name, source, mc, own.size(), own.stream().map(Change::className).sorted().toList(), hooks(own).size());
            });
            transformers.mcpSources(mc).forEach((name, source) -> {
                List<Change> own = changes.stream().filter(c -> c.transformer().equals(name)).toList();
                if (!own.isEmpty()) LOG.info("Legacy Connector: {} (a Minecraft {} coremod) was shown Minecraft {}'s classes under the MCP names of its version: {} class(es) patched {}, {} hook call(s)",
                        name, source, mc, own.size(), own.stream().map(Change::className).sorted().toList(), hooks(own).size());
            });
            List<CoremodHookDiscovery.Hook> hooks = new ArrayList<>(CoremodInPlaceSwaps.markSwapped(hooks(changes), changes, mc));
            hooks.addAll(hooks(ofForge));
            CoremodAdditionMixins.record(mc, changes);
            CoremodAdditionMixins.recordForge(mc, ofForge);
            CoremodClassSwaps.write(changes, file.resolveSibling(file.getFileName().toString().replace("coremod-hooks-", "coremod-swaps-")), mc);
            CoremodInPlaceSwaps.list(changes, file.resolveSibling(file.getFileName().toString().replace("coremod-hooks-", "coremod-swaps-")), mc);
            writeStructure(changes, file.resolveSibling(file.getFileName().toString().replace("coremod-hooks-", "coremod-structure-")), mc);
            if (hooks.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            // a hook whose result the transformer stores into a field it added to the class: the sixth column names that field's state key (CoremodFields)
            java.util.Set<String> addedFields;
            try {
                addedFields = CoremodAddedFields.keys(changes);
            } catch (RuntimeException e) {
                addedFields = java.util.Set.of();
            }
            StringBuilder text = new StringBuilder();
            for (CoremodHookDiscovery.Hook h : hooks) {
                String store = h.store();
                text.append(line(h, addedFields.contains(store) ? store : "", mc)).append('\n');
            }
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
            LOG.info("Legacy Connector: legacy coremods put {} hook call(s) into {} of Minecraft {}'s classes ({} ms); the run time replays the ones it has a place for",
                    hooks.size(), changes.stream().map(Change::className).distinct().count(), mc, (System.nanoTime() - start) / 1_000_000);
        } catch (IOException | RuntimeException | LinkageError e) {
            LOG.warn("Legacy Connector: the hooks legacy coremods put into Minecraft's classes could not be listed: {}", e.toString());
            LOG.debug("Legacy Connector: coremod hook scan failure", e);
        }
    }

    /**
     * A hook as a line of the list, without the empty columns at its end: key, owner, name, descriptor, op, stored field, the key the instruction diff gave
     * before the insertion was moved to its real place (the run time's fallback), the mixin's listing ({@link VanillaMixinHooks} writes those lines), the
     * constants the transformer passes for the hook's last parameters ({@link CoremodHookDiscovery.Hook#pushed}).
     */
    static String line(CoremodHookDiscovery.Hook h, String store, String mc) {
        // pre-1.7 lists name 1.7.10's classes: the run time's places (CoremodSites) are keyed by those (PreSeventeenKeys)
        List<String> columns = new java.util.ArrayList<>(List.of(PreSeventeenKeys.toSeventeen(mc, h.site()), h.owner(), h.name(), PreSeventeenKeys.toSeventeen(mc, h.desc()),
                h.combineOp(), store, h.raw().isEmpty() ? "" : PreSeventeenKeys.toSeventeen(mc, h.raw()), "", h.pushed()));
        while (columns.size() > 5 && columns.getLast().isEmpty()) columns.removeLast();
        return String.join("\t", columns);
    }

    /** The structural additions of every change, each once ({@code kind TAB class TAB name TAB desc TAB access} per line); an empty list removes the file. */
    static void writeStructure(List<Change> changes, Path file, String mc) throws IOException {
        Map<String, CoremodHookDiscovery.Addition> out = new LinkedHashMap<>();
        for (Change c : changes) {
            try {
                for (CoremodHookDiscovery.Addition a : CoremodHookDiscovery.additions(c.before(), c.after())) out.putIfAbsent(a.toString(), a);
            } catch (RuntimeException e) {
                LOG.debug("Legacy Connector: the additions of {} to {} could not be read", c.transformer(), c.className(), e);
            }
        }
        if (out.isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        // an added instance field the transformer initialises in a constructor it patched: its initialiser is a sixth column (the run time's CoremodFields reads it)
        Map<String, String> inits;
        try {
            inits = CoremodAddedFields.initializers(changes);
        } catch (RuntimeException e) {
            inits = Map.of();
        }
        StringBuilder text = new StringBuilder();
        for (CoremodHookDiscovery.Addition a : out.values()) {
            text.append(a);
            String init = a.kind().equals("field") ? inits.get(a.className() + "." + a.name() + ":" + a.desc()) : null;
            if (init != null && !init.isEmpty()) text.append('\t').append(init);
            text.append('\n');
        }
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
        LOG.info("Legacy Connector: legacy coremods added {} interface(s), field(s) and method(s) to {} of Minecraft {}'s classes (listed in {}; interfaces of mod jars and their accessors are applied as mixins)",
                out.size(), out.values().stream().map(CoremodHookDiscovery.Addition::className).distinct().count(), mc, file.getFileName());
    }

    private static byte[] remap(byte[] bytes, Remapper remapper) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassRemapper(writer, remapper), 0);
        return writer.toByteArray();
    }

    private static ClassNode node(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }
}
