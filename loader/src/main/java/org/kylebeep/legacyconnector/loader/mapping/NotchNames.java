package org.kylebeep.legacyconnector.loader.mapping;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Minecraft 1.6.4's (and 1.5.2's, same layout) obfuscated (notch) names to SRG names. Most 1.6.4 mods were reobfuscated to SRG ids ({@code func_71857_b}), but the coremod-era ones
 * (CodeChickenCore, NEI, ChickenChunks, Ender Storage, ...) reference the game by its notch names ({@code aqz.a(Lym;)V}). The table is
 * {@code legacy/1.6.4/notch.txt}, written by {@code tools/extract_legacy_signatures.py 1.6.4} from the client jar and the MCP joined.srg:
 * <pre>
 * C notchClass mcpClass notchSuper notchInterfaces,...
 * F notchOwner notchName srgName [notchDescriptor]
 * M notchOwner notchName notchDescriptor srgName
 * </pre>
 * A member is looked up on its owner and then up the owner's supertypes, which for a mod's own subclass of a vanilla class
 * come from the {@code locals} the caller supplies.
 */
public final class NotchNames {
    private static final java.util.Map<String, NotchNames> INSTANCES = new HashMap<>();

    private final Map<String, String> classes = new HashMap<>();
    private final Map<String, String[]> supers = new HashMap<>();
    /** MCP class name to notch name, for walking up from a Forge class (not obfuscated) into the vanilla interfaces it extends. */
    private final Map<String, String> byMcp = new HashMap<>();
    private org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData hierarchy;
    private org.kylebeep.legacyconnector.loader.LegacyVersion version;
    private final Map<String, String> fields = new HashMap<>();
    /** SRG field name to its obfuscated descriptor, in the tables that carry it (1.8.9, which has no field list of its own in {@code LegacyFields}). */
    private final Map<String, String> fieldTypes = new HashMap<>();
    private final Map<String, String> methods = new HashMap<>();
    private java.util.Set<String> srgNames;

    /** The 1.6.4 table. */
    public static NotchNames get() {
        return get("1.6.4");
    }

    /** The table of a version with notch-named jars: {@code legacy/<id>/notch.txt} (1.5.2 and 1.6.4). */
    public static synchronized NotchNames get(String versionId) {
        return INSTANCES.computeIfAbsent(versionId, NotchNames::load);
    }

    /** Drops the loaded table (perf.releaseLoaderData). */
    public static synchronized void releaseCaches() {
        INSTANCES.clear();
    }

