package legacyconnector.v1_20_1.net.minecraftforge.registries;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.20.1's {@code ObjectHolderRegistry}: libraries register a handler that runs after object holders were refreshed (to refresh their own fields). The
 * layer runs the handlers after each registry's event, with a filter for that registry's name as Forge did ({@code ObjectHolders1201.registered}), and once more
 * for every name when loading ends.
 */
public final class ObjectHolderRegistry {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static final List<Consumer<Predicate<ResourceLocation>>> HANDLERS = new CopyOnWriteArrayList<>();
    /** Handlers whose failure is in the log: each runs after every registry's event. */
    private static final java.util.Set<Object> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ObjectHolderRegistry() {}

    public static void addHandler(Consumer<Predicate<ResourceLocation>> handler) {
        HANDLERS.add(handler);
    }

    /** Runs every handler once for all names. A handler that throws is logged (once) and skipped. */
    public static void applyObjectHolders() {
        applyObjectHolders(name -> true);
    }

    /** Runs the handlers for the registries {@code filter} accepts: every handler is given it and asks it for the registries it reads. */
    public static void applyObjectHolders(Predicate<ResourceLocation> filter) {
        for (Consumer<Predicate<ResourceLocation>> h : HANDLERS) {
            try {
                h.accept(filter);
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(h)) LOG.warn("An object holder handler failed", e);
            }
        }
    }
}
