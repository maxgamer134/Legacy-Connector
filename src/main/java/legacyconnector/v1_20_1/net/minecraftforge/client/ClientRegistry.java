package legacyconnector.v1_20_1.net.minecraftforge.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.apache.commons.lang3.ArrayUtils;

/**
 * Forge 1.18.2's {@code ClientRegistry} (removed in Forge 41: key mappings go through {@code RegisterKeyMappingsEvent}). A key binding registered
 * before that event is handed to it ({@link #drain}); one registered later (the usual place was {@code FMLClientSetupEvent}) is appended to the
 * options as Forge 1.18 did, and its saved key is read back from the options file.
 */
public final class ClientRegistry {
    private static final List<KeyMapping> PENDING = new ArrayList<>();
    private static final Map<Class<?>, Identifier> SHADERS = new ConcurrentHashMap<>();
    private static boolean eventDone;

    private ClientRegistry() {}

    public static synchronized void registerKeyBinding(KeyMapping key) {
        org.kylebeep.legacyconnector.core.input.OptionKeyNames.hosted(key);
        if (!eventDone) {
            PENDING.add(key);
            return;
        }
        var options = Minecraft.getInstance().options;
        if (ArrayUtils.contains(options.keyMappings, key)) return;
        options.keyMappings = ArrayUtils.add(options.keyMappings, key);
        // the options file was read before this binding existed: read it again for the saved key
        options.load();
        KeyMapping.resetMapping();
    }

    /** The bindings registered so far, for NeoForge's {@code RegisterKeyMappingsEvent}; later ones are appended directly. */
    public static synchronized List<KeyMapping> drain() {
        eventDone = true;
        List<KeyMapping> out = new ArrayList<>(PENDING);
        PENDING.clear();
        return out;
    }

    /** {@code registerEntityShader}: the spectator shader of an entity class (kept; 1.21.1 asks the entity renderer instead). */
    public static void registerEntityShader(Class<?> entityClass, Identifier shader) {
        SHADERS.put(entityClass, shader);
    }

    public static Identifier getEntityShader(Class<?> entityClass) {
        return SHADERS.get(entityClass);
    }
}
