package org.kylepitcock.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Patchouli books of a 1.18.2 / 1.19.2 / 1.20.1 jar in the layout Patchouli 1.20+ (the one installed next to NeoForge 1.21.1) loads. Patchouli 1.20 kept
 * {@code data/<ns>/patchouli_books/<book>/book.json} as the server-side declaration, but reads a book's contents (categories, entries, templates per
 * language) only from the client resources {@code assets/<ns>/patchouli_books/<book>/<lang>/<folder>/<id>.json}, and {@code Book}'s constructor throws
 * for the two older forms (the book, and with it every other book, then fails to load):
 * <ul>
 *   <li>{@code "use_resource_pack": false} (or absent): the contents lived in {@code data/}. The flag is set and the contents move to {@code assets/} under
 *   the same path; a file the jar already has in {@code assets/} wins.</li>
 *   <li>{@code "extend": "<target book>"}: an extension book added its categories and entries to another mod's book. Patchouli 1.20 wants the extra
 *   content shipped as resources of the target book. The extension's book.json is dropped and its contents move to
 *   {@code assets/<target ns>/patchouli_books/<target book>/<lang>/<folder>/<extension ns>/<id>.json}: the extension namespace as a sub folder keeps
 *   its ids apart from the target book's own (the same relative id in both would otherwise replace the target's file). Ids change from
 *   {@code <ext ns>:<id>} to {@code <target ns>:<ext ns>/<id>}, so the references inside the moved files are rewritten: {@code category},
 *   {@code parent}, {@code entry}, {@code entries} (categories and entries of the extension, namespaced or bare), template references in
 *   {@code type} / {@code name} (namespaced), and {@code $(l:<ext ns>:<id>)} links in text. The extension's own book.json settings (macros, ...)
 *   are lost; the target book's apply.</li>
 * </ul>
 * Every rule is about Patchouli's format, never about one mod. A 1.20.1 jar would already ship the new layout (Patchouli 1.20.1 rejected the old one as
 * well), so running this for 1.20.1 jars too only rescues jars that never loaded their books.
 */
public final class PatchouliBooks1201 {
    private PatchouliBooks1201() {
    }

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Pattern BOOK_JSON = Pattern.compile("data/([a-z0-9_.-]+)/patchouli_books/([a-z0-9_.-]+)/book\\.json");
    /** {@code <lang>/<folder>/<id>.json} below a book folder (the pattern of Patchouli's {@code BookContentResourceListenerLoader}). */
    private static final Pattern CONTENT = Pattern.compile("([a-z0-9_.-]+)/(categories|entries|templates)/([a-z0-9/._-]+)\\.json");
    private static final Set<String> ID_KEYS = Set.of("category", "parent", "entry", "entries");
    private static final Set<String> TEMPLATE_KEYS = Set.of("type", "name");

    /** The entries with every legacy-form Patchouli book translated (see the class comment); entries of no such book are kept as they are, in order. */
    public static Map<String, byte[]> apply(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, JsonObject> books = new LinkedHashMap<>();
        for (var e : entries.entrySet()) {
            if (!BOOK_JSON.matcher(e.getKey()).matches()) continue;
            JsonObject book = parse(e.getValue());
            if (book != null) books.put(e.getKey(), book);
        }
        if (books.isEmpty()) return entries;
        Map<String, byte[]> out = new LinkedHashMap<>(entries);
        for (var b : books.entrySet()) {
            Matcher m = BOOK_JSON.matcher(b.getKey());
            if (!m.matches()) continue;
            String ns = m.group(1), name = m.group(2);
            JsonObject book = b.getValue();
            if (book.has("extend")) {
                extension(out, b.getKey(), ns, name, book, stats);
            } else {
                resourcePack(out, b.getKey(), ns, name, book, stats);
            }
        }
        return out;
    }

