package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * The messages of {@code SimpleNetworkManager} of 1.20.1 Architectury mods. Architectury 9 sent them all over one channel with their id inside: a server
 * could send any message, and a message to the client could have the name of one to the server. Architectury 13 gives each id a payload type of its own:
 * <ul>
 * <li>{@code registerS2C} registers it on a client only, so a dedicated server knows no type for the message and every send throws; here the server
 * registers the type too ({@code NetworkManager.registerS2CPayloadType}, which Architectury has for that);
 * <li>a second type of the same id, for the other direction, is refused ("already registered"); here the direction registered second travels under an id of
 * its own, which both sides find in the same way because they run the same registrations. The mod sees its own id everywhere.
 * </ul>
 * Architectury is no compile dependency: it is reached by reflection, from the manager's own class.
 */
public final class ArchitecturyMessageCompat {
    private static final String MANAGER = ".networking.simple.SimpleNetworkManager";

    private ArchitecturyMessageCompat() {}

    public static Object registerS2C(Object manager, String name, Object decoder) {
        return registerS2C(manager, name, decoder, List.of());
    }

    public static Object registerS2C(Object manager, String name, Object decoder, List<?> transformers) {
        return register(manager, name, decoder, transformers, true, FMLEnvironment.dist.isClient());
    }

    public static Object registerC2S(Object manager, String name, Object decoder) {
        return registerC2S(manager, name, decoder, List.of());
    }

    public static Object registerC2S(Object manager, String name, Object decoder, List<?> transformers) {
        return register(manager, name, decoder, transformers, false, FMLEnvironment.dist.isClient());
    }

    static Object register(Object manager, String name, Object decoder, List<?> transformers, boolean toClient, boolean client) {
        Class<?> simple = manager.getClass();
        if (!simple.getName().endsWith(MANAGER)) throw new IllegalArgumentException("No Architectury message manager: " + simple.getName());
        String root = simple.getName().substring(0, simple.getName().length() - MANAGER.length());
        ClassLoader loader = simple.getClassLoader();
        try {
            Class<?> network = Class.forName(root + ".networking.NetworkManager", true, loader);
            Class<?> sideType = Class.forName(root + ".networking.NetworkManager$Side", true, loader);
            Class<?> receiverType = Class.forName(root + ".networking.NetworkManager$NetworkReceiver", true, loader);
            Class<?> decoderType = Class.forName(root + ".networking.simple.MessageDecoder", true, loader);
            Class<?> aggregator = Class.forName(root + ".impl.NetworkAggregator", true, loader);
            Object side = network.getMethod(toClient ? "s2c" : "c2s").invoke(null);
            var id = ResourceLocation.fromNamespaceAndPath((String) simple.getField("namespace").get(manager), name);
            var made = Class.forName(root + ".networking.simple.MessageType", true, loader).getDeclaredConstructor(simple, ResourceLocation.class, sideType);
            made.setAccessible(true);
            Object type = made.newInstance(manager, id, side);

            // both tables are Architectury's own, by the id a message is sent with
            @SuppressWarnings("unchecked")
            var types = (Map<Object, Object>) aggregator.getField(toClient ? "S2C_TYPE" : "C2S_TYPE").get(null);
            var others = (Map<?, ?>) aggregator.getField(toClient ? "C2S_TYPE" : "S2C_TYPE").get(null);
            var wire = others.containsKey(id) ? id.withSuffix(toClient ? "/clientbound" : "/serverbound") : id;
            if (toClient && !client) {
                network.getMethod("registerS2CPayloadType", ResourceLocation.class, List.class).invoke(null, wire, transformers);
            } else {
                Object receiver = decoderType.getMethod("createReceiver").invoke(decoder);
                network.getMethod("registerReceiver", sideType, ResourceLocation.class, List.class, receiverType).invoke(null, side, wire, transformers, receiver);
            }
            // sending looks the type up by the message's id and takes everything else from the type
            if (wire != id) types.put(id, types.get(wire));
            return type;
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error err) throw err;
            throw new IllegalStateException("Architectury refused the message " + name, e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Architectury's messages are not as expected (" + name + ")", e);
        }
    }
}
