package org.kylebeep.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The names the compiler made in Minecraft's classes that differ between the original class files, which players run, and the recompiled ones of a
 * developer's build ({@code compiler-names.tsv}, written by {@code tools/gen_compiler_names.py}). The member index ({@link McMembers1201}) and a
 * development game are of the recompiled form. A local an anonymous class captured is {@code val$data} for players and {@code val$serverData} there, so
 * the tables name what players have, and a development game gets the other name beside it.
 */
public final class CompilerNames1201 {
    /** {@code kind}: c a class, f a field, m a method; {@code original} or {@code recompiled} is {@code -} when that form has none. */
    public record Name(String owner, char kind, String original, String recompiled, String desc) {}

    private static Map<String, List<Name>> names;

    private CompilerNames1201() {}

    /** The differing names, by the class that holds them. */
    public static synchronized Map<String, List<Name>> all() {
        if (names != null) return names;
        Map<String, List<Name>> read = new HashMap<>();
        try (InputStream in = ForwardStage.D_1201.open("compiler-names.tsv")) {
            if (in == null) throw new IllegalStateException("compiler-names.tsv is missing");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l = r.readLine(); l != null; l = r.readLine()) {
                if (l.isBlank() || l.charAt(0) == '#') continue;
                String[] f = l.split("\t", -1);
                read.computeIfAbsent(f[0], k -> new ArrayList<>()).add(new Name(f[0], f[1].charAt(0), f[2], f[3], f[4]));
            }
        } catch (IOException e) {
            throw new IllegalStateException("compiler-names.tsv cannot be read", e);
        }
        return names = read;
    }

    /** The name a development game has for the captured local players have as {@code name}, or null when it is the same or there is none. */
    static String recompiledField(String owner, String name, String desc) {
        for (Name n : all().getOrDefault(owner, List.of())) {
            if (n.kind == 'f' && n.original.equals(name) && n.desc.equals(desc) && !n.recompiled.equals("-")) return n.recompiled;
        }
        return null;
    }

    /** {@code name:desc} of a field of the recompiled form as players have it. */
    static String playersField(String owner, String nameAndDesc) {
        if (!nameAndDesc.startsWith("val$")) return nameAndDesc;
        for (Name n : all().getOrDefault(owner, List.of())) {
            if (n.kind == 'f' && !n.original.equals("-") && nameAndDesc.equals(n.recompiled + ":" + n.desc)) return n.original + ":" + n.desc;
        }
        return nameAndDesc;
    }
}
