package org.kylebeep.legacyconnector.compat.waila;

import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaPlugin;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaRegistrar;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.WailaPlugin;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms;
import net.neoforged.fml.ModList;
import org.objectweb.asm.Type;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Waila (HWYLA) -> Jade bridge for 1.12.2 mods, Jade-independent half: instantiates the {@code @WailaPlugin} classes of the 1.12.2 mods, calls the
 * methods named in messages ({@code FMLInterModComms.sendMessage("waila", "register", "pkg.Class.method")}) and
 * lets them register their providers in the {@link ModuleRegistrar}, which the Jade plugin reads.
 */
public final class Waila1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Waila");
    private static boolean done;

    private Waila1122() {}

    /** Runs every {@code @WailaPlugin} once, after all legacy mods finished postInit (Waila did this when the game finished loading). */
    public static synchronized void processPlugins() {
        if (done) return;
        done = true;
        String desc = Type.getDescriptor(WailaPlugin.class);
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        int n = 0;
        for (var file : ModList.get().getModFiles()) {
            var scan = file.getFile().getScanResult();
            if (scan == null) continue;
            for (var a : scan.getAnnotations()) {
                if (!a.annotationType().getDescriptor().equals(desc)) continue;
                String name = a.clazz().getClassName();
                try {
                    Object required = a.annotationData().get("value");
                    if (required instanceof String id && !id.isEmpty() && !isModLoaded(id)) continue;
                    Class<?> cls = Class.forName(name, true, loader);
                    if (!IWailaPlugin.class.isAssignableFrom(cls)) continue;
                    var ctor = cls.getDeclaredConstructor();
                    ctor.setAccessible(true);
                    ModuleRegistrar.instance().mcc$by(DegradedOwners.ofMod(cls));
                    ((IWailaPlugin) ctor.newInstance()).register(ModuleRegistrar.instance());
                    n++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.warn("Waila plugin {} failed: {}", name, e.toString());
                } finally {
                    ModuleRegistrar.instance().mcc$by(null);
                }
            }
        }
        n += processMessages();
        var r = ModuleRegistrar.instance();
        if (n > 0) LOG.info("Ran {} 1.12.2 Waila plugin(s): {} block and {} entity providers", n, r.head.size() + r.body.size() + r.tail.size() + r.stack.size(),
                r.entityHead.size() + r.entityBody.size() + r.entityTail.size());
    }

    /** What mods asked of Waila by message; how many registered so. */
    static int processMessages() {
        int n = 0;
        var asked = new java.util.LinkedHashMap<String, String>(); // method -> who asked. Waila kept them by method: one that is named twice ran once
        for (var message : FMLInterModComms.mcc$drain("waila")) {
            if (!message.isStringMessage()) continue;
            if ("addconfig".equalsIgnoreCase(message.key)) {
                String[] option = message.getStringValue().split("\\$\\$");
                if (option.length == 3) ModuleRegistrar.instance().addConfig(option[0], option[1], option[2]);
                else LOG.warn("Waila option from {} is not of three parts: {}", message.getSender(), message.getStringValue());
            } else if ("register".equalsIgnoreCase(message.key)) {
                asked.putIfAbsent(message.getStringValue(), message.getSender());
            }
        }
        for (var ask : asked.entrySet()) {
            String method = ask.getKey();
            int dot = method.lastIndexOf('.');
            try {
                if (dot <= 0) throw new NoSuchMethodException(method);
                Class<?> cls = Class.forName(method.substring(0, dot), true, Thread.currentThread().getContextClassLoader());
                ModuleRegistrar.instance().mcc$by(ask.getValue());
                cls.getMethod(method.substring(dot + 1), IWailaRegistrar.class).invoke(null, ModuleRegistrar.instance());
                n++;
            } catch (java.lang.reflect.InvocationTargetException e) {
                LOG.warn("Waila registration {} failed: {}", method, String.valueOf(e.getCause()));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Waila registration {} failed: {}", method, e.toString());
            } finally {
                ModuleRegistrar.instance().mcc$by(null);
            }
        }
        return n;
    }

    private static boolean isModLoaded(String id) {
        try {
            return ModList.get().isLoaded(id) || legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.isModLoaded(id);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
