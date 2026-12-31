package org.kylebeep.legacyconnector.compat.jdk;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import javax.script.Bindings;
import javax.script.Compilable;
import javax.script.CompiledScript;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineFactory;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;
import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;

/**
 * Restores Java 8's lookups of its JavaScript engine (Nashorn), which the game ships as a library that a mod's {@code ScriptEngineManager} does not
 * find through the module service loader. What the manager itself finds (an engine a mod registered) wins; else the game's Nashorn answers the names
 * ({@code nashorn}, {@code js}, {@code JavaScript}, {@code ECMAScript}, ...), the extension and the MIME types it had in Java 8. Reached through
 * {@code JavaCompatRedirects} (shim versions) and {@code forward/1.20.1/mc-calls.tsv} (1.13.2 to 1.20.1).
 */
public final class ScriptEngineCompat {
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private ScriptEngineCompat() {}

    public static ScriptEngine getEngineByName(ScriptEngineManager manager, String name) {
        ScriptEngine found = manager.getEngineByName(name);
        if (found != null) return found;
        NashornScriptEngineFactory factory = new NashornScriptEngineFactory();
        return "nashorn".equalsIgnoreCase(name) || factory.getNames().contains(name) ? engine(factory, manager, WALKER.getCallerClass()) : null;
    }

    public static ScriptEngine getEngineByExtension(ScriptEngineManager manager, String extension) {
        ScriptEngine found = manager.getEngineByExtension(extension);
        if (found != null) return found;
        NashornScriptEngineFactory factory = new NashornScriptEngineFactory();
        return factory.getExtensions().contains(extension) ? engine(factory, manager, WALKER.getCallerClass()) : null;
    }

    public static ScriptEngine getEngineByMimeType(ScriptEngineManager manager, String mimeType) {
        ScriptEngine found = manager.getEngineByMimeType(mimeType);
        if (found != null) return found;
        NashornScriptEngineFactory factory = new NashornScriptEngineFactory();
        return factory.getMimeTypes().contains(mimeType) ? engine(factory, manager, WALKER.getCallerClass()) : null;
    }

    /** The manager's factories, with Nashorn's when none of them runs JavaScript. */
    public static List<ScriptEngineFactory> getEngineFactories(ScriptEngineManager manager) {
        List<ScriptEngineFactory> found = manager.getEngineFactories();
        for (ScriptEngineFactory f : found) if (f.getNames().contains("javascript")) return found;
        List<ScriptEngineFactory> all = new ArrayList<>(found);
        all.add(new NashornScriptEngineFactory());
        return all;
    }

    // Scripts of the 1.7.10 and 1.12.2 mods: the running game had SRG member names (func_82737_E, field_70170_p), so a released mod's script text calls those;
    // the layer's game classes have the readable names, and only the jar's bytecode is renamed. Reached through JavaCompatRedirects.

    public static Object eval(ScriptEngine engine, String script) throws ScriptException {
        return engine.eval(SrgNames.inScript(script, WALKER.getCallerClass()));
    }

    public static Object eval(ScriptEngine engine, String script, ScriptContext context) throws ScriptException {
        return engine.eval(SrgNames.inScript(script, WALKER.getCallerClass()), context);
    }

    public static Object eval(ScriptEngine engine, String script, Bindings bindings) throws ScriptException {
        return engine.eval(SrgNames.inScript(script, WALKER.getCallerClass()), bindings);
    }

    public static Object eval(ScriptEngine engine, Reader script) throws ScriptException {
        return engine.eval(SrgNames.inScript(text(script), WALKER.getCallerClass()));
    }

    public static Object eval(ScriptEngine engine, Reader script, ScriptContext context) throws ScriptException {
        return engine.eval(SrgNames.inScript(text(script), WALKER.getCallerClass()), context);
    }

    public static Object eval(ScriptEngine engine, Reader script, Bindings bindings) throws ScriptException {
        return engine.eval(SrgNames.inScript(text(script), WALKER.getCallerClass()), bindings);
    }

    public static CompiledScript compile(Compilable engine, String script) throws ScriptException {
        return engine.compile(SrgNames.inScript(script, WALKER.getCallerClass()));
    }

    public static CompiledScript compile(Compilable engine, Reader script) throws ScriptException {
        return engine.compile(SrgNames.inScript(text(script), WALKER.getCallerClass()));
    }

    /** The whole script, as the engine reads it; like the engine, the reader is left open. */
    private static String text(Reader script) throws ScriptException {
        try {
            StringWriter out = new StringWriter();
            script.transferTo(out);
            return out.toString();
        } catch (IOException e) {
            throw new ScriptException(e);
        }
    }

    private static ScriptEngine engine(NashornScriptEngineFactory factory, ScriptEngineManager manager, Class<?> caller) {
        // Java.type must resolve the translated mod's own classes, not just the connector module.
        ScriptEngine engine = factory.getScriptEngine(new String[0], caller.getClassLoader());
        engine.setBindings(manager.getBindings(), ScriptContext.GLOBAL_SCOPE);   // as the manager does for an engine it finds
        return engine;
    }
}
