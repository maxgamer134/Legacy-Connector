package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The hook list the loader wrote ({@code coremod-hooks-<mc>.txt}, one line per hook call: key, owner, name, descriptor, combine op, stored field,
 * earlier key, the coremod's list it depends on), indexed by place key, and which place takes which hook.
 *
 * <p>The seventh column is the key the loader's instruction diff gave before it moved an insertion to the instruction the transformer really put it
 * after. Places written against that earlier key keep their hook through it, unless a place asks for the hook's real key: then the hook runs there
 * only, never at both places.
 *
 * <p>The eighth column names a mixin whose handler the hook is, as {@code <config> <mixin>}: one that a coremod lists in code
 * ({@code IEarlyMixinLoader.getMixins}). It is a hook only while the coremod's answer of this start names it ({@link CoreModPlugins#listsMixin}).
 *
 * <p>The ninth column holds the constants the transformer passes for the hook's last parameters ({@link CoremodSites.Listed#pushed}).
 */
final class CoremodHookIndex {
    /** In front of a place's key: only hooks listed under it now, none whose earlier key it was (the loader found that they stand elsewhere in the method). */
    static final String REAL_KEY_ONLY = "^";

    /** Key without the {@code @n} of repeats to the hooks there. */
    final Map<String, List<CoremodSites.Listed>> listed = new HashMap<>();
    /** The same with the {@code @n} kept (the first occurrence has none): a place key written {@code =site@3} asks for that occurrence only, and so does one with a number. */
    private final Map<String, List<CoremodSites.Listed>> exact = new HashMap<>();
    private final Map<String, List<CoremodSites.Listed>> earlier = new HashMap<>();
    private final Map<String, List<CoremodSites.Listed>> earlierExact = new HashMap<>();
    /** The hooks of mixins a coremod lists in code, with {@code <config> <mixin>}. */
    private final Map<CoremodSites.Listed, String> listing = new IdentityHashMap<>();
    /** Hooks a place took by their own key. */
    private final Set<CoremodSites.Listed> claimed = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    /** Adds one line of a hook list; lines with fewer than four columns are skipped. */
    void add(String line) {
        String[] p = line.split("\t");
        if (p.length < 4) return;
        String site = p[0].replaceFirst("@\\d+$", "");
        CoremodSites.Listed l = new CoremodSites.Listed(site, p[1], p[2], p[3], p.length > 4 ? p[4] : "", p.length > 8 ? p[8] : "");
        if (p.length > 7 && !p[7].isEmpty()) listing.put(l, p[7]);
        listed.computeIfAbsent(site, k -> new ArrayList<>()).add(l);
        exact.computeIfAbsent(p[0], k -> new ArrayList<>()).add(l);
        if (p.length > 6 && !p[6].isEmpty()) {
            earlier.computeIfAbsent(p[6].replaceFirst("@\\d+$", ""), k -> new ArrayList<>()).add(l);
            earlierExact.computeIfAbsent(p[6], k -> new ArrayList<>()).add(l);
        }
    }

    /**
     * The hooks a place with these keys takes, each hook method once: first those listed under the keys (the place claims them), then those whose
     * earlier key is one of the keys, which go into {@code viaEarlier} as well.
     */
    List<CoremodSites.Listed> take(String[] keys, Set<CoremodSites.Listed> viaEarlier) {
        Map<String, CoremodSites.Listed> once = new LinkedHashMap<>(); // several legacy places can be one modern place: each hook method once
        for (String asked : keys) {
            String key = asked.startsWith(REAL_KEY_ONLY) ? asked.substring(REAL_KEY_ONLY.length()) : asked;
            List<CoremodSites.Listed> found = key.startsWith("=") ? exact.getOrDefault(key.substring(1), List.of())
                    : numbered(key) ? exact.getOrDefault(key, List.of()) : listed.getOrDefault(key, List.of());
            for (CoremodSites.Listed l : found) {
                String method = l.owner() + "." + l.name() + l.desc();
                CoremodSites.Listed same = once.putIfAbsent(method, l);
                // one method called twice at the same place with different constants (its ids): two hooks
                if (same != null && same.site().equals(l.site()) && !same.pushed().equals(l.pushed())) once.putIfAbsent(method + " " + l.pushed(), l);
                claimed.add(l);
            }
        }
        for (String key : keys) {
            if (key.startsWith(REAL_KEY_ONLY)) continue;
            List<CoremodSites.Listed> found = key.startsWith("=") ? earlierExact.getOrDefault(key.substring(1), List.of())
                    : numbered(key) ? earlierExact.getOrDefault(key, List.of()) : earlier.getOrDefault(key, List.of());
            for (CoremodSites.Listed l : found) {
                if (once.putIfAbsent(l.owner() + "." + l.name() + l.desc(), l) == null) viaEarlier.add(l);
            }
        }
        return new ArrayList<>(once.values());
    }

    /** {@code site@2}: the hooks are listed without the number, such a key would find none of them. */
    static boolean numbered(String key) {
        int at = key.lastIndexOf('@');
        return at >= 0 && at < key.length() - 1 && key.chars().skip(at + 1).allMatch(c -> c >= '0' && c <= '9');
    }

    /** Whether the hook's mixin applies: always, but for one the coremod itself decides on ({@code named}: whether its list has {@code <config> <mixin>}). */
    boolean applies(CoremodSites.Listed l, java.util.function.Predicate<String> named) {
        String of = listing.get(l);
        return of == null || named.test(of);
    }

    /** Whether a place may call this hook: not when it has it by its earlier key only and another place took it by its real key. */
    boolean usable(CoremodSites.Listed l, Set<CoremodSites.Listed> viaEarlier) {
        return !(viaEarlier.contains(l) && claimed.contains(l));
    }

    /**
     * The keys of a hook in front of everything a method does. The loader takes an argument that the method itself loads first for the method's own, so such a
     * hook may be listed {@code after:} one of the {@code loads}, the instructions the method starts with. Only by its real key: a hook whose earlier key was one
     * of these stands further down.
     */
    static String[] heads(String method, String... loads) {
        List<String> keys = new ArrayList<>(List.of(method + "#head", method + "#head-cancel"));
        for (String load : loads) {
            keys.add(REAL_KEY_ONLY + method + "#after:" + load);
            keys.add(REAL_KEY_ONLY + method + "#cancel-after:" + load);
        }
        return keys.toArray(new String[0]);
    }
}
