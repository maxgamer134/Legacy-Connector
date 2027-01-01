package org.kylebeep.legacyconnector.core;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.UnaryOperator;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;

/**
 * Gives FML's {@code ModList} the answers the loader put into the {@code LoadingModList} (its {@code AskedMods}): a mod that asks for another one hears
 * "no" when the only release here is hosted for another Minecraft version and lacks the classes the asker names. The loader's classes are not visible
 * here; its map is an operator that puts the same answers in front of another map.
 */
public final class AskedModList {
    private AskedModList() {}

    /**
     * The executor FML starts the mods' constructors with. Its first task comes right after FML filled the mod list and before any constructor: no event
     * or hook lies in between.
     */
    public static Executor beforeConstructors(Executor parallel) {
        UnaryOperator<Map<String, Object>> answers = answers();
        if (answers == null) return parallel;
        return new Executor() {
            private boolean done;

            @Override
            public void execute(Runnable task) {
                synchronized (this) {
                    if (!done) {
                        done = true;
                        try {
                            install(ModList.get(), answers);
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            LogManager.getLogger("LegacyConnector").warn("Could not tell the mods of other Minecraft versions apart in FML's mod list: {}", e.toString());
                        }
                    }
                }
                parallel.execute(task);
            }
        };
    }

    /** Null when no mod here asks for one it can't use. */
    private static UnaryOperator<Map<String, Object>> answers() {
        try {
            LoadingModList list = LoadingModList.get();
            return list == null ? null : answers(list);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogManager.getLogger("LegacyConnector").warn("Could not read FML's list of mod files: {}", e.toString());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    static UnaryOperator<Map<String, Object>> answers(LoadingModList list) throws ReflectiveOperationException {
        Field f = LoadingModList.class.getDeclaredField("fileById");
        f.setAccessible(true);
        return f.get(list) instanceof UnaryOperator<?> o ? (UnaryOperator<Map<String, Object>>) o : null;
    }

    @SuppressWarnings("unchecked")
    static void install(ModList list, UnaryOperator<Map<String, Object>> answers) throws ReflectiveOperationException {
        for (String name : new String[] {"indexedMods", "fileById"}) {
            Field f = ModList.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(list, answers.apply((Map<String, Object>) f.get(list)));
        }
    }
}