    /**
     * The other way, for a Patchouli that reads a book's contents only from the mod's {@code data/} (Patchouli 1.16: {@code BookContents.findFiles}
     * walks {@code data/<ns>/patchouli_books/<book>/<lang>/...} in the jar and has no resource-pack mode): a book of a newer jar that keeps its
     * contents in {@code assets/} ({@code "use_resource_pack": true}) gets a copy of them in {@code data/} (a data file of the same path wins) and the
     * flag cleared. The assets copies stay (other readers). Extension books ({@code "extend"}) are left alone.
     */
    public static Map<String, byte[]> toDataLayout(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, byte[]> out = null;
        for (var e : entries.entrySet()) {
            Matcher m = BOOK_JSON.matcher(e.getKey());
            if (!m.matches()) continue;
            JsonObject book = parse(e.getValue());
            if (book == null || book.has("extend")) continue;
            JsonElement flag = book.get("use_resource_pack");
            if (flag == null || !flag.isJsonPrimitive() || !flag.getAsJsonPrimitive().isBoolean() || !flag.getAsBoolean()) continue;
            if (out == null) out = new LinkedHashMap<>(entries);
            String ns = m.group(1), name = m.group(2);
            String assetPrefix = "assets/" + ns + "/patchouli_books/" + name + "/";
            String dataPrefix = "data/" + ns + "/patchouli_books/" + name + "/";
            int copied = 0;
            for (String path : new ArrayList<>(out.keySet())) {
                if (!path.startsWith(assetPrefix) || path.endsWith("/")) continue;
                if (!CONTENT.matcher(path.substring(assetPrefix.length())).matches()) continue;
                if (out.putIfAbsent(dataPrefix + path.substring(assetPrefix.length()), out.get(path)) == null) copied++;
            }
            book.remove("use_resource_pack");
            out.put(e.getKey(), GSON.toJson(book).getBytes(StandardCharsets.UTF_8));
            stats.add("patchouli_contents_to_data");
            if (copied == 0) stats.add("patchouli_contents_none_in_assets");
        }
        return out == null ? entries : out;
    }

    /** {@code use_resource_pack} set, the contents of {@code data/} moved to {@code assets/} (an assets file of the same path wins). */
    private static void resourcePack(Map<String, byte[]> out, String bookPath, String ns, String name, JsonObject book, DataConverter1201.Stats stats) {
        JsonElement flag = book.get("use_resource_pack");
        boolean set = flag != null && flag.isJsonPrimitive() && flag.getAsJsonPrimitive().isBoolean() && flag.getAsBoolean();
        if (!set) {
            book.addProperty("use_resource_pack", true);
            out.put(bookPath, GSON.toJson(book).getBytes(StandardCharsets.UTF_8));
            stats.add("patchouli_use_resource_pack");
        }
        String dataPrefix = "data/" + ns + "/patchouli_books/" + name + "/";
        String assetPrefix = "assets/" + ns + "/patchouli_books/" + name + "/";
        int moved = 0;
        for (String path : new ArrayList<>(out.keySet())) {
            if (!path.startsWith(dataPrefix) || path.equals(bookPath) || path.endsWith("/")) continue;
            byte[] data = out.remove(path);
            out.putIfAbsent(assetPrefix + path.substring(dataPrefix.length()), data);
            moved++;
        }
        if (moved > 0) stats.add("patchouli_contents_to_assets");
    }

    /** An extension book: its contents become resources of the target book, its book.json is dropped. */
    private static void extension(Map<String, byte[]> out, String bookPath, String ns, String name, JsonObject book, DataConverter1201.Stats stats) {
        out.remove(bookPath);
        JsonElement ext = book.get("extend");
        String target = ext.isJsonPrimitive() ? ext.getAsString().trim() : "";
        int colon = target.indexOf(':');
        String tns = colon < 0 ? "minecraft" : target.substring(0, colon);
        String tname = colon < 0 ? target : target.substring(colon + 1);
        if (!tns.matches("[a-z0-9_.-]+") || !tname.matches("[a-z0-9_.-]+")) {
            // no book it could join: only the book.json goes (Patchouli would throw on it), the contents stay unread
            stats.add("patchouli_extension_dropped");
            return;
        }
        String[] prefixes = {"assets/" + ns + "/patchouli_books/" + name + "/", "data/" + ns + "/patchouli_books/" + name + "/"};
        String targetPrefix = "assets/" + tns + "/patchouli_books/" + tname + "/";
        // the extension's ids (per kind), first pass
        Set<String> ids = new HashSet<>();
        Set<String> templates = new HashSet<>();
        Map<String, String> moves = new LinkedHashMap<>();
        for (String prefix : prefixes) {
            for (String path : out.keySet()) {
                if (!path.startsWith(prefix) || path.endsWith("/") || path.endsWith("/book.json") && path.indexOf('/', prefix.length()) < 0) continue;
                String rest = path.substring(prefix.length());
                Matcher c = CONTENT.matcher(rest);
                String newRest;
                if (c.matches()) {
                    (c.group(2).equals("templates") ? templates : ids).add(c.group(3));
                    newRest = c.group(1) + "/" + c.group(2) + "/" + ns + "/" + c.group(3) + ".json";
                } else {
                    newRest = rest;
                }
                moves.putIfAbsent(path, targetPrefix + newRest);
            }
        }
        for (var mv : moves.entrySet()) {
            byte[] data = out.remove(mv.getKey());
            if (mv.getKey().endsWith(".json")) data = rewrite(data, ns, tns, ids, templates);
            out.putIfAbsent(mv.getValue(), data);   // the assets copy was listed first, so it wins over a data copy of the same file
        }
        stats.add("patchouli_extension_merged");
    }

