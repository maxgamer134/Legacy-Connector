import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*; import java.util.regex.*;
import org.kylebeep.legacyconnector.core.glsl.*; import org.lwjgl.glfw.GLFW; import org.lwjgl.opengl.*;
/** Compiles and links every program of programs.tsv as the layer hands it to the driver, and untouched originals in an old-style context. Args: out file. */
public class Shaders {
    static final Map<String, String> INC = new HashMap<>(); static final Map<String, String> DONE = new HashMap<>();
    static String un(String b) { return b.equals("-") ? null : new String(Base64.getDecoder().decode(b), StandardCharsets.UTF_8); }
    static final Pattern IMPORT = Pattern.compile("(?m)^[ \\t]*#(?:line [0-9 ]+\\n)?moj_import[ \\t]*([<\"])([^>\"]+)[>\"].*$");
    /** moj_import lines filled in, each file once, without its #version line. */
    static String inline(String mod, String s, Set<String> seen) {
        if (s == null) return null;
        Matcher m = IMPORT.matcher(s); StringBuilder o = new StringBuilder();
        while (m.find()) { String n = m.group(2); if (!n.contains(":")) n = "minecraft:" + n; String r = "";
            if (seen.add(n)) { r = INC.get(mod + "|" + n); if (r == null) r = INC.get("*|" + n); if (r == null) r = "#error import " + n + " is not in the jar"; else r = inline(mod, r.replaceAll("(?m)^\\s*#version.*$", ""), seen); }
            m.appendReplacement(o, Matcher.quoteReplacement(r)); }
        m.appendTail(o); return o.toString(); }
    static String log(String s) { s = s == null ? "" : s.replace("\u0000", "").strip(); return s.length() > 1500 ? s.substring(0, 1500) + " ..." : s.replaceAll("[\\t\\r]", " ").replaceAll("\\n+", " / "); }
    /** ok/refused and the log of: vertex, fragment, link. */
    static String drive(String v, String f) {
        String k = (v == null ? "" : v) + "\u0001" + (f == null ? "" : f); String was = DONE.get(k); if (was != null) return was;
        int p = GL20.glCreateProgram(); StringBuilder o = new StringBuilder(); boolean ok = true; int[] ids = new int[2];
        for (int i = 0; i < 2; i++) { String s = i == 0 ? v : f; if (s == null) { o.append("none\t\t"); continue; }
            int id = ids[i] = GL20.glCreateShader(i == 0 ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER); GL20.glShaderSource(id, s); GL20.glCompileShader(id);
            boolean c = GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) != 0; ok &= c; o.append(c ? "ok" : "REFUSED").append('\t').append(log(GL20.glGetShaderInfoLog(id))).append('\t'); GL20.glAttachShader(p, id); }
        if (!ok) o.append("-\t"); else { GL20.glLinkProgram(p); o.append(GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) != 0 ? "ok" : "REFUSED").append('\t').append(log(GL20.glGetProgramInfoLog(p))); }
        for (int id : ids) if (id != 0) GL20.glDeleteShader(id); GL20.glDeleteProgram(p); while (GL11.glGetError() != 0) { }
        DONE.put(k, o.toString()); return o.toString(); }
    static long window(boolean core) {
        GLFW.glfwDefaultWindowHints(); GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0); GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, 0);
        if (core) { GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3); GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2); GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE); GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, 1); }
        long w = GLFW.glfwCreateWindow(64, 64, "shaders", 0, 0); if (w == 0) throw new RuntimeException("no window"); GLFW.glfwMakeContextCurrent(w); GL.createCapabilities(); DONE.clear();
        System.out.println((core ? "core 3.2: " : "old style: ") + GL11.glGetString(0x1F00) + " | " + GL11.glGetString(0x1F01) + " | " + GL11.glGetString(0x1F02) + " | GLSL " + GL11.glGetString(0x8B8C)); return w; }
    record Row(String mode, String ver, String mod, String name, String v, String f) {}
    public static void main(String[] a) throws Exception {
        List<Row> rows = new ArrayList<>(); List<Row> orig = new ArrayList<>(); StringBuilder out = new StringBuilder(); List<String[]> lines = new ArrayList<>();
        for (String l : Files.readAllLines(Path.of("programs.tsv"))) { String[] c = l.split("\t", -1); if (c[0].equals("inc")) INC.putIfAbsent(c[1] + "|" + c[2], un(c[3])); else lines.add(c); }
        for (String[] c : lines) {
            if (c[0].equals("miss")) { out.append(String.join("\t", "not put together", c[1], c[2], c[3], c[4])).append('\n'); continue; }
            String v = un(c[4]), f = un(c[5]), tv = v, tf = f;
            try {
                if (c[0].equals("link")) { GlslTranslator.Linked l = GlslTranslator.link(v, f); tv = l.vertex(); tf = GlslTranslator.withAlphaTest(l.fragment()); }
                else { if (c[0].equals("json") && c[1].equals("1.20.1")) { v = org.kylebeep.legacyconnector.loader.resource.DataConverter1201.shader(v); f = org.kylebeep.legacyconnector.loader.resource.DataConverter1201.shader(f); tv = v; tf = f; } if (v != null) tv = LegacyShaderSources.translate(true, c[3], v); if (f != null) { tf = LegacyShaderSources.translate(false, c[3], f); if (c[0].equals("raw") && c[1].equals("1.16.5") && !tf.equals(f)) tf = GlslTranslator.withRawAlphaTest(tf); } }
            } catch (RuntimeException e) { out.append(String.join("\t", "layer", c[1], c[2], c[3], c[0], "NOT TRANSLATED: " + log(e.toString()))).append('\n'); orig.add(new Row(c[0], c[1], c[2], c[3], v, f)); continue; }
            boolean changed = !Objects.equals(v, tv) || !Objects.equals(f, tf);
            rows.add(new Row(c[0] + (changed ? "" : " as it is"), c[1], c[2], c[3], inline(c[2], tv, new HashSet<>()), inline(c[2], tf, new HashSet<>())));
            orig.add(new Row(c[0], c[1], c[2], c[3], inline(c[2], v, new HashSet<>()), inline(c[2], f, new HashSet<>()))); }
        // the fixed-function programs of every attribute set, and the game's core shaders with the exponential fog
        String[] n = {"Color", "UV0", "UV1", "UV2", "Normal"}; Path core = Path.of("../../src/main/resources/assets/legacyconnector/shaders/core");
        INC.putIfAbsent("x|", ""); INC.put("fog|minecraft:fog.glsl", ExpFogSource.transform(INC.get("*|minecraft:fog.glsl"), ExpFogSource.GAME));
        for (int multi = 0; multi < 2; multi++) for (int mask = 0; mask < 32; mask++) { List<String> at = new ArrayList<>(List.of("Position")); for (int i = 0; i < 5; i++) if ((mask & 1 << i) != 0) at.add(n[i]);
            var s = FixedFunctionSource.Attributes.of(at, multi == 1, multi == 1); if (multi == 1 && !s.multi()) continue;
            rows.add(new Row("fixed function", "layer", "legacyconnector", "fixed function " + s.signature(), inline("fog", FixedFunctionSource.vertex(s), new HashSet<>()), inline("fog", Files.readString(core.resolve(s.multi() ? "legacy_ff_multi.fsh" : "legacy_ff.fsh")), new HashSet<>()))); }
        for (String[] c : lines) if (c[1].equals("game") && c[0].equals("json")) rows.add(new Row("game with exponential fog", "layer", "legacyconnector", c[3], inline("fog", un(c[4]), new HashSet<>()), inline("fog", un(c[5]), new HashSet<>())));
        if (!GLFW.glfwInit()) throw new RuntimeException("glfw");
        try (var w = Files.newBufferedWriter(Path.of(a[0])); var at = Files.newBufferedWriter(Path.of(a[0] + ".at"))) {
            w.write(out.toString());
            for (int pass = 0; pass < 2; pass++) { long win = window(pass == 0);
                for (Row r : pass == 0 ? rows : orig) { at.write(pass + " " + r.ver + " " + r.mod + " " + r.name + "\n"); at.flush(); // the last line names the program a dying driver had
                    w.write(String.join("\t", pass == 0 ? "layer" : "original", r.ver, r.mod, r.name, r.mode, drive(r.v, r.f)) + "\n"); w.flush(); }
                GLFW.glfwDestroyWindow(win); } }
        GLFW.glfwTerminate(); System.out.println(rows.size() + " programs as the layer hands them over, " + orig.size() + " originals"); } }
