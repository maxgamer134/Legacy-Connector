import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

/**
 * Offline: which hooks of a 1.12.2 hook list a site of the layer would bind (not only list). For every site (CoremodSites.SITES, after the 1.12.2
 * classes and -DextraSites classes initialised), the hooks it lists are checked against its offered types and result type the way CoremodSites.bind
 * does, with the hook's legacy parameter types mapped to the 1.12.2 shim classes (a mod's own type binds only to an offered Object). Keys asked by
 * 1.12.2 sites are also recorded (a site lists a hook once even when it asks for it under several keys).
 * -Dlegacyconnector.coremodHooks=<list> ; args: list out
 */
public final class Coverage1710 {
    static final Map<String, Integer> ASKED = new HashMap<>(); // key -> index of the site being built
    static List<?> SITES;

    static final class Rec<K, V> extends HashMap<K, V> {
        Rec(Map<K, V> m, boolean exact) { super(m); this.exact = exact; }
        final boolean exact;
        @Override public V getOrDefault(Object k, V d) { ASKED.putIfAbsent((exact ? "=" : "") + k, SITES.size()); return super.getOrDefault(k, d); }
        @Override public V get(Object k) { ASKED.putIfAbsent((exact ? "=" : "") + k, SITES.size()); return super.get(k); }
    }

    static ClassLoader CL;

    static Class<?> type(String d) {
        switch (d) {
            case "Z": return boolean.class; case "I": return int.class; case "F": return float.class; case "D": return double.class;
            case "J": return long.class; case "B": return byte.class; case "S": return short.class; case "C": return char.class; case "V": return void.class;
        }
        if (d.startsWith("[")) {
            Class<?> c = type(d.substring(1));
            return c == null ? null : java.lang.reflect.Array.newInstance(c, 0).getClass();
        }
        String n = d.substring(1, d.length() - 1).replace('/', '.');
        if (n.startsWith("net.minecraft.") || n.startsWith("net.minecraftforge.")) n = "legacyconnector.v1_7_10." + n;
        else if (!n.startsWith("java.") && !n.startsWith("com.mojang.") && !n.startsWith("com.google.")) return null; // a mod's own type
        try { return Class.forName(n, false, CL); } catch (Throwable t) { return null; }
    }

    static List<String> params(String desc) {
        List<String> out = new ArrayList<>();
        int i = 1;
        while (desc.charAt(i) != ')') {
            int s = i;
            while (desc.charAt(i) == '[') i++;
            if (desc.charAt(i) == 'L') i = desc.indexOf(';', i);
            i++;
            out.add(desc.substring(s, i));
        }
        return out;
    }

    static boolean binds(String desc, Class<?>[] offered, Class<?> result, String constant, boolean plain) {
        if (!plain && Set.of("(ZZ)Z", "(II)I", "(FF)F", "(DD)D", "(JJ)J").contains(desc)) return false; // a value joiner
        String ret = desc.substring(desc.indexOf(')') + 1);
        if (result != null) {
            Class<?> r = type(ret);
            if (result == Object.class) { if (ret.length() == 1) return false; } // any reference type (a mod's own type too)
            else if (r != result) return false;
        }
        boolean[] taken = new boolean[offered.length];
        for (String p : params(desc)) {
            Class<?> t = type(p);
            int pick = -1;
            for (int o = 0; o < offered.length && pick < 0; o++) if (!taken[o] && t != null && t.isAssignableFrom(offered[o])) pick = o;
            for (int o = 0; o < offered.length && pick < 0; o++) {
                if (taken[o]) continue;
                if (t == null ? offered[o] == Object.class : !t.isPrimitive() && offered[o].isAssignableFrom(t)) pick = o;
            }
            if (pick < 0 && constant != null && (t == null || t.isEnum())) continue;
            if (pick < 0) return false;
            taken[pick] = true;
        }
        return true;
    }

