package org.kylebeep.legacyconnector.compat.backport;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * A server and a client that answer a back-port mod's switches differently ({@code mods.disableBackportCopies}) do not have the same blocks and items. The
 * player is told the key and both values. A client that lacks entries fails in NeoForge's registry comparison, before any mod can speak: that message is
 * replaced ({@link #missing}). One that has more passes it: the server sends its values afterwards and the client compares them.
 */
public final class BackportHandshake {
    static final String KEY = "mods.disableBackportCopies";

    /** The server's value per back-port mod it runs, as the config file writes it. */
    public record Values(Map<String, String> mods) implements CustomPacketPayload {
        public static final Type<Values> TYPE = new Type<>(Identifier.fromNamespaceAndPath("legacyconnector", "backport_copies"));
        public static final StreamCodec<FriendlyByteBuf, Values> CODEC = ByteBufCodecs.<FriendlyByteBuf, String, String, Map<String, String>>map(LinkedHashMap::new,
                ByteBufCodecs.stringUtf8(64), ByteBufCodecs.stringUtf8(8192), 64).map(Values::new, Values::mods);

        @Override
        public Type<Values> type() {
            return TYPE;
        }
    }

    /** The client runs with the same values. */
    public record Same() implements CustomPacketPayload {
        public static final Type<Same> TYPE = new Type<>(Identifier.fromNamespaceAndPath("legacyconnector", "backport_copies_same"));
        public static final StreamCodec<FriendlyByteBuf, Same> CODEC = StreamCodec.unit(new Same());

        @Override
        public Type<Same> type() {
            return TYPE;
        }
    }

    private record Task(Map<String, String> values) implements ICustomConfigurationTask {
        static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(Values.TYPE.id());

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            sender.accept(new Values(values));
        }

        @Override
        public ConfigurationTask.Type type() {
            return TYPE;
        }
    }

    private BackportHandshake() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional(); // a client or server without the layer, or with an older one, is not asked
        registrar.configurationToClient(Values.TYPE, Values.CODEC, BackportHandshake::received);
        registrar.configurationToServer(Same.TYPE, Same.CODEC, (payload, context) -> context.finishCurrentTask(Task.TYPE));
    }

    public static void onConfigurationTasks(RegisterConfigurationTasksEvent event) {
        if (event.getListener().getConnection().isMemoryConnection() || !event.getListener().hasChannel(Values.TYPE)) return;
        Map<String, String> values = values();
        if (!values.isEmpty()) event.register(new Task(values));
    }

    private static void received(Values server, IPayloadContext context) {
        Component different = different(server.mods(), BackportHandshake::value);
        if (different == null) context.reply(new Same());
        else context.disconnect(different);
    }

    private static Map<String, String> values() {
        Map<String, String> out = new LinkedHashMap<>();
        for (String mod : mods()) {
            String v = value(mod);
            if (v != null) out.put(mod, v);
        }
        return out;
    }

    private static Set<String> mods() {
        Set<String> out = new LinkedHashSet<>();
        for (BackportSwitches.Row r : BackportSwitches.table()) out.add(r.mod());
        return out;
    }

    /** What the config file of this side has for {@code mod}, in effect; null when the mod is not here. */
    private static String value(String mod) {
        return LegacyMods.byLegacyId(mod) == null ? null : inEffect(mod);
    }

    /** "false" (the copies are there), "true", or the switches kept on, sorted. */
    static String inEffect(String mod) {
        Set<String> kept = BackportSwitches.active().mods.get(BackportSwitches.lower(mod));
        return kept == null ? "false" : kept.isEmpty() ? "true" : String.join(",", new TreeSet<>(kept));
    }

    /** The message for the first mod both sides have with different values; null when there is none. */
    static Component different(Map<String, String> server, Function<String, String> here) {
        for (Map.Entry<String, String> e : server.entrySet()) {
            String own = here.apply(e.getKey());
            if (own != null && !own.equals(e.getValue())) return Component.translatable("legacyconnector.backports.different", name(e.getKey()), KEY, e.getValue(), own);
        }
        return null;
    }

    /**
     * The client's message when the server has entries it lacks: the key when a back-port mod runs here with its copies off, which is where such entries of
     * it come from. NeoForge's own message follows when other mods' entries are missing too, and stands alone when no back-port mod is concerned.
     */
    public static MutableComponent missing(MutableComponent original, Collection<ResourceKey<?>> unknown) {
        try {
            return missing(original, unknown, BackportHandshake::value, mod -> {
                var record = LegacyMods.byLegacyId(mod);
                return record == null ? mod : record.modernId;
            });
        } catch (RuntimeException | LinkageError e) {
            return original; // the connection ends either way, with NeoForge's words then
        }
    }

    static MutableComponent missing(MutableComponent original, Collection<ResourceKey<?>> unknown, Function<String, String> here, Function<String, String> namespace) {
        for (String mod : mods()) {
            String own = here.apply(mod);
            if (own == null || own.equals("false")) continue;
            String ns = namespace.apply(mod);
            long its = unknown.stream().filter(k -> k.identifier().getNamespace().equals(ns)).count();
            if (its == 0) continue;
            MutableComponent text = Component.translatable("legacyconnector.backports.missing", name(mod), KEY, own, its);
            return its == unknown.size() ? text : text.append("\n\n").append(original);
        }
        return original;
    }

    private static String name(String mod) {
        var record = LegacyMods.byLegacyId(mod);
        return record == null || record.container == null ? mod : record.container.getModInfo().getDisplayName();
    }
}
