package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.List;

/**
 * What the mixin repair knows about the Minecraft 1.21.1 / NeoForge classes (the member index the gap report uses). An implementation answers only
 * from facts: an unknown class or a chain that leaves the index yields {@code null} or {@code chainComplete == false}, and nothing is claimed then.
 */
public interface HostIndex {
    /**
     * Methods called {@code name} as seen from {@code owner}.
     *
     * @param declared       descriptors of the methods {@code owner} itself declares (Mixin only injects into these)
     * @param chain          descriptors of every method of that name on {@code owner} or any class above it (includes {@code declared})
     * @param chainComplete  every class on the way up was in the index, so an empty {@code chain} is a proof of absence
     */
    record Lookup(List<String> declared, List<String> chain, boolean chainComplete) {
        /** The name is proven not to exist anywhere in 1.21.1. */
        public boolean gone() {
            return chain.isEmpty() && chainComplete;
        }
    }

    /** The version of the jar whose hooks are asked about ("1.18.2"), or null when nobody said: a row with a {@code source=} flag holds for that one only. */
    default String source() {
        return null;
    }

    /** True when {@code owner} is a class of the index (Minecraft or NeoForge), false when it is not (a mod, a library, or removed in 1.21.1). */
    boolean hasClass(String owner);

    /**
     * The class the translated code uses for {@code name} where the layer maps it to a stand-in (1.16.5's {@code ChunkBiomeContainer} ->
     * {@code ChunkBiomeContainer1165}), else null. A selector keeps the old name in its descriptor; the handler's parameters take the stand-in.
     */
    default String classOf(String name) {
        return null;
    }

    /** The classes above {@code owner} (superclasses and interfaces, nearest first), empty when unknown; the table of remapped targets applies to subclasses that override the method. */
    default List<String> allSupers(String owner) {
        return List.of();
    }

    /** Methods of this name, or null when {@code owner} is not a class of the index. */
    Lookup methods(String owner, String name);

    /** True when {@code owner} declares {@code name+desc} as a static method, false when as an instance method, null when not known. */
    Boolean isStatic(String owner, String name, String desc);

    /**
     * The class {@code owner} inherits {@code name+desc} from, when a subclass may override it there (the nearest class above that declares it, and
     * declares it as an instance method that is neither final, private nor package-private), else null; null too when anything on the way is unknown.
     * Lets an injection into a method the class only inherits land in an override that calls the inherited one ({@code InjectionRepair}).
     */
    default String overridableFrom(String owner, String name, String desc) {
        return null;
    }

    /** The 1.21.1 method with its instructions and local variable table, or null when the game's code is not at hand. */
    default org.objectweb.asm.tree.MethodNode code(String owner, String name, String desc) {
        return null;
    }

    /** True/false when the field's presence on {@code owner} or above is known, null when not. */
    Boolean hasField(String owner, String name);
}
