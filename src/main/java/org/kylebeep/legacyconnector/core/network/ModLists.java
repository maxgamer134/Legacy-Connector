package org.kylebeep.legacyconnector.core.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.LegacyPlatform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FML's handshake told each side the mods of the other, and every mod with a check of its own ({@code @NetworkCheckHandler}) was asked about them: it
 * refused the connection, or learned there whether the server has it too. The server's list goes first, the client answers with its own. Also in a game
 * that is its own server, as in FML.
 */
public final class ModLists {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ModLists");

    /** For each old version the mods' ids and their versions. */
    public record Mods(CompoundTag lists) implements CustomPacketPayload {
        public static final Type<Mods> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "old_mods"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Mods> CODEC = ByteBufCodecs.COMPOUND_TAG.map(Mods::new, Mods::lists);

        @Override
        public Type<Mods> type() {
            return TYPE;
        }
    }

    record Task(ServerConfigurationPacketListener listener) implements ICustomConfigurationTask {
        static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(ResourceLocation.fromNamespaceAndPath("legacyconnector", "old_mods"));

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            // a client without the layer has no old mods and no answer; one with an older layer neither
            if (listener.hasChannel(Mods.TYPE)) sender.accept(new Mods(own(LegacyMods.platforms())));
            else listener.finishCurrentTask(TYPE);
        }

        @Override
        public ConfigurationTask.Type type() {
            return TYPE;
        }
    }

    private ModLists() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().configurationBidirectional(Mods.TYPE, Mods.CODEC, ModLists::handle);
    }

    public static void onConfigurationTasks(RegisterConfigurationTasksEvent event) {
        event.register(new Task(event.getListener()));
    }

    private static void handle(Mods sent, IPayloadContext context) {
        boolean toClient = context.flow().isClientbound();
        String refused = refused(LegacyMods.platforms(), sent.lists(), toClient, context.connection().isMemoryConnection());
        if (refused != null) {
            context.disconnect(Component.literal(refused));
            return;
        }
        if (toClient) context.reply(new Mods(own(LegacyMods.platforms())));
        else context.finishCurrentTask(Task.TYPE);
    }

    static CompoundTag own(Iterable<LegacyPlatform> platforms) {
        CompoundTag lists = new CompoundTag();
        for (LegacyPlatform platform : platforms) {
            CompoundTag mods = new CompoundTag();
            platform.modsToTell().forEach(mods::putString);
            if (!mods.isEmpty()) lists.put(platform.version(), mods);
        }
        return lists;
    }

    /**
     * Every version's mods are asked, also about a side that has no mods of it: FML did so, and some learn here that they are alone. Nobody is turned away
     * from his own game or by the same mods: such a refusal could only come from the layer.
     *
     * @return what the player is told, or null for a connection that goes on
     */
    static String refused(Iterable<LegacyPlatform> platforms, CompoundTag lists, boolean ofServer, boolean sameGame) {
        List<String> lines = new ArrayList<>();
        for (LegacyPlatform platform : platforms) {
            Map<String, String> there = new TreeMap<>(), here = new TreeMap<>();
            Map<String, String> refusing;
            try {
                CompoundTag mods = lists.getCompound(platform.version());
                for (String id : mods.getAllKeys()) there.put(id, mods.getString(id));
                here.putAll(platform.modsToTell());
                refusing = platform.refusing(there, ofServer);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The {} mods could not be asked about the other side's, which is let in", platform.version(), e);
                continue;
            }
            if (refusing.isEmpty()) continue;
            if (sameGame || here.equals(there)) {
                LOG.warn("{} mods refuse {}, which goes on: {}", platform.version(), sameGame ? "their own game" : "the same mods", refusing.values());
                continue;
            }
            for (var mod : refusing.entrySet()) lines.add(line(mod.getValue(), here.get(mod.getKey()), there.get(mod.getKey()), ofServer));
            // a mod may refuse because of another one
            List<String> others = new ArrayList<>();
            TreeSet<String> ids = new TreeSet<>(here.keySet());
            ids.addAll(there.keySet());
            for (String id : ids) if (!refusing.containsKey(id) && !Objects.equals(here.get(id), there.get(id))) others.add(line(id, here.get(id), there.get(id), ofServer));
            if (!others.isEmpty()) {
                LOG.info("Other {} mods that differ: {}", platform.version(), others);
                lines.add("Also different: " + String.join("; ", others.subList(0, Math.min(others.size(), OTHERS))) + (others.size() > OTHERS ? "; and " + (others.size() - OTHERS) + " more" : ""));
            }
        }
        if (lines.isEmpty()) return null;
        String all = "Mods that refuse this connection:\n" + String.join("\n", lines);
        LOG.info("The {} is refused. {}", ofServer ? "server" : "client", all);
        return all;
    }

    private static final int OTHERS = 5;

    private static String line(String name, String here, String there, boolean ofServer) {
        return name + ": server " + version(ofServer ? there : here) + ", client " + version(ofServer ? here : there);
    }

    private static String version(String version) {
        return version == null ? "does not have it" : version.isEmpty() ? "without a version" : version;
    }
}
