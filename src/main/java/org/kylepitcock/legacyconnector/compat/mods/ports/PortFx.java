package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.kylepitcock.legacyconnector.core.network.LegacyNetwork;
import org.kylepitcock.legacyconnector.core.network.LegacyPayload;
import org.slf4j.LoggerFactory;

/**
 * A mod's own client effects (its particle classes) asked for by its server code. In 1.7.10 such a call either did nothing (a client-only
 * branch inside a server-only one) or reached into the client world from the server thread; a port fix sends it here instead. Each
 * effect is queued for the level and sent at the end of the level tick, one packet per player within {@link #RANGE} blocks, and played on
 * the client by the handler registered under its key. Only registered keys are played: the server cannot make a client run anything else.
 */
public final class PortFx {
    /** Spawns one effect on the client (client thread). */
    @FunctionalInterface
    public interface Handler {
        void spawn(String name, double x, double y, double z, double vx, double vy, double vz);
    }

    private record Fx(String key, String name, double x, double y, double z, double vx, double vy, double vz) {}

    private static final String FAMILY = "portfx";
    private static final double RANGE = 64.0;
    /** Per level and tick: a mod in a loop cannot build an unbounded packet. */
    private static final int MAX_PER_TICK = 4096;
    private static final Map<String, Handler> HANDLERS = new ConcurrentHashMap<>();
    private static final Map<ServerLevel, List<Fx>> PENDING = new ConcurrentHashMap<>();
    private static final AtomicInteger FAILURES = new AtomicInteger();
    private static volatile boolean installed;

    private PortFx() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        // a lambda, so the hook class (and the shim classes it names) loads only when an effect arrives
        HANDLERS.put(ShadowWorldHooks.FX_KEY, (name, x, y, z, vx, vy, vz) -> ShadowWorldHooks.clientFx(name, x, y, z, vx, vy, vz));
        LegacyNetwork.registerReceiver(FAMILY, (payload, context) -> {
            if (!context.flow().isClientbound()) return;
            Handler handler = HANDLERS.get(payload.channel());
            if (handler == null) return;
            List<Fx> effects = decode(payload.channel(), payload.data());
            if (!effects.isEmpty()) context.enqueueWork(() -> play(handler, effects));
        });
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) flush(level);
        });
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) PENDING.remove(level);
        });
    }

    /** Server side: queues the effect for the players near it (server thread). */
    public static void send(ServerLevel level, String key, String name, double x, double y, double z, double vx, double vy, double vz) {
        if (level == null || key == null || name == null || !level.getServer().isSameThread()) return;
        List<Fx> pending = PENDING.computeIfAbsent(level, k -> new ArrayList<>());
        if (pending.size() < MAX_PER_TICK) pending.add(new Fx(key, name, x, y, z, vx, vy, vz));
    }

    private static void flush(ServerLevel level) {
        List<Fx> pending = PENDING.remove(level);
        if (pending == null || pending.isEmpty()) return;
        for (ServerPlayer player : level.players()) {
            Map<String, List<Fx>> byKey = new LinkedHashMap<>();
            for (Fx fx : pending) {
                if (player.distanceToSqr(fx.x, fx.y, fx.z) <= RANGE * RANGE) byKey.computeIfAbsent(fx.key, k -> new ArrayList<>()).add(fx);
            }
            byKey.forEach((key, effects) -> PacketDistributor.sendToPlayer(player, new LegacyPayload(FAMILY, key, 0, encode(effects))));
        }
    }

    static byte[] encode(List<Fx> effects) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(effects.size() * 64);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(effects.size());
            for (Fx fx : effects) {
                out.writeUTF(fx.name);
                out.writeDouble(fx.x);
                out.writeDouble(fx.y);
                out.writeDouble(fx.z);
                out.writeDouble(fx.vx);
                out.writeDouble(fx.vy);
                out.writeDouble(fx.vz);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e); // a byte array stream does not fail
        }
        return bytes.toByteArray();
    }

    static List<Fx> decode(String key, byte[] data) {
        List<Fx> out = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int n = in.readInt();
            if (n < 0 || n > MAX_PER_TICK) return out;
            for (int i = 0; i < n; i++) {
                out.add(new Fx(key, in.readUTF(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble()));
            }
        } catch (IOException e) {
            failed(e);
            out.clear();
        }
        return out;
    }

    private static void play(Handler handler, List<Fx> effects) {
        for (Fx fx : effects) {
            try {
                handler.spawn(fx.name, fx.x, fx.y, fx.z, fx.vx, fx.vy, fx.vz);
            } catch (RuntimeException | LinkageError e) {
                failed(e);
                return;
            }
        }
    }

    private static void failed(Throwable e) {
        if (FAILURES.incrementAndGet() <= 5) LoggerFactory.getLogger("LegacyConnector/PortFx").warn("A mod's client effect could not be played: {}", e.toString());
    }
}
