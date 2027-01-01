package org.kylebeep.legacyconnector.loader.shim;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal structural view of a class: hierarchy plus member signatures. Used for link checking and for
 * resolving which class actually declares a member referenced through a subclass.
 */
public final class ClassInfo {
    public final String name;
    public final String superName;
    public final List<String> interfaces;
    public final int access;
    /** Keyed by {@code name + descriptor}. Value is the member access flags. */
    public final Map<String, Integer> methods = new HashMap<>();
    /** Keyed by {@code name + ":" + descriptor}. */
    public final Map<String, Integer> fields = new HashMap<>();
    /**
     * The supertypes as the class's own jar names them before translation ({@code [super, interfaces...]}; notch names in a reobfuscated jar), set for the
     * classes {@code LegacyJarTransformer.scan} returns: another jar's subclass of such a class finds the vanilla members it inherits through them.
     */
    public String[] originalSupers;
    /** The name the class has in its own jar before translation (a default-package class is renamed into a package), set like {@link #originalSupers}. */
    public String originalName;
    /**
     * For a mixin accessor interface of a 1.20.1 peer jar: the accessors and invokers its own translation stands in (they leave the interface, or the interface
     * its config), keyed {@code owner.name+desc} to the helper, in the forms of {@code Mixin1201.Stats.standIns} and {@code instanceStandIns}. Another jar
     * of the set that calls them (an add-on calling its base mod's accessor) redirects its calls the same way. Empty for every other class.
     */
    public final Map<String, String> staticStandIns = new HashMap<>();
    public final Map<String, String> instanceStandIns = new HashMap<>();
    /**
     * Invokers of a peer jar's mixin accessor interface that its translation re-declares with the 1.21.1 descriptor ({@code Mixin1201.Reshaped}, encoded):
     * {@code owner.name+oldDesc} to "newDesc|old index per new parameter|supplier per new parameter". Another jar's calls go through the same bridge.
     */
    public final Map<String, String> reshapedInvokers = new HashMap<>();
    /**
     * Accessors of a peer jar's mixin accessor interface whose field 1.21.1 kept with another type ({@code Mixin1201.Retyped}, encoded): they leave the
     * interface too. {@link #accessorsGone}: nothing of the interface applies any more, so it is out of its config and must not be loaded.
     */
    public final Map<String, String> retypedAccessors = new HashMap<>();
    public boolean accessorsGone;
    /** Accessors of a peer jar's mixin accessor interface that its translation renames ({@code AccessorNames1201}): {@code owner.name+desc} to the new name. */
    public final Map<String, String> renamedAccessors = new HashMap<>();
    /**
     * For a class of an in-place (Forge 1.16.5 to 1.20.1) peer jar: its own methods that its translation renamed because they collided with a game method
     * the class calls by SRG id ({@code SelfCallCollisions}), as {@code name+desc} in the jar's names before translation. Another jar of the set that calls
     * or overrides them follows the rename. Empty for every other class.
     */
    public final java.util.Set<String> selfCallRenamed = new java.util.HashSet<>();
    /**
     * The same for methods that are renamed only when none of these types of other jars declares a method of that name ({@code name+desc} to the types): the scan
     * of one jar does not know them, a jar's translation asks the set.
     */
    public final Map<String, java.util.Set<String>> selfCallUndecided = new HashMap<>();
    /**
     * Those of {@link #selfCallUndecided} that are renamed only when a game class above the class has the method too, and the jar reaches that one through
     * another jar's class: per class of the family the types above it outside the jar, comma separated ({@code !} in front: only an SRG id counts).
     */
    public final Map<String, java.util.Set<String>> selfCallBelow = new HashMap<>();
    /**
     * The names of the class's instance methods that a game method has or had too: a class of another jar below it that declares one overrides this one.
     * {@link #methods} of a scanned jar holds only what the migration tables name. {@link #selfCallGame}: the version the names were compared with, null
     * when nothing is known.
     */
    public final java.util.Set<String> selfCallDeclares = new java.util.HashSet<>();
    public String selfCallGame;
    /**
     * For a mixin class of a peer jar: the classes it targets, and the methods it declares that are not {@code @Shadow} ({@code name+desc}). Those
     * members exist on the targets once Mixin has run, so another jar of the set calling them (an add-on calling KubeJS's {@code Player.kjs$getData()})
     * links. Empty for every other class.
     */
    public List<String> mixinTargets = List.of();
    public java.util.Set<String> mixinMethods = java.util.Set.of();
    /** For a mixin class of an in-place peer jar: the interfaces it puts on its targets. For an interface, while a jar is scanned: its instance methods. */
    public List<String> mixinInterfaces = List.of();
    /** For an interface of an in-place peer jar (not a mixin): its default methods, {@code name+desc}. */
    public java.util.Set<String> defaultMethods = java.util.Set.of();
    public java.util.Set<String> interfaceMethods = java.util.Set.of();

    public ClassInfo(String name, String superName, List<String> interfaces, int access) {
        this.name = name;
        this.superName = superName;
        this.interfaces = interfaces;
        this.access = access;
    }

    public static ClassInfo of(org.objectweb.asm.tree.ClassNode node) {
        ClassInfo info = new ClassInfo(node.name, node.superName, List.copyOf(node.interfaces), node.access);
        for (var f : node.fields) info.fields.put(f.name + ":" + f.desc, f.access);
        for (var m : node.methods) info.methods.put(m.name + m.desc, m.access);
        return info;
    }

    public boolean hasMethod(String name, String desc) {
        return methods.containsKey(name + desc);
    }

    public boolean hasField(String name, String desc) {
        return fields.containsKey(name + ":" + desc);
    }

    /** Field names only; virtual-field accessors are matched by name and owner type. */
    public boolean hasFieldNamed(String name) {
        String prefix = name + ":";
        for (String key : fields.keySet()) {
            if (key.startsWith(prefix)) return true;
        }
        return false;
    }

    /**
     * What reading this class of an in-place peer jar asked about the installed native mods ({@code kind TAB question} to the answer): a translation that looks
     * the class up depends on those answers too ({@code TranslationDeps}).
     */
    public Map<String, String> asked = Map.of();
}
