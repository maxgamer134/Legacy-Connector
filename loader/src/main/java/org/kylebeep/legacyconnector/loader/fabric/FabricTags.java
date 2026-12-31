package org.kylebeep.legacyconnector.loader.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.resource.DataConverter1201;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Fabric's common tags changed their names between 1.20.1 and 1.21.1 ({@code c:iron_ingots} is {@code c:ingots/iron}): the tag files of a jar, the references in
 * its data and the keys its code makes all go through {@code c-tag-names.tsv} and, for item and block tags, the names the Forge 1.20.1 lane maps
 * ({@link DataConverter1201#mapTag}). So do Fabric API's own tool tags of 1.16 to 1.18 ({@code fabric:pickaxes}), which vanilla has itself since 1.19.4.
 */
public final class FabricTags {
    private static final String TAGS = "data/c/tags/";
    private static final String HELPER = "org/kylebeep/legacyconnector/fabric/v1_20_1/FabricConventionTags";
    private static final String TAG_KEY = "net/minecraft/tags/TagKey";

    /** Item tags of {@code fabric:} by path. */
    private static final Map<String, String> TOOLS = Map.of("axes", "minecraft:axes", "hoes", "minecraft:hoes", "pickaxes", "minecraft:pickaxes",
            "shovels", "minecraft:shovels", "swords", "minecraft:swords", "shears", "c:tools/shear");
    private static final Pattern TOOL_FILE = Pattern.compile("data/fabric/tags/(items?)/(\\w+)\\.json");
    private static final Pattern VANILLA_TOOL_FILE = Pattern.compile("data/minecraft/tags/items?/(\\w+)\\.json");

    private record Row(String kind, Pattern old, String now) {}

    private static final List<Row> ROWS = new ArrayList<>();
    /** Item tags without a 1.21.1 counterpart, with the items Fabric API 1.20.1 had in them. */
    private static final Map<String, List<String>> KEPT = new LinkedHashMap<>();

    static {
        try (InputStream in = FabricTags.class.getClassLoader().getResourceAsStream("legacyconnector/fabric/c-tag-names.tsv")) {
            if (in == null) throw new IllegalStateException("c-tag-names.tsv is missing");
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] p = l.split("\t");
                if (p[0].equals("keep")) KEPT.put(p[1], List.of(p[2].split(",")));
                else ROWS.add(new Row(p[0], Pattern.compile(p[1]), p[2]));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private FabricTags() {}

    /** The kind of the rows for a registry folder or path ({@code items}, {@code block}, {@code worldgen/biome}); null for one whose tags kept their names. */
    private static String kind(String registry) {
        return switch (registry) {
            case "item", "items", "block", "blocks" -> "item";
            case "worldgen/biome" -> "biome";
            case "enchantment" -> "enchantment";
            default -> null;
        };
    }

    private static String path(String kind, String path) {
        if (kind == null) return path;
        for (Row r : ROWS) {
            if (!r.kind.equals(kind)) continue;
            Matcher m = r.old.matcher(path);
            if (m.matches()) return m.replaceFirst(r.now);
        }
        if (!kind.equals("item") || KEPT.containsKey(path)) return path;
        String mapped = DataConverter1201.mapTag("forge:" + path);
        return mapped.startsWith("c:") ? mapped.substring(2) : path;   // a tag NeoForge keeps as its own is none of the common tags
    }

    /**
     * The 1.21.1 id of a tag id; one outside {@code c:} that is no tool tag is returned as it is. The runtime's {@code FabricConventionTags} asks this for
     * the keys mods make.
     */
    public static String map(String registry, String id) {
        if (id.startsWith("fabric:") && "item".equals(kind(registry))) return TOOLS.getOrDefault(id.substring(7), id);
        return id.startsWith("c:") ? "c:" + path(kind(registry), id.substring(2)) : id;
    }

    /** The jar's files with its common tags and the references to them under their 1.21.1 names. */
    static Map<String, byte[]> data(Map<String, byte[]> entries) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        Set<String> kept = new TreeSet<>();
        for (var e : entries.entrySet()) {
            String name = e.getKey();
            if (!name.startsWith("data/") || !name.endsWith(".json")) {
                out.put(name, e.getValue());
                continue;
            }
            String self = null, target = name;
            if (name.startsWith(TAGS)) {
                String rest = name.substring(TAGS.length(), name.length() - 5);
                int cut = rest.startsWith("worldgen/biome/") ? 14 : rest.indexOf('/');
                if (cut > 0) {
                    String to = path(kind(rest.substring(0, cut)), rest.substring(cut + 1));
                    self = "#c:" + to;
                    target = TAGS + rest.substring(0, cut) + "/" + to + ".json";
                }
            }
            Matcher tool = TOOL_FILE.matcher(name), vanilla = VANILLA_TOOL_FILE.matcher(name);
            if (tool.matches() && TOOLS.containsKey(tool.group(2))) {
                String to = TOOLS.get(tool.group(2));
                self = "#" + to;
                target = "data/" + to.replace(":", "/tags/" + tool.group(1) + "/") + ".json";
            } else if (vanilla.matches() && TOOLS.containsKey(vanilla.group(1))) {
                self = "#minecraft:" + vanilla.group(1);   // it can name Fabric's tag, which is itself now
            }
            byte[] value = e.getValue();
            String text = new String(value, StandardCharsets.UTF_8);
            if (self != null || text.contains("c:")) {
                try {
                    JsonElement json = JsonParser.parseString(text);
                    String kind = name.contains("/worldgen/") ? "biome" : name.contains("/tags/enchantment/") ? "enchantment"
                            : name.contains("/tags/fluid") || name.contains("/tags/entity_type") ? null : "item";
                    boolean changed = references(json, kind, kept);
                    if (self != null && json.isJsonObject()) {
                        changed |= dropSelf(json.getAsJsonObject(), self);
                        if (out.containsKey(target)) {
                            merge(json.getAsJsonObject(), out.get(target));
                            changed = true;
                        }
                    }
                    if (changed) value = json.toString().getBytes(StandardCharsets.UTF_8);
                } catch (RuntimeException broken) {
                    // the game reports a file it cannot read
                }
            }
            out.put(target, value);
        }
        for (String tag : kept) {
            JsonObject json = new JsonObject();
            JsonArray values = new JsonArray();
            KEPT.get(tag).forEach(values::add);
            json.addProperty("replace", false);
            json.add("values", values);
            String file = TAGS + (out.containsKey(TAGS + "item/" + tag + ".json") ? "item/" : "items/") + tag + ".json";
            if (out.containsKey(file)) {
                try {
                    merge(json, out.get(file));
                } catch (RuntimeException broken) {
                    continue;
                }
            }
            out.put(file, json.toString().getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static boolean references(JsonElement e, String kind, Set<String> kept) {
        boolean changed = false;
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : new ArrayList<>(o.keySet())) {
                String below = k.startsWith("biome") ? "biome" : k.startsWith("enchantment") ? "enchantment" : k.startsWith("fluid") ? null : kind;
                JsonElement v = o.get(k);
                String now = reference(v, below, k.equals("tag"), kept);
                if (now == null) changed |= references(v, below, kept);
                else if (!now.equals(v.getAsString())) {
                    o.addProperty(k, now);
                    changed = true;
                }
            }
        } else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                String now = reference(a.get(i), kind, false, kept);
                if (now == null) changed |= references(a.get(i), kind, kept);
                else if (!now.equals(a.get(i).getAsString())) {
                    a.set(i, new JsonPrimitive(now));
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** The new spelling of a string that names a common tag, null for anything else. */
    private static String reference(JsonElement v, String kind, boolean tag, Set<String> kept) {
        if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isString()) return null;
        String s = v.getAsString();
        String fabric = s.startsWith("#fabric:") ? s.substring(8) : tag && s.startsWith("fabric:") ? s.substring(7) : null;
        if (fabric != null && "item".equals(kind) && TOOLS.containsKey(fabric)) return (s.startsWith("#") ? "#" : "") + TOOLS.get(fabric);
        String id = s.startsWith("#c:") ? s.substring(3) : tag && s.startsWith("c:") ? s.substring(2) : null;
        if (id == null) return null;
        if ("item".equals(kind) && KEPT.containsKey(id)) kept.add(id);
        return s.substring(0, s.length() - id.length()) + path(kind, id);
    }

    /** Two old tags can be one now ({@code badlands} held {@code #c:mesa}); a tag that names itself does not load. */
    private static boolean dropSelf(JsonObject tag, String self) {
        if (!(tag.get("values") instanceof JsonArray values)) return false;
        boolean changed = false;
        for (var it = values.iterator(); it.hasNext(); ) {
            if (!self.equals(id(it.next()))) continue;
            it.remove();
            changed = true;
        }
        return changed;
    }

    private static String id(JsonElement value) {
        if (value.isJsonObject()) value = value.getAsJsonObject().get("id");
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private static void merge(JsonObject into, byte[] other) {
        JsonObject o = JsonParser.parseString(new String(other, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!(o.get("values") instanceof JsonArray more)) return;
        if (!(into.get("values") instanceof JsonArray)) into.add("values", new JsonArray());
        JsonArray values = into.getAsJsonArray("values");
        for (JsonElement v : more) if (!values.contains(v)) values.add(v);
    }

    /** {@code TagKey.create} in a class (Mojang names) goes to the runtime helper that maps the id. */
    static byte[] keys(byte[] data) {
        if (!new String(data, StandardCharsets.ISO_8859_1).contains(TAG_KEY)) return data;
        boolean[] changed = {false};
        ClassReader reader = new ClassReader(data);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String method, String d, boolean itf) {
                        boolean create = op == Opcodes.INVOKESTATIC && create(owner, method, d);
                        changed[0] |= create;
                        super.visitMethodInsn(op, create ? HELPER : owner, method, d, itf);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String n, String d, Handle bsm, Object... args) {
                        Object[] now = args.clone();
                        for (int i = 0; i < now.length; i++) {
                            if (!(now[i] instanceof Handle h) || h.getTag() != Opcodes.H_INVOKESTATIC || !create(h.getOwner(), h.getName(), h.getDesc())) continue;
                            now[i] = new Handle(h.getTag(), HELPER, h.getName(), h.getDesc(), false);
                            changed[0] = true;
                        }
                        super.visitInvokeDynamicInsn(n, d, bsm, now);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : data;
    }

    private static boolean create(String owner, String name, String desc) {
        return owner.equals(TAG_KEY) && name.equals("create")
                && desc.equals("(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/tags/TagKey;");
    }
}