    /** The references of a moved file to the extension's own categories, entries and templates, rewritten to their new ids. */
    static byte[] rewrite(byte[] data, String ns, String tns, Set<String> ids, Set<String> templates) {
        JsonObject root = parse(data);
        if (root == null) return data;
        return rewrite(root, null, ns, tns, ids, templates) ? GSON.toJson(root).getBytes(StandardCharsets.UTF_8) : data;
    }

    private static boolean rewrite(JsonElement e, String key, String ns, String tns, Set<String> ids, Set<String> templates) {
        boolean changed = false;
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : new ArrayList<>(o.keySet())) {
                JsonElement v = o.get(k);
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    String s = v.getAsString();
                    String r = reference(s, k, ns, tns, ids, templates);
                    if (!r.equals(s)) {
                        o.add(k, new JsonPrimitive(r));
                        changed = true;
                    }
                } else {
                    changed |= rewrite(v, k, ns, tns, ids, templates);
                }
            }
        } else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonElement v = a.get(i);
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    String s = v.getAsString();
                    String r = reference(s, key, ns, tns, ids, templates);
                    if (!r.equals(s)) {
                        a.set(i, new JsonPrimitive(r));
                        changed = true;
                    }
                } else {
                    changed |= rewrite(v, key, ns, tns, ids, templates);
                }
            }
        }
        return changed;
    }

    private static String reference(String s, String key, String ns, String tns, Set<String> ids, Set<String> templates) {
        String nsPrefix = ns + ":";
        if (key != null && ID_KEYS.contains(key)) {
            int hash = s.indexOf('#');
            String id = hash < 0 ? s : s.substring(0, hash);
            String anchor = hash < 0 ? "" : s.substring(hash);
            if (id.startsWith(nsPrefix) && ids.contains(id.substring(nsPrefix.length()))) return tns + ":" + ns + "/" + id.substring(nsPrefix.length()) + anchor;
            if (id.indexOf(':') < 0 && ids.contains(id)) return tns + ":" + ns + "/" + id + anchor;
            return s;
        }
        if (key != null && TEMPLATE_KEYS.contains(key)) {
            if (s.startsWith(nsPrefix) && templates.contains(s.substring(nsPrefix.length()))) return tns + ":" + ns + "/" + s.substring(nsPrefix.length());
            return s;
        }
        if (!s.contains("$(l:" + nsPrefix)) return s;
        // links in text: $(l:<ns>:<id>) and $(l:<ns>:<id>#anchor)
        Matcher l = Pattern.compile("\\$\\(l:" + Pattern.quote(nsPrefix) + "([a-z0-9/._-]+)").matcher(s);
        StringBuilder sb = new StringBuilder();
        while (l.find()) {
            String id = l.group(1);
            l.appendReplacement(sb, Matcher.quoteReplacement(ids.contains(id) ? "$(l:" + tns + ":" + ns + "/" + id : l.group()));
        }
        l.appendTail(sb);
        return sb.toString();
    }

    private static JsonObject parse(byte[] data) {
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("﻿")) text = text.substring(1);
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setLenient(true);
            JsonElement root = JsonParser.parseReader(reader);
            return root != null && root.isJsonObject() ? root.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
