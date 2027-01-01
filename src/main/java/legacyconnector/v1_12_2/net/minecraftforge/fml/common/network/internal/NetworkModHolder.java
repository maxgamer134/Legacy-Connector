package legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkCheckHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** FML's per-mod record. Mods may replace its private checker while configuring their protocol. */
public class NetworkModHolder {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FML");
    private final ModContainer container;
    private volatile NetworkChecker checker;
    private record Acceptance(NetworkChecker checker, boolean client, boolean server) {}
    private volatile Acceptance vanilla = new Acceptance(null, true, true);

    public NetworkModHolder() {
        this(null);
    }

    public NetworkModHolder(ModContainer container) {
        this.container = container;
    }

    public NetworkModHolder(ModContainer container, NetworkChecker checker) {
        this(container);
        this.checker = Objects.requireNonNull(checker);
    }

    public abstract class NetworkChecker {
        public abstract boolean check(Map<String, String> remoteVersions, Side remoteSide);

        public String checkCompatible(Map<String, String> remoteVersions, Side remoteSide) {
            // Forge 14.23's base checker returns its description on true. Custom checkers may override both methods.
            return check(remoteVersions, remoteSide) ? toString() : null;
        }
    }

    /** Asks the mod's method with {@link NetworkCheckHandler}. */
    private final class MethodNetworkChecker extends NetworkChecker {
        private final Method method;

        private MethodNetworkChecker(Method method) {
            this.method = method;
            method.setAccessible(true);
        }

        @Override
        public boolean check(Map<String, String> remoteVersions, Side remoteSide) {
            return checkCompatible(remoteVersions, remoteSide) == null;
        }

        @Override
        public String checkCompatible(Map<String, String> remoteVersions, Side remoteSide) {
            try {
                Boolean accepts = (Boolean) method.invoke(container.getMod(), remoteVersions, remoteSide);
                return accepts != null && accepts ? null : String.format("Failed mod's custom NetworkCheckHandler %s", container);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.error("Error occurred invoking NetworkCheckHandler {} at {}", method.getName(), container, e);
                return String.format("Error occurred invoking NetworkCheckHandler %s at %s", method.getName(), container);
            }
        }

        private boolean refuses(Map<String, String> remoteVersions, Side remoteSide) {
            try {
                Boolean accepts = (Boolean) method.invoke(container.getMod(), remoteVersions, remoteSide);
                return accepts == null || !accepts;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.error("The NetworkCheckHandler {} of {} failed, nobody is refused for it", method.getName(), container, e);
                return false;
            }
        }

        @Override
        public String toString() {
            return String.format("Invoking method %s", method.getName());
        }
    }

    /** What FML did for a mod it had constructed: finds the mod's own check and asks it twice about a game without mods. False without one. */
    public boolean mcc$ownCheck(Class<?> mod) {
        Method found = null;
        for (Method m : mod.getMethods()) {
            if (!m.isAnnotationPresent(NetworkCheckHandler.class)) continue;
            if (Arrays.equals(m.getParameterTypes(), new Class<?>[] {Map.class, Side.class})) {
                found = m;
                break;
            }
            LOG.error("Found unexpected method signature for annotation NetworkCheckHandler");
        }
        if (found == null) for (Method m : mod.getDeclaredMethods()) { // FML took one that is not public by its name
            if (m.isAnnotationPresent(NetworkCheckHandler.class) && Arrays.equals(m.getParameterTypes(), new Class<?>[] {Map.class, Side.class})) found = m;
        }
        if (found == null) return false;
        checker = new MethodNetworkChecker(found);
        testVanillaAcceptance();
        return true;
    }

    public boolean check(Map<String, String> remoteVersions, Side remoteSide) {
        return checkCompatible(remoteVersions, remoteSide) == null;
    }

    /** Whether the mod's check turns the other side away when somebody joins. FML took a check that failed for a refusal, which would lock players out of a game that works. */
    public boolean mcc$refuses(Map<String, String> remoteVersions, Side remoteSide) {
        return checker instanceof MethodNetworkChecker own ? own.refuses(remoteVersions, remoteSide) : checkCompatible(remoteVersions, remoteSide) != null;
    }

    public String checkCompatible(Map<String, String> remoteVersions, Side remoteSide) {
        NetworkChecker current = checker;
        // The connector's optional payloads can be absent unless a mod has installed an explicit compatibility check.
        return current == null ? null : current.checkCompatible(remoteVersions, remoteSide);
    }

    public boolean acceptsVanilla(Side remoteSide) {
        NetworkChecker current = checker;
        Acceptance cached = vanilla;
        if (cached.checker() != current) cached = test(current);
        return remoteSide == Side.CLIENT ? cached.client() : cached.server();
    }

    // Earlier connector builds exposed a boolean result. The linker discards it for Forge's original void call.
    public boolean testVanillaAcceptance() {
        Acceptance result = test(checker);
        return result.client() && result.server();
    }

    private Acceptance test(NetworkChecker current) {
        Acceptance result = new Acceptance(current,
                current == null || current.checkCompatible(Map.of(), Side.CLIENT) == null,
                current == null || current.checkCompatible(Map.of(), Side.SERVER) == null);
        vanilla = result;
        return result;
    }

    public ModContainer getContainer() {
        return container;
    }

    public boolean acceptVersion(String version) {
        return container == null || Objects.equals(container.getVersion(), version);
    }

    public String getRemoteVersion() {
        return "";
    }
}
