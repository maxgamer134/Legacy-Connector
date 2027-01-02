package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LoaderFlags;
import org.kylebeep.legacyconnector.loader.fabric.GameCode;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex;

/**
 * The mixin repair's view of the 1.21.1 classes: the member index of the gap report ({@link McMembers1201}) walked up the class tree of
 * {@link Mc1201Hierarchy}. No second index exists; a chain that leaves the index is reported as incomplete and then nothing is claimed.
 */
final class McHostIndex1201 implements HostIndex {
    private static final Set<String> OBJECT_METHODS = Set.of("equals", "hashCode", "toString", "getClass", "notify", "notifyAll", "wait", "clone", "finalize");

    private final Mc1201Hierarchy h;
    private final java.util.function.UnaryOperator<String> classes;
    private final String source;

    McHostIndex1201(Mc1201Hierarchy h) {
        this(h, c -> null);
    }

    /** {@code classes}: the class table's mapping (stand-ins included), null for a class it does not map. */
    McHostIndex1201(Mc1201Hierarchy h, java.util.function.UnaryOperator<String> classes) {
        this(h, classes, null);
    }

    /** {@code source}: the version of the jar the asked hooks come from, or null. */
    McHostIndex1201(Mc1201Hierarchy h, java.util.function.UnaryOperator<String> classes, String source) {
        this.h = h;
        this.classes = classes;
        this.source = source;
    }

    /** The installed game's code, read on first use. A system property names one jar instead, for the offline tools. */
    private static final class Game {
        static final GameCode CODE = load();

        private static GameCode load() {
            String jar = LoaderFlags.GAME_JAR.get();
            return jar == null ? GameCode.installed() : new GameCode(java.nio.file.Path.of(jar), java.nio.file.Path.of(jar));
        }
    }

    @Override
    public org.objectweb.asm.tree.MethodNode code(String owner, String name, String desc) {
        try {
            var c = Game.CODE.host(owner);
            if (c != null) for (var m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        } catch (RuntimeException e) {
            // unreadable game jar: nothing is concluded
        }
        return null;
    }

    @Override
    public String source() {
        return source;
    }

    @Override
    public String classOf(String name) {
        return classes.apply(name);
    }

    @Override
    public boolean hasClass(String owner) {
        return McMembers1201.hasClass(owner);
    }

    @Override
    public List<String> allSupers(String owner) {
        List<String> out = new ArrayList<>();
        ArrayDeque<String> todo = new ArrayDeque<>(h.supers(owner));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!seen.add(c)) continue;
            out.add(c);
            todo.addAll(h.supers(c));
        }
        return out;
    }

    @Override
    public Lookup methods(String owner, String name) {
        McMembers1201.Members own = McMembers1201.get(owner);
        if (own == null) return null;
        List<String> declared = named(own, name);
        // methods the layer's own mixins put back (E rows of mixin-targets.tsv): they exist when mods' mixins apply
        for (String d : org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(owner, name)) if (!declared.contains(d)) declared.add(d);
        List<String> chain = new ArrayList<>(declared);
        boolean[] complete = {true};
        Set<String> seen = new HashSet<>();
        seen.add(owner);
        for (String s : h.supers(owner)) walk(s, name, chain, complete, seen);
        return new Lookup(declared, chain, complete[0]);
    }

    private void walk(String cls, String name, List<String> chain, boolean[] complete, Set<String> seen) {
        if (!seen.add(cls)) return;
        if (cls.equals("java/lang/Object")) {
            if (OBJECT_METHODS.contains(name)) complete[0] = false; // the index does not carry Object's signatures
            return;
        }
        McMembers1201.Members mm = McMembers1201.get(cls);
        if (mm == null) {
            // a library class above the target (FriendlyByteBuf extends netty's ByteBuf): read by reflection when the loader sees it, else unknown
            List<String> library = Mixin1201.libraryMethodsNamed(cls, name);
            if (library == null) complete[0] = false;
            else for (String d : library) if (!chain.contains(d)) chain.add(d);
            return;
        }
        for (String d : named(mm, name)) if (!chain.contains(d)) chain.add(d);
        for (String s : h.supers(cls)) walk(s, name, chain, complete, seen);
    }

    private static List<String> named(McMembers1201.Members mm, String name) {
        List<String> out = new ArrayList<>();
        String prefix = name + "(";
        for (String m : mm.methods()) if (m.startsWith(prefix)) out.add(m.substring(name.length()));
        return out;
    }

    @Override
    public Boolean isStatic(String owner, String name, String desc) {
        Boolean emulated = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulatedStatic(owner, name, desc);
        if (emulated != null) return emulated;
        return McMembers1201.isStatic(owner, name + desc);
    }

    @Override
    public String overridableFrom(String owner, String name, String desc) {
        McMembers1201.Members own = McMembers1201.get(owner);
        if (own == null || own.methods().contains(name + desc) || Boolean.TRUE.equals(Mc1201Hierarchy.minecraftIsInterface(owner))) return null;
        // up the superclass chain only: the JVM resolves a superclass's method before an interface's default one, and a default is left alone here
        Set<String> seen = new HashSet<>();
        for (List<String> up = h.supers(owner); !up.isEmpty() && seen.add(up.get(0)); up = h.supers(up.get(0))) {
            String c = up.get(0);
            if (c.equals("java/lang/Object")) return null;
            McMembers1201.Members mm = McMembers1201.get(c);
            // a library class above (not in the index): what it declares is unknown, so is the nearest declarer
            if (mm == null) return null;
            if (!mm.methods().contains(name + desc)) continue;
            McMembers1201.Members hidden = McMembers1201.hidden(c);
            if (hidden != null && hidden.methods().contains(name + desc)) return null;
            if (!Boolean.FALSE.equals(McMembers1201.isStatic(c, name + desc)) || !Boolean.FALSE.equals(McMembers1201.isFinal(c, name + desc))) return null;
            return c;
        }
        return null;
    }

    @Override
    public Boolean hasField(String owner, String name) {
        return field(owner, name, new HashSet<>());
    }

    private Boolean field(String owner, String name, Set<String> seen) {
        if (owner.startsWith("java/") || !seen.add(owner)) return false;
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) return null;
        for (String f : mm.fields()) if (f.startsWith(name + ":")) return true;
        Boolean result = false;
        for (String s : h.supers(owner)) {
            Boolean r = field(s, name, seen);
            if (r == null) result = null;
            else if (r) return true;
        }
        return result;
    }
}
