package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import javax.script.Invocable;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import org.junit.jupiter.api.Test;

class ScriptEngineCompatTest {
    @Test void missingPlatformProviderFallsBackAndLoadsCallerClasses() throws Exception {
        var manager = new ScriptEngineManager(null);
        var engine = ScriptEngineCompat.getEngineByName(manager, "Nashorn");
        assertNotNull(engine);
        assertEquals(42, ((Number) engine.eval("Java.type('" + Probe.class.getName() + "').value()")).intValue());
        assertNull(ScriptEngineCompat.getEngineByName(manager, "not-a-real-engine"));
    }

    @Test void everyLookupOfJava8FindsTheEngine() throws Exception {
        var manager = new ScriptEngineManager(null);
        for (String name : List.of("nashorn", "Nashorn", "js", "JS", "JavaScript", "javascript", "ECMAScript", "ecmascript"))
            assertEquals(3, ((Number) ScriptEngineCompat.getEngineByName(manager, name).eval("1 + 2")).intValue(), name);
        assertNotNull(ScriptEngineCompat.getEngineByExtension(manager, "js"));
        assertNull(ScriptEngineCompat.getEngineByExtension(manager, "lua"));
        assertNotNull(ScriptEngineCompat.getEngineByMimeType(manager, "application/javascript"));
        // a mod that lists the engines and asks for each by its language
        for (var factory : ScriptEngineCompat.getEngineFactories(manager))
            assertNotNull(ScriptEngineCompat.getEngineByName(manager, factory.getLanguageName()));
        assertEquals(1, ScriptEngineCompat.getEngineFactories(manager).stream().filter(f -> f.getNames().contains("javascript")).count());
    }

    @Test void theManagersGlobalsAreSeen() throws Exception {
        var manager = new ScriptEngineManager(null);
        manager.put("shared", "yes");
        assertEquals("yes", ScriptEngineCompat.getEngineByName(manager, "JavaScript").eval("shared"));
    }

    /** A panel mod of 1.14.4: anonymous function statements (a Nashorn extension) put into the engine, then a script's {@code init()}. */
    @Test void functionsPutIntoTheEngineAreCalledByAScript() throws Exception {
        ScriptEngine engine = ScriptEngineCompat.getEngineByName(new ScriptEngineManager(null), "Nashorn");
        engine.put("panel", engine.eval("function(){return Java.type('" + Probe.class.getName() + "').value();}"));
        engine.eval("var seen = 0;\nfunction init()\n{\n\tseen = panel();\n}\n");
        ((Invocable) engine).invokeFunction("init");
        assertEquals(42, ((Number) engine.eval("seen")).intValue());
    }

    /** A released mod's script calls the game by SRG ids, alone or inside a longer expression; other words that look alike stay. */
    @Test void srgIdsInAScriptBecomeTheReadableNames() {
        var names = java.util.Map.of("func_82737_E", "getTotalWorldTime", "field_70170_p", "world", "func_70071_h_", "onUpdate");
        assertEquals("var t = e.world.getTotalWorldTime(); e.onUpdate();", SrgNames.rename("var t = e.field_70170_p.func_82737_E(); e.func_70071_h_();", names::get));
        assertEquals("my_func_82737_E(func_1_a, func_x)", SrgNames.rename("my_func_82737_E(func_1_a, func_x)", names::get));
    }

    /** A script names the game's classes as the released game had them; the text gets the names the layer's have. */
    @Test void gameClassesInAScriptAreTheLayers() throws Exception {
        String[] api = {"legacyconnector.v1_12_2.", "legacyconnector_synth.v1_12_2."};
        java.util.function.UnaryOperator<String> names = n -> ReflectionCompat.gameClassName(n, api);
        assertEquals("var T = Java.type('legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation'), g = Packages.legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;",
                SrgNames.renameClasses("var T = Java.type('net.minecraft.util.ResourceLocation'), g = Packages.net.minecraft.util.EnumFacing.UP;", names));
        for (String same : List.of("'net.minecraft.util.NoSuchThing'", "Packages.net.minecraft.util", "'my.net.minecraft.util.ResourceLocation'"))
            assertEquals(same, SrgNames.renameClasses(same, names));
        assertEquals("'legacyconnector.v1_7_10.cpw.mods.fml.common.Loader'",
                SrgNames.renameClasses("'cpw.mods.fml.common.Loader'", n -> ReflectionCompat.gameClassName(n, new String[] {"legacyconnector.v1_7_10."})));
        ScriptEngine engine = ScriptEngineCompat.getEngineByName(new ScriptEngineManager(null), "Nashorn");
        assertEquals("b", engine.eval(SrgNames.renameClasses("new (Java.type('net.minecraft.util.ResourceLocation'))('a', 'b').getPath()", names)));
    }

    @Test void theScriptCallsRunTheirText() throws Exception {
        ScriptEngine engine = ScriptEngineCompat.getEngineByName(new ScriptEngineManager(null), "Nashorn");
        var bindings = engine.createBindings();
        bindings.put("n", 4);
        assertEquals(3, ((Number) ScriptEngineCompat.eval(engine, "1 + 2")).intValue());
        assertEquals(5, ((Number) ScriptEngineCompat.eval(engine, new java.io.StringReader("n + 1"), bindings)).intValue());
        assertEquals(8, ((Number) ScriptEngineCompat.compile((javax.script.Compilable) engine, new java.io.StringReader("n * 2")).eval(bindings)).intValue());
    }

    public static class Probe { public static int value() { return 42; } }
}