    private static NotchNames load(String versionId) {
        NotchNames n = new NotchNames();
        String resource = "legacyconnector/legacy/" + versionId + "/notch.txt";
        try (InputStream in = NotchNames.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return n;
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String[] p = line.split(" ");
                if (p.length < 3) continue;
                switch (p[0]) {
                    case "C" -> {
                        n.classes.put(p[1], p[2]);
                        n.byMcp.put(p[2], p[1]);
                        String[] ifaces = p.length > 4 && !p[4].equals("-") ? p[4].split(",") : new String[0];
                        String[] all = new String[1 + ifaces.length];
                        all[0] = p.length > 3 && !p[3].equals("-") ? p[3] : null;
                        System.arraycopy(ifaces, 0, all, 1, ifaces.length);
                        n.supers.put(p[1], all);
                    }
                    case "F" -> {
                        if (p.length >= 4) n.fields.put(p[1] + "." + p[2], p[3]);
                        if (p.length >= 5) n.fieldTypes.put(p[3], p[4]);
                    }
                    case "M" -> {
                        if (p.length >= 5) n.methods.put(p[1] + "." + p[2] + p[3], p[4]);
                    }
                    default -> { }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt " + resource, e);
        }
        for (org.kylebeep.legacyconnector.loader.LegacyVersion v : org.kylebeep.legacyconnector.loader.LegacyVersion.values()) {
            if (v.id().equals(versionId)) {
                n.version = v;
                n.hierarchy = org.kylebeep.legacyconnector.loader.synth.LegacyHierarchyData.forVersion(v);
                if (v.flatNames()) {
                    // the hierarchy data uses packaged names; this table lists the flat net/minecraft/src names (1.4.7): index both
                    for (Map.Entry<String, String> e : new java.util.ArrayList<>(n.byMcp.entrySet())) {
                        String packaged = org.kylebeep.legacyconnector.loader.mapping.ForwardRenames.flat(v, e.getKey());
                        if (!packaged.equals(e.getKey())) n.byMcp.putIfAbsent(packaged, e.getValue());
                    }
                }
            }
        }
        return n;
    }

    private static final Map<String, String> NEI_SCREENS = Map.of(
            "codechicken/nei/recipe/GuiRecipe", "net/minecraft/client/gui/inventory/GuiContainer",
            "codechicken/nei/recipe/GuiCraftingRecipe", "net/minecraft/client/gui/inventory/GuiContainer",
            "codechicken/nei/recipe/GuiUsageRecipe", "net/minecraft/client/gui/inventory/GuiContainer");

    /**
     * Classes older than this table that the layer provides under a name of its own ({@code s} rows of {@code manual-aliases.tsv}): their game superclass. The 1.2.5 stage has given
     * the overrides of a mod's subclass this version's notch names already, and the walk has to get past the class to find them.
     */
    private static final Map<String, String> LAYER_CLASSES = Map.of("net/minecraft/src/EntityDragonBase", "net/minecraft/src/EntityLiving",
            "net/minecraft/src/ItemBlockWithMetadata", "net/minecraft/src/ItemBlock",
            // ModLoader's, named without a package by obfuscated jars
            "EntityRendererProxy", "net/minecraft/client/renderer/EntityRenderer",
            "ModTextureAnimation", "net/minecraft/client/renderer/texturefx/TextureFX", "ModTextureStatic", "net/minecraft/client/renderer/texturefx/TextureFX");

    /** The supertypes of a class this table does not list (a Forge class such as ISidedInventory), in notch names where they have one: from the version's API data. */
    private String[] upFromHierarchy(String owner) {
        if (hierarchy == null || owner.indexOf('/') < 0 && classes.containsKey(owner)) return null;
        var entry = hierarchy.get(owner);
        // Forge 3.x's classes (forge/ISidedInventory) live in net/minecraft/src/forge of the shim; the API data lists the later package
        if (entry == null && owner.startsWith("net/minecraft/src/forge/")) entry = hierarchy.get("net/minecraftforge/common/" + owner.substring("net/minecraft/src/forge/".length()));
        if (entry == null) {
            String layered = byMcp.get(LAYER_CLASSES.getOrDefault(owner, ""));
            if (layered != null) return new String[] {layered};
            // NEI's own screens extend a vanilla one (NEI's coremod made them GuiContainers): the fields a handler reads off them (xSize, width, ...) are the vanilla ones
            String vanilla = NEI_SCREENS.get(owner);
            String notchSuper = vanilla == null ? null : byMcp.get(vanilla);
            return notchSuper == null ? null : new String[] {notchSuper};
        }
        java.util.List<String> all = new java.util.ArrayList<>();
        if (entry.superName() != null) all.add(entry.superName());
        all.addAll(entry.interfaces());
        String[] out = new String[all.size()];
        for (int i = 0; i < out.length; i++) out[i] = byMcp.getOrDefault(all.get(i), all.get(i));
        return out;
    }

    /**
     * The supertypes of an API class that is not a game class (FML's {@code cpw/mods/fml/client/FMLTextureFX}, Forge 3.x's {@code forge/ISidedInventory}), from the version's API data,
     * in notch names where they have one; null when the class is unknown. Used by the 1.2.5 renamer to walk from a Forge class up into the game classes it extends.
     */
    public String[] apiSupertypes(String owner) {
        String[] up = upFromHierarchy(owner);
        if (up == null && owner.startsWith("forge/")) up = upFromHierarchy("net/minecraft/src/" + owner);
        return up;
    }

    private Map<String, String> bySimple;

    /**
     * The packaged name of the game class with this simple name ({@code net/minecraft/client/gui/GuiScreen} for {@code GuiScreen}), null when no class has it or
     * more than one does.
     */
    public synchronized String packagedBySimpleName(String simple) {
        if (bySimple == null) {
            Map<String, String> found = new HashMap<>();
            for (String name : byMcp.keySet()) {
                if (!name.startsWith("net/minecraft/") || name.startsWith("net/minecraft/src/") || name.indexOf('$') >= 0) continue;
                found.merge(name.substring(name.lastIndexOf('/') + 1), name, (a, b) -> "");
            }
            bySimple = found;
        }
        String name = bySimple.get(simple);
        return name == null || name.isEmpty() ? null : name;
    }

    public boolean isEmpty() {
        return classes.isEmpty();
    }

    private java.util.Set<String> implemented, extended;

    /** Whether a notch class is an interface (another class implements it) or not (one extends it, or it extends one itself); null when the table does not tell. */
    public synchronized Boolean isInterface(String notch) {
        if (implemented == null) {
            java.util.Set<String> i = new java.util.HashSet<>(), e = new java.util.HashSet<>();
            for (String[] up : supers.values()) {
                if (up.length > 0 && up[0] != null) e.add(up[0]);
                for (int k = 1; k < up.length; k++) i.add(up[k]);
            }
            extended = e;
            implemented = i;
        }
        String[] own = supers.get(notch);
        if (own == null) return null;
        if (implemented.contains(notch)) return true;
        return extended.contains(notch) || own.length > 0 && own[0] != null && !own[0].equals("java/lang/Object") ? false : null;
    }

    /** The supertypes of a notch class ({@code [superclass or null, interfaces...]}, notch names), or null when the class is unknown. */
    public String[] supertypes(String notch) {
        return supers.get(notch);
    }

    /** The notch class name of an MCP class name (slash form; inner classes follow their outer class), or null. */
    public String notchClass(String mcp) {
        String direct = byMcp.get(mcp);
        if (direct != null) return direct;
        int inner = mcp.lastIndexOf('$');
        if (inner < 0) return null;
        String outer = notchClass(mcp.substring(0, inner));
        return outer == null ? null : outer + mcp.substring(inner);
    }

    /** Does a game member of this version have this SRG name ({@code func_71857_b}, {@code field_70170_p})? */
    public synchronized boolean hasSrgName(String name) {
        if (srgNames == null) {
            srgNames = new java.util.HashSet<>(fields.values());
            srgNames.addAll(methods.values());
        }
        return srgNames.contains(name);
    }

    /** The MCP class name of a notch class name (no package), or null. */
    public String mcpClass(String notch) {
        return classes.get(notch);
    }

    /** The SRG method name of {@code owner.name desc} (notch owner and descriptor), or null. */
    public String method(String owner, String name, String desc, Map<String, String[]> locals) {
        return find(owner, name, desc, methods, locals, 0);
    }

    public String field(String owner, String name, Map<String, String[]> locals) {
        return find(owner, name, "", fields, locals, 0);
    }

    /**
     * The SRG field name of a reference with its descriptor. The obfuscator gave a class and its superclass the same letter for fields of different types ({@code d} is the
     * attribute map of EntityLivingBase and the fire ticks of Entity); the JVM tells them apart by the descriptor, so a hit of another type does not end the walk. When no
     * field on the way has the type (one retyped by a patch), the nearest of that name is the answer, as without a descriptor.
     */
    public String field(String owner, String name, String desc, Map<String, String[]> locals) {
        String typed = desc == null ? null : findTyped(owner, name, desc, locals, 0);
        return typed != null ? typed : field(owner, name, locals);
    }

    /** The SRG field name of a reference by name and type alone, as Forge looked it up: null when no field on the way has both. */
    public String typedField(String owner, String name, String desc, Map<String, String[]> locals) {
        return findTyped(owner, name, desc, locals, 0);
    }

    private String findTyped(String owner, String name, String desc, Map<String, String[]> locals, int depth) {
        if (owner == null || depth > 24) return null;
        if (owner.indexOf('/') > 0) {
            String notch = notchClass(owner);
            if (notch != null) owner = notch;
        }
        String hit = fields.get(owner + "." + name);
        if (hit != null && sameType(hit, desc)) return hit;
        String[] up = supers.get(owner);
        if (up == null && locals != null) up = locals.get(owner);
        if (up == null) up = upFromHierarchy(owner);
        if (up == null) return null;
        for (String s : up) {
            String r = findTyped(s, name, desc, locals, depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    /** Whether the field with this SRG name has the type of the (obfuscated) descriptor; true when its type is not known. */
    private boolean sameType(String srg, String desc) {
        String listed = fieldTypes.get(srg);
        if (listed != null) return listed.equals(desc);
        var known = version == null ? null : org.kylebeep.legacyconnector.loader.synth.LegacyFields.bySrg(version, srg);
        if (known == null) return true;
        StringBuilder readable = new StringBuilder();
        for (int i = 0; i < desc.length(); i++) {
            char ch = desc.charAt(i);
            readable.append(ch);
            if (ch != 'L') continue;
            int end = desc.indexOf(';', i);
            String type = desc.substring(i + 1, end);
            readable.append(classes.getOrDefault(type, type)).append(';');
            i = end;
        }
        return readable.toString().equals(known.desc());
    }

    private String find(String owner, String name, String desc, Map<String, String> table, Map<String, String[]> locals, int depth) {
        if (owner == null || depth > 24) return null;
        // a game class named by its MCP name (the superclass another mod's jar, built against MCP names, gives its own class): its notch name
        if (owner.indexOf('/') > 0) {
            String notch = notchClass(owner);
            if (notch != null) owner = notch;
        }
        String hit = table.get(owner + "." + name + desc);
        if (hit != null) return hit;
        String[] up = supers.get(owner);
        if (up == null && locals != null) up = locals.get(owner);
        if (up == null) up = upFromHierarchy(owner);
        if (up == null) return null;
        for (String s : up) {
            String r = find(s, name, desc, table, locals, depth + 1);
            if (r != null) return r;
        }
        return null;
    }
}
