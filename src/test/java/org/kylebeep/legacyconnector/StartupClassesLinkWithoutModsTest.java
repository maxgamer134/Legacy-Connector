package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The classes the layer reaches from its constructor link without the optional mods it has bridges for. A method that returns or passes a mod's type makes
 * Java's verifier load that type when the class is linked, whether or not the method ever runs: arcane salvage's own item class, returned by a method of a
 * class every start links, stopped the whole layer without Iron's Spells installed.
 *
 * <p>Followed are the calls, lambdas and method references of each reached method, and every method of a class that is instantiated. A class that needs a mod
 * is not entered; the place that calls it has to be guarded and listed in {@link #GUARDED}.
 */
class StartupClassesLinkWithoutModsTest {
    private static final String LAYER = "org/kylebeep/legacyconnector/";
    private static final ClassLoader CLASSES = StartupClassesLinkWithoutModsTest.class.getClassLoader();

    /** The classes that may call into one that needs a mod, because they only run with that mod installed: {@code caller -> class}, without the layer's package. */
    private static final Set<String> GUARDED = Set.of(
            // NativeMods.startOptional("sable", ...)
            "LegacyConnector -> compat/sable/SableCompat",
            // NativeMods.startOptional("mekanism", ...) in LibraryCompat.registerCapabilities
            "compat/mekanism/ChemicalCapabilities -> compat/mekanism/KindViews",
            // the listener is only there behind ModList.isLoaded("emi")
            "v1_12_2/client/Client1122 -> compat/emi/Emi1122Plugin",
            // each behind NativeMods.isLoaded("curios")
            "LegacyConnector -> compat/curios/CuriosBaubles",
            "v1_7_10/Data1710 -> compat/curios/CuriosBaubles",
            "v1_7_10/Platform1710 -> compat/curios/CuriosBaubles",
            "compat/curios/BaublesClient -> compat/curios/CuriosBaubles",
            "v1_12_2/Data1122 -> compat/curios/CuriosBaubles1122",
            "v1_12_2/Platform1122 -> compat/curios/CuriosBaubles1122",
            // LibraryCompat.init asks for the modern Forestry first, and everything below it is part of that bridge
            "compat/LibraryCompat$Client -> compat/forestry/Backpacks",
            "compat/LibraryCompat$Forestry -> compat/forestry/Backpacks",
            "compat/forestry/genetics/ModernGenomes -> compat/forestry/genetics/Effects$Alias",
            // ForestryBridge.install and installBlocks return first when ForestryBridge.active() says that the modern Forestry is not there
            "compat/forestry/ForestryBridge -> compat/forestry/Backpacks",
            "compat/forestry/ForestryBridge -> compat/forestry/genetics/BeeRoot",
            "compat/forestry/ForestryBridge -> compat/forestry/genetics/OwnCondition",
            "compat/forestry/OldStacks -> compat/forestry/genetics/OldBees",
            "compat/forestry/genetics/SpeciesData -> compat/forestry/genetics/BeeRoot",
            // the machine test asks for JEI's categories only behind ModList.isLoaded("jei")
            "compat/nei/MachineAudit -> compat/jei/JeiMachines",
            // GeckoArmor.register returns before it when GeckoLib 3 for Fabric (which needs Fabric API) is not there
            "compat/fabric/GeckoArmor -> fabric/v1_16_5/LegacyArmorRenderingRegistry",
            // behind ModList.isLoaded("fabric_resource_conditions_api_v1")
            "v1_20_1/ForgeIds1201 -> fabric/v1_20_1/FabricConditions",
            // DroppedItems1201.create runs for an item the installed Iron's Spells lacks, and catches the LinkageError
            "v1_20_1/compat/ironsspells/DroppedItems1201 -> v1_20_1/compat/ironsspells/DroppedItems1201$Own");

    private final Set<String> optional = optionalClasses();
    private final Map<String, ClassNode> nodes = new HashMap<>();
    /** The mod class each class of the layer asked for when it was linked, or "". */
    private final Map<String, String> asked = new HashMap<>();

    StartupClassesLinkWithoutModsTest() throws IOException {}

    @Test
    void everyStartLinksWithoutTheMods() throws IOException {
        assertTrue(optional.contains("io.redspace.ironsspellbooks.item.ArcaneSalvageItem"), "the optional mods are not known (build.gradle: legacytest.optionalLibs)");
        Map<String, String> places = new HashMap<>();
        Set<String> reached = reach(LAYER + "LegacyConnector", places);
        assertTrue(reached.contains(LAYER + "v1_20_1/compat/ironsspells/DroppedItems1201"), "the start of the 1.20.1 layer is not followed: " + reached.size() + " classes");
        Set<String> found = new TreeSet<>(places.keySet());
        found.removeAll(GUARDED);
        assertTrue(found.isEmpty(), () -> {
            StringBuilder b = new StringBuilder("These classes are linked at every start and need an optional mod (keep the mod's types in a nested class that is only"
                    + " touched when the mod is there; if the call is guarded, list it in GUARDED):");
            for (String p : found) b.append("\n  ").append(p).append(": ").append(places.get(p));
            return b.toString();
        });
        Set<String> stale = new TreeSet<>(GUARDED);
        stale.removeAll(places.keySet());
        assertEquals(Set.of(), stale, "GUARDED names calls that are no longer there");
    }

    @Test
    void theCheckSeesAMethodThatReturnsAModsItem() throws IOException {
        Map<String, String> places = new HashMap<>();
        reach(Caller.class.getName().replace('.', '/'), places);
        assertEquals(1, places.size(), places.toString());
        assertTrue(places.values().iterator().next().contains("io.redspace.ironsspellbooks.item.ArcaneSalvageItem"), places.toString());
        assertFalse(places.keySet().iterator().next().contains("Harmless"), places.toString());
    }

    /** What must not be reached at every start. */
    static final class Returns {
        static void init() {}

        static net.minecraft.world.item.Item salvage() {
            return new io.redspace.ironsspellbooks.item.ArcaneSalvageItem();
        }
    }

    /** Names the class without making the verifier load it. */
    static final class Harmless {
        static void init() {}

        static Class<?> salvage() {
            return io.redspace.ironsspellbooks.item.ArcaneSalvageItem.class;
        }
    }

    static final class Caller {
        static void init() {
            Runnable later = Harmless::init;
            later.run();
            Returns.init();
        }
    }

    /** The layer's classes reached from any method of {@code root}; {@code places} gets the calls into classes that need a mod. */
    private Set<String> reach(String root, Map<String, String> places) throws IOException {
        Set<String> classes = new HashSet<>();
        Set<String> seen = new HashSet<>();
        Deque<String[]> todo = new ArrayDeque<>();
        String wants = asks(root);
        if (!wants.isEmpty()) places.put("start -> " + root.substring(LAYER.length()), "asks for " + wants);
        for (MethodNode m : node(root).methods) todo.add(new String[] {root, m.name, m.desc});
        while (!todo.isEmpty()) {
            String[] at = todo.poll();
            if (!seen.add(at[0] + "." + at[1] + at[2])) continue;
            ClassNode c = node(at[0]);
            if (c == null) continue;
            if (classes.add(at[0])) todo.add(new String[] {at[0], "<clinit>", "()V"});
            // an object of the layer is handed to the game or a registry, which calls its other methods
            if (at[1].equals("<init>")) for (MethodNode m : c.methods) if ((m.access & Opcodes.ACC_STATIC) == 0) todo.add(new String[] {at[0], m.name, m.desc});
            MethodNode method = c.methods.stream().filter(m -> m.name.equals(at[1]) && m.desc.equals(at[2])).findFirst().orElse(null);
            if (method == null) {
                if (c.superName != null && c.superName.startsWith(LAYER)) todo.add(new String[] {c.superName, at[1], at[2]});
                continue;
            }
            for (AbstractInsnNode i : method.instructions) {
                if (i instanceof MethodInsnNode call) follow(at, call.owner, call.name, call.desc, todo, places);
                else if (i instanceof FieldInsnNode field) follow(at, field.owner, "<clinit>", "()V", todo, places);
                else if (i instanceof InvokeDynamicInsnNode lambda) {
                    for (Object o : lambda.bsmArgs) {
                        if (o instanceof Handle h && h.getTag() >= Opcodes.H_INVOKEVIRTUAL) follow(at, h.getOwner(), h.getName(), h.getDesc(), todo, places);
                    }
                }
            }
        }
        return classes;
    }

    private void follow(String[] from, String owner, String name, String desc, Deque<String[]> todo, Map<String, String> places) {
        if (!owner.startsWith(LAYER)) return;
        String wants = asks(owner);
        if (wants.isEmpty()) todo.add(new String[] {owner, name, desc});
        else if (!owner.equals(from[0])) {
            places.putIfAbsent(from[0].substring(LAYER.length()) + " -> " + owner.substring(LAYER.length()), from[1] + " calls " + name + ", linking it asks for " + wants);
        }
    }

    private ClassNode node(String name) throws IOException {
        if (nodes.containsKey(name)) return nodes.get(name);
        ClassNode c = null;
        try (InputStream in = CLASSES.getResourceAsStream(name + ".class")) {
            if (in != null) new ClassReader(in).accept(c = new ClassNode(), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        nodes.put(name, c);
        return c;
    }

    /** What the layer compiles against and a game without optional mods does not have. */
    private static Set<String> optionalClasses() throws IOException {
        Set<String> out = new HashSet<>();
        for (String path : System.getProperty("legacytest.optionalLibs", "").split(File.pathSeparator)) {
            // MixinExtras and the compile-time annotations are in every game or never asked for
            if (!path.endsWith(".jar") || !Files.isRegularFile(Path.of(path)) || new File(path).getName().startsWith("mixinextras")) continue;
            try (ZipFile zip = new ZipFile(path)) {
                for (String n : (Iterable<String>) zip.stream().map(e -> e.getName())::iterator) {
                    if (n.endsWith(".class")) out.add(n.substring(0, n.length() - 6).replace('/', '.'));
                }
            }
        }
        return out;
    }

    private String asks(String internal) {
        return asked.computeIfAbsent(internal, n -> link(n.replace('/', '.')));
    }

    /** The optional class the verifier asked for while linking this class, or "". */
    private String link(String name) {
        List<String> missing = new java.util.ArrayList<>();
        ClassLoader without = new ClassLoader(CLASSES) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (n.startsWith("org.kylebeep.legacyconnector.")) {
                    synchronized (getClassLoadingLock(n)) {
                        Class<?> c = findLoadedClass(n);
                        if (c != null) return c;
                        try (InputStream in = CLASSES.getResourceAsStream(n.replace('.', '/') + ".class")) {
                            if (in == null) throw new ClassNotFoundException(n);
                            byte[] b = in.readAllBytes();
                            return defineClass(n, b, 0, b.length);
                        } catch (IOException e) {
                            throw new ClassNotFoundException(n, e);
                        }
                    }
                }
                if (optional.contains(n)) {
                    missing.add(n);
                    throw new ClassNotFoundException(n);
                }
                return super.loadClass(n, resolve);
            }
        };
        try {
            // asking for the constructors links the class (and with it runs the verifier) but not its static initializer
            Class.forName(name, false, without).getDeclaredConstructors();
        } catch (ClassNotFoundException | LinkageError e) {
            if (!missing.isEmpty()) return missing.get(0);
        }
        return "";
    }
}
