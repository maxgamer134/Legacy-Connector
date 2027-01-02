package org.kylebeep.legacyconnector.compat.architectury;

import com.mojang.brigadier.ParseResults;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * {@code CommandPerformEvent} of a Fabric Architectury (1.16.5 to 1.20.1): its mixin redirected a call commands are no longer run through, so it is fired
 * from NeoForge's {@link CommandEvent}. A listener may take the command back, parse another one or hand over an exception. The Architectury for 1.21.1 has
 * the same class and fires it itself, so only a jar that carries the Fabric mixin is served.
 */
public final class FabricCommandEvents {
    /** [event class, the Fabric jar's mixin] of 1.16.5 and of 1.18.2 on. */
    private static final String[][] SHAPES = {
            {"me.shedaniel.architectury.event.events.CommandPerformEvent", "me/shedaniel/architectury/mixin/fabric/MixinCommands.class"},
            {"dev.architectury.event.events.common.CommandPerformEvent", "dev/architectury/mixin/fabric/MixinCommands.class"}};

    private FabricCommandEvents() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((CommandEvent event) -> {
            ClassLoader loader = FabricCommandEvents.class.getClassLoader();
            for (String[] shape : SHAPES) {
                if (fabricJar(shape[1])) perform(loader, shape[0], event);
            }
        });
    }

    private static boolean fabricJar(String mixin) {
        var file = ModList.get().getModFileById("architectury");
        return file != null && java.nio.file.Files.exists(file.getFile().findResource(mixin.split("/")));
    }

    static void perform(ClassLoader loader, String eventClass, CommandEvent event) {
        try {
            Class<?> type = Class.forName(eventClass, false, loader);
            ParseResults<?> parsed = event.getParseResults();
            Object made = type.getConstructor(ParseResults.class, Throwable.class).newInstance(parsed, event.getException());
            // EVENT.invoker() is an EventActor (1.16.5: Actor) with one method, act(event)
            Object registered = type.getField("EVENT").get(null);
            var invoker = Declared.publicMethod(registered.getClass(), "invoker");
            invoker.setAccessible(true);
            Object listeners = invoker.invoke(registered);
            var act = Declared.publicMethod(listeners.getClass(), "act", Object.class);
            act.setAccessible(true);
            Object result = act.invoke(listeners, made);
            if (result == null) return;
            set(event, type, made, parsed);
            if (refused(result)) event.setCanceled(true);
        } catch (ClassNotFoundException absent) {
            // no such event here
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("Legacy Connector").warn("Legacy Connector: the Architectury command event failed", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void set(CommandEvent event, Class<?> type, Object made, ParseResults<?> parsed) throws ReflectiveOperationException {
        Object now = type.getMethod("getResults").invoke(made);
        if (now != parsed && now != null) event.setParseResults((ParseResults<net.minecraft.commands.CommandSourceStack>) now);
        Throwable failure = (Throwable) type.getMethod("getThrowable").invoke(made);
        if (failure != null) event.setException(failure);
    }

    /** EventResult's {@code isFalse()}; 1.16.5 answers a vanilla {@code InteractionResult}. */
    static boolean refused(Object result) {
        return result instanceof net.minecraft.world.InteractionResult r ? r == net.minecraft.world.InteractionResult.FAIL : FabricChatEvents.is(result, "isFalse");
    }
}
