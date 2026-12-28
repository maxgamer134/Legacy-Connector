package org.kylebeep.legacyconnector.v1_12_2.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.Reader;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides whether a legacy post-processing chain can run on the modern renderer. The modern game compiles GLSL for the core profile
 * ({@code #version 150}); the programs of 1.12 mods are mostly {@code #version 120} ({@code varying}, {@code gl_FragColor}) and either fail
 * to link or, worse, run with unset uniforms and tint the whole screen. With {@code render.legacyShaders} their sources are translated to
 * GLSL 1.50 as the game compiles them, so the chain runs; with it off such a chain is ignored (once-only log line) instead.
 */
public final class PostShaders1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Shaders");
    private static final Map<String, Boolean> CACHE = new ConcurrentHashMap<>();

    private PostShaders1122() {}

    /** A resource reload: the packs' shader chains and programs may be others now. */
    public static void clear() {
        CACHE.clear();
    }

    /** Whether the chain (a {@code shaders/post/*.json} location) can run: false when it uses a mod program written for an old GLSL. */
    public static boolean usable(Identifier chain) {
        if (chain == null) return false;
        return CACHE.computeIfAbsent(chain.toString(), k -> check(chain));
    }

    /**
     * Loads a chain as the game's post effect. The game logs a failed chain with its stack trace and goes on; mods that load their shader every
     * tick would repeat that, so a chain that did not become the current effect is not tried again ({@link #failed}).
     */
    public static void load(Identifier chain) {
        var game = net.minecraft.client.Minecraft.getInstance().gameRenderer;
        game.loadEffect(chain);
        var now = game.currentEffect();
        if (now == null || !now.getName().equals(chain.toString())) failed(chain);
    }

    /** A chain the game could not load (a missing program, a compile error): not tried again, so it is not loaded and logged every tick (until the resources are reloaded). */
    public static void failed(Identifier chain) {
        if (chain != null && !Boolean.FALSE.equals(CACHE.put(chain.toString(), Boolean.FALSE)))
            LOG.warn("The post shader {} could not be loaded and is not tried again until the resources are reloaded (the game logged why above)", chain);
    }

    private static boolean check(Identifier chain) {
        if (chain.getNamespace().equals("minecraft")) return true;
        try {
            ResourceManager rm = net.minecraft.client.Minecraft.getInstance().getResourceManager();
            var res = rm.getResource(chain);
            if (res.isEmpty()) return true;
            JsonObject root;
            try (Reader r = new BufferedReader(res.get().openAsReader())) {
                root = JsonParser.parseReader(r).getAsJsonObject();
            }
            if (!root.has("passes")) return true;
            for (JsonElement p : root.getAsJsonArray("passes")) {
                String name = p.getAsJsonObject().get("name").getAsString();
                Identifier prog = Identifier.parse(name);
                if (prog.getNamespace().equals("minecraft")) continue;
                String why = oldProgram(rm, prog);
                if (why != null) {
                    LOG.warn("The post shader {} is ignored: its program {} {} (the modern renderer needs GLSL 150)", chain, prog, why);
                    return false;
                }
            }
        } catch (Exception | LinkageError e) {
            LOG.debug("The post shader {} could not be inspected: {}", chain, e.toString());
        }
        return true;
    }

    private static String oldProgram(ResourceManager rm, Identifier prog) throws java.io.IOException {
        // the sources are translated to GLSL 1.50 as the game compiles them (ProgramLegacyGlslMixin, LegacyShaderSources)
        if (org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.enabled()) return null;
        var res = rm.getResource(Identifier.fromNamespaceAndPath(prog.getNamespace(), "shaders/program/" + prog.getPath() + ".json"));
        if (res.isEmpty()) return null;
        JsonObject o;
        try (Reader r = new BufferedReader(res.get().openAsReader())) {
            o = JsonParser.parseReader(r).getAsJsonObject();
        }
        for (String[] kind : new String[][] {{"vertex", "vsh"}, {"fragment", "fsh"}}) {
            if (!o.has(kind[0])) continue;
            Identifier src = Identifier.parse(o.get(kind[0]).getAsString());
            if (src.getNamespace().equals("minecraft")) continue;
            var s = rm.getResource(Identifier.fromNamespaceAndPath(src.getNamespace(), "shaders/program/" + src.getPath() + "." + kind[1]));
            if (s.isEmpty()) continue;
            try (BufferedReader r = new BufferedReader(s.get().openAsReader())) {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (t.startsWith("#version")) {
                        String[] parts = t.split("\\s+");
                        int v = parts.length > 1 ? Integer.parseInt(parts[1].replaceAll("\\D", "")) : 0;
                        if (v < 150) return "uses #version " + v;
                        break;
                    }
                }
            }
        }
        return null;
    }
}
