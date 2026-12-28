package legacyconnector.v1_20_1.net.minecraftforge.registries;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.20.1's {@code ObjectHolderRegistry}: libraries register a handler that runs after object holders were refreshed (to refresh their own fields). The
 * layer runs the handlers where it injects its own holders ({@code ObjectHolders1201}), with a filter that accepts every name.
 */
public final class ObjectHolderRegistry {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static final List<Consumer<Predicate<Identifier>>> HANDLERS = new CopyOnWriteArrayList<>();

    private ObjectHolderRegistry() {}

    public static void addHandler(Consumer<Predicate<Identifier>> handler) {
        HANDLERS.add(handler);
    }

    /** Runs every handler once for all names. A handler that throws is logged and skipped. */
    public static void applyObjectHolders() {
        applyObjectHolders(name -> true);
    }

    /** Forge 1.18.2's form: the handlers for the registries {@code filter} accepts (the layer runs them for all names, so every handler is given it). */
    public static void applyObjectHolders(Predicate<Identifier> filter) {
        for (Consumer<Predicate<Identifier>> h : HANDLERS) {
            try {
                h.accept(filter);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("An object holder handler failed", e);
            }
        }
    }
}