    static Object get(Object o, String f) throws Exception {
        Field x = o.getClass().getDeclaredField(f);
        x.setAccessible(true);
        return x.get(o);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) throws Exception {
        CL = Coverage1710.class.getClassLoader();
        Class<?> cs = Class.forName("org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites", true, CL);
        Field sf = cs.getDeclaredField("SITES");
        sf.setAccessible(true);
        SITES = (List<?>) sf.get(null);
        Field uf = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
        for (String name : new String[] {"LISTED", "EXACT"}) {
            Field f = cs.getDeclaredField(name);
            f.setAccessible(true);
            Map m = (Map) f.get(null);
            u.putObject(u.staticFieldBase(f), u.staticFieldOffset(f), new Rec(m, name.equals("EXACT")));
        }
        int firstRecorded = SITES.size();
        List<String> classes = new ArrayList<>(List.of("org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld",
                "org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites$Client", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesServer", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesSprite", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient", "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld$Client"));
        for (String extra : System.getProperty("extraSites", "").split(",")) if (!extra.isBlank()) classes.add(extra);
        for (String n : classes) {
            try { Class.forName(n, true, CL); } catch (Throwable e) { System.err.println("init " + n + ": " + e); e.printStackTrace(); }
        }
        // hooks each site binds: "siteIndex|owner.name.desc"
        Set<String> boundBySite = new HashSet<>();
        Map<String, Set<Integer>> sitesOfKeyHook = new HashMap<>(); // strippedKey|hook -> sites that list it
        for (int i = 0; i < SITES.size(); i++) {
            Object s = SITES.get(i);
            Class<?>[] offered = (Class<?>[]) get(s, "offered");
            Class<?> result = (Class<?>) get(s, "result");
            String constant = (String) get(s, "constant");
            boolean plain = (Boolean) get(s, "plain");
            for (Object l : (List<?>) get(s, "listed")) {
                String owner = (String) get(l, "owner"), name = (String) get(l, "name"), desc = (String) get(l, "desc"), key = (String) get(l, "site");
                String hook = owner + "." + name + desc;
                if (binds(desc, offered, result, constant, plain)) boundBySite.add(i + "|" + hook);
                sitesOfKeyHook.computeIfAbsent(key + "|" + hook, k -> new HashSet<>()).add(i);
            }
        }
        Class<?> w = Class.forName("org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld", true, CL);
        Method nat = w.getMethod("handledNatively", String.class);
        StringBuilder out = new StringBuilder();
        int site = 0, nat0 = 0, none = 0, listedOnly = 0;
        for (String line : Files.readAllLines(Path.of(args[0]))) {
            String[] p = line.split("\t");
            if (p.length < 4) continue;
            String k = p[0].replaceFirst("@\\d+$", "");
            String hook = p[1] + "." + p[2] + p[3];
            Set<Integer> sites = new HashSet<>(sitesOfKeyHook.getOrDefault(k + "|" + hook, Set.of()));
            Integer a = ASKED.get(k), e = ASKED.get("=" + p[0]);
            if (a != null && a >= firstRecorded) sites.add(a);
            if (e != null && e >= firstRecorded) sites.add(e);
            boolean bound = false;
            for (int i : sites) if (boundBySite.contains(i + "|" + hook)) bound = true;
            // a site asked for the key under which this hook was dropped as a repeat of the same hook: bound if it binds the hook at all
            if (!bound) for (int i : sites) {
                Object s = SITES.get(i);
                if (binds(p[3], (Class<?>[]) get(s, "offered"), (Class<?>) get(s, "result"), (String) get(s, "constant"), (Boolean) get(s, "plain"))) bound = true;
            }
            String state;
            if (bound) { state = "SITE"; site++; }
            else if ((Boolean) nat.invoke(null, k)) { state = "NATIVE"; nat0++; }
            else if (!sites.isEmpty()) { state = "UNBOUND"; listedOnly++; }
            else { state = "NONE"; none++; }
            out.append(state).append('\t').append(line).append('\n');
        }
        Files.writeString(Path.of(args[1]), out);
        System.out.println("hooks: site " + site + " native " + nat0 + " listed-but-unbound " + listedOnly + " none " + none);
        System.exit(0);
    }
}
