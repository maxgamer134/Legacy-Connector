package org.kylebeep.legacyconnector.loader.transform;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The methods {@link OptionalStripper#stripAbsentSignatures} will take from the jars of a set, known before they are translated, for
 * {@link CrossVersionFit}: the code of a method that will be gone asks nothing of another mod. Nothing is decided here: the method is judged by
 * {@link OptionalStripper#strips}, what the jar calls is collected by {@link OptionalStripper#called}, and a class is absent when the jar's translation
 * will find it absent ({@link LegacyJarTransformer#absentIn}). A class any jar of the set holds is there, as is one without a package (a game class by its
 * obfuscated name). What a jar removes before the stripper runs (another side's members) can only make the stripper remove more.
 */
public final class StrippedAhead {
    private final LegacyJarTransformer transformer;
    private final List<LegacyJar> jars;
    private final Map<LegacyJar, Of> of = new IdentityHashMap<>();
    private Set<String> held;

    StrippedAhead(LegacyJarTransformer transformer, List<LegacyJar> jars) {
        this.transformer = transformer;
        this.jars = List.copyOf(jars);
    }

    /** What is known about one jar. */
    private static final class Of {
        final Predicate<String> outside;
        final Map<String, Boolean> answers = new TreeMap<>();
        Set<String> called;

        Of(Predicate<String> outside) {
            this.outside = outside;
        }
    }

    private Of of(LegacyJar jar, CrossFillTable fills) {
        return of.computeIfAbsent(jar, j -> new Of(transformer.absentIn(j, fills)));
    }

    private Set<String> held() {
        if (held == null) {
            held = new HashSet<>();
            for (LegacyJar jar : jars) {
                try {
                    held.addAll(LegacyJarTransformer.namesIn(jar));
                } catch (IOException | RuntimeException e) {
                    // unreadable: holds nothing
                }
            }
        }
        return held;
    }

    private boolean absent(Of jar, String name) {
        if (name.indexOf('/') < 0 || held().contains(name)) return false;
        return jar.answers.computeIfAbsent(name, jar.outside::test);
    }

    private static Set<String> called(LegacyJar jar, Of known) throws IOException {
        if (known.called == null) known.called = LegacyJarTransformer.calledIn(jar);
        return known.called;
    }

    /** {@code nameDesc} of the methods of the class that will be removed. */
    Set<String> stripped(LegacyJar jar, CrossFillTable fills, byte[] bytes) {
        Of known = of(jar, fills);
        if (known.outside == null) return Set.of();
        Set<String> out = new HashSet<>();
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            Predicate<String> absent = name -> absent(known, name);
            for (MethodNode m : node.methods) {
                // the signature first: what the whole jar calls is read only when a signature names an absent class
                if (OptionalStripper.namesAbsent(m.desc, absent) && OptionalStripper.strips(m, called(jar, known), absent)) out.add(m.name + m.desc);
            }
        } catch (IOException | RuntimeException e) {
            return Set.of(); // unreadable: all of its code counts
        }
        return out;
    }

    /** The class without the methods that will be removed, and without what only they name; {@code bytes} itself when there are none. */
    byte[] kept(LegacyJar jar, CrossFillTable fills, byte[] bytes) {
        Set<String> stripped = stripped(jar, fills, bytes);
        if (stripped.isEmpty()) return bytes;
        try {
            ClassWriter out = new ClassWriter(0);
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, out) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    return stripped.contains(name + desc) ? null : super.visitMethod(access, name, desc, signature, exceptions);
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return out.toByteArray();
        } catch (RuntimeException e) {
            return bytes; // code that cannot be read: all of it counts, and the translation reports the class
        }
    }

    /** What was asked about classes no jar holds, one line each ({@code jar TAB class TAB answer}): a stored result holds as long as these do. */
    List<String> answers() {
        List<String> out = new ArrayList<>();
        for (LegacyJar jar : jars) {
            Of known = of.get(jar);
            if (known == null) continue;
            known.answers.forEach((name, absent) -> {
                if (!name.startsWith("java/") && !name.startsWith("net/minecraft/")) out.add(jar.existing().toAbsolutePath() + "\t" + name + "\t" + absent);
            });
        }
        return out;
    }

    /** Whether a line of {@link #answers} is still true. */
    boolean holds(String line, List<LegacyJar> of, Map<org.kylebeep.legacyconnector.loader.LegacyVersion, CrossFillTable> fills) {
        String[] c = line.split("\t");
        if (c.length != 3) return false;
        if (byPath == null) {
            byPath = new HashMap<>();
            for (LegacyJar jar : of) byPath.put(jar.existing().toAbsolutePath().toString(), jar);
        }
        LegacyJar jar = byPath.get(c[0]);
        if (jar == null) return false;
        Of known = of(jar, fills.getOrDefault(jar.version.family(), CrossFillTable.NONE));
        return known.outside != null && String.valueOf(known.outside.test(c[1])).equals(c[2]);
    }

    private Map<String, LegacyJar> byPath;
}
