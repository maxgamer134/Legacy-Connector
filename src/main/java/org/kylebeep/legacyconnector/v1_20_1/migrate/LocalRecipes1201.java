package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The recipes the integrated server of this game wrote into the recipe packet, by id, for the client of the same game. Forge 1.20.1 handed a
 * singleplayer client the server's own recipe objects (the in-memory connection encoded no packet), so a 1.20.1 serializer's {@code fromNetwork} never
 * ran there; 1.21.1 encodes and decodes the recipe packet on that connection too. A reader that fails on what its writer wrote (an ingredient whose
 * tag a script mod's still-open recipe event answers with no items, after a world was created from the create-world screen: the client could not decode
 * the recipe list and left the world) gets the server's recipe instead, as on Forge. A client of a dedicated or LAN server has no such recipe here and
 * fails as it did on Forge. The map holds the recipes weakly: the server's recipe manager keeps them, a stopped server lets them go.
 */
public final class LocalRecipes1201 {
    private LocalRecipes1201() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Recipes");
    private static final Map<Identifier, WeakReference<Object>> WRITTEN = new ConcurrentHashMap<>();
    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();

    /** The server side wrote {@code recipe} under {@code id}; kept only when this game's own integrated server wrote it ({@code local}). */
    static void written(Identifier id, Object recipe, boolean local) {
        if (!local || id == null || recipe == null) return;
        WRITTEN.put(id, new WeakReference<>(recipe));
    }

    /**
     * The recipe this game's integrated server wrote under {@code id}, for a client of that server ({@code local}) whose legacy reader failed on it; null
     * otherwise. Said once per serializer.
     */
    static Object fallback(Identifier id, String serializer, boolean local, Throwable failure) {
        if (!local || id == null) return null;
        WeakReference<Object> ref = WRITTEN.get(id);
        Object recipe = ref == null ? null : ref.get();
        if (recipe != null && SAID.add(serializer)) {
            LOG.warn("Recipe serializer {} could not read its own recipe {} back ({}); the singleplayer client takes the server's recipe, as Forge 1.20.1's "
                    + "in-memory connection did (logged once per serializer)", serializer, id, String.valueOf(failure));
        }
        return recipe;
    }

    /**
     * {@link #fallback} for a legacy reader that caught its own failure and answered no recipe (Forge 1.20.1's in-memory connection never ran it either):
     * the server's recipe for a client of that server, null otherwise.
     */
    static Object noRecipeRead(Identifier id, String serializer, boolean local) {
        return fallback(id, serializer, local, new IllegalStateException("its reader answered no recipe"));
    }

    /** This game runs the server the recipe packet comes from (singleplayer, or the host of a LAN world): false on a dedicated server and a remote client. */
    static boolean localServer() {
        if (localForTests != null) return localForTests;
        try {
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            return server != null && !server.isDedicatedServer();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Tests: answers {@link #localServer} (null asks the running server again). */
    static volatile Boolean localForTests;

    static void clear() {
        WRITTEN.clear();
    }
}
