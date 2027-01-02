package legacyconnector.vb1_7_3.net.minecraft.src;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.ServerPlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.network.packet.Packet;
import legacyconnector.vb1_7_3.net.minecraft.server.MinecraftServer;
import legacyconnector.vb1_7_3.net.minecraft.server.command.CommandOutput;
import legacyconnector.vb1_7_3.net.minecraft.server.command.ServerCommandHandler;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import org.kylebeep.legacyconnector.vb1_7_3.ModLoaderMpB173;

/**
 * ModLoaderMP's static API. Packets go between a server and the clients that joined it. A single player game has no such connection: there a
 * packet gets the mod's id and ends here, as it did in ModLoaderMP before a server had answered. The entity tracker registrations are not
 * declared (the native server tracks a mod's entities by itself).
 */
public final class ModLoaderMp {
    public static final String NAME = "ModLoaderMP";
    public static final String VERSION = "1.7.3";
    private static final int OWN_ID = "ModLoaderMP".hashCode();
    private static final int MOD_CHECK = 0, SEND_KEY = 1, TILE_ENTITY = 1;
    private static final Map<Integer, BaseModMp> guiModMap = new HashMap<>();
    /** A server with mods has answered: before that the client sends nothing. */
    private static boolean packet230Received;

    private ModLoaderMp() {}

    /** Both started ModLoaderMP's own set-up; the layer does that itself, so a mod's call has nothing to do. */
    public static void InitModLoaderMp() {}

    public static void Init() {}

    public static void Log(String message) {
        System.out.println(message);
        ModLoader.getLogger().fine(message);
    }

    private static boolean missing(BaseModMp mod, String method) {
        if (mod != null) return false;
        var error = new IllegalArgumentException("baseModMp cannot be null.");
        ModLoader.getLogger().throwing("ModLoaderMp", method, error);
        ModLoader.ThrowException("baseModMp cannot be null.", error);
        return true;
    }

    private static void eachMod(Consumer<BaseModMp> action) {
        for (BaseMod mod : ModLoader.getLoadedMods()) if (mod instanceof BaseModMp mp) action.accept(mp);
    }

    private static BaseModMp mod(int id) {
        for (BaseMod mod : ModLoader.getLoadedMods()) if (mod instanceof BaseModMp mp && mp.getId() == id) return mp;
        return null;
    }

    /** The first loaded mod of that class, or null. */
    public static BaseModMp GetModInstance(Class<?> type) {
        for (BaseMod mod : ModLoader.getLoadedMods()) if (mod instanceof BaseModMp mp && type.isInstance(mp)) return mp;
        return null;
    }

    // ------------------------------------------------------------------------------------------------------------ screens

    /** The mod whose {@code HandleGUI} makes the client's screen when a server opens this id ({@code ModLoader.OpenGUI(player, id, ...)}). */
    public static synchronized void RegisterGUI(BaseModMp mod, int id) {
        if (guiModMap.containsKey(id)) Log("RegisterGUI error: inventoryType already registered.");
        else guiModMap.put(id, mod);
    }

    /** The screen of the mod that registered the id; null for an id nobody has, or a mod that makes none. */
    public static legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen mcc$screen(int id) {
        BaseModMp mod;
        synchronized (ModLoaderMp.class) { mod = guiModMap.get(id); }
        return mod == null ? null : mod.HandleGUI(id);
    }

    // ------------------------------------------------------------------------------------------------------------ sending

    /** A client's packet to its server. */
    public static void SendPacket(BaseModMp mod, Packet230ModLoader packet) {
        if (missing(mod, "SendPacket")) return;
        packet.modId = mod.getId();
        toServer(packet);
    }

    private static void toServer(Packet230ModLoader packet) { if (packet230Received) ModLoaderMpB173.toServer(packet); }

    /** The client left the server that had answered. */
    public static void mcc$left() { packet230Received = false; }

    /** A client's key press, which the server's {@code HandleSendKey} gets. */
    public static void SendKey(BaseModMp mod, int key) {
        if (missing(mod, "SendKey")) return;
        var packet = new Packet230ModLoader();
        packet.modId = OWN_ID;
        packet.packetType = SEND_KEY;
        packet.dataInt = new int[] {mod.getId(), key};
        toServer(packet);
    }

    /** A server's packet to every player. */
    public static void SendPacketToAll(BaseModMp mod, Packet230ModLoader packet) {
        if (missing(mod, "SendPacketToAll")) return;
        packet.modId = mod.getId();
        MinecraftServer.mcc$instance().playerManager.sendToAll(packet);
    }

    /** A server's packet to one player. */
    public static void SendPacketTo(BaseModMp mod, ServerPlayerEntity player, Packet230ModLoader packet) {
        if (missing(mod, "SendPacketTo")) return;
        packet.modId = mod.getId();
        player.networkHandler.sendPacket(packet);
    }

    /** What a tile entity's {@code createUpdatePacket} answers: the client's {@code HandleTileEntityPacket} gets it. */
    public static Packet GetTileEntityPacket(BaseModMp mod, int x, int y, int z, int type, int[] ints, float[] floats, String[] strings) {
        var packet = new Packet230ModLoader();
        packet.modId = OWN_ID;
        packet.packetType = TILE_ENTITY;
        packet.worldPacket = true;
        int[] data = new int[5 + (ints == null ? 0 : ints.length)];
        data[0] = mod.getId();
        data[1] = x;
        data[2] = y;
        data[3] = z;
        data[4] = type;
        if (ints != null) System.arraycopy(ints, 0, data, 5, ints.length);
        packet.dataInt = data;
        packet.dataFloat = floats;
        packet.dataString = strings;
        return packet;
    }

    public static void SendTileEntityPacket(legacyconnector.vb1_7_3.net.minecraft.block.entity.BlockEntity tile) {
        Packet packet = tile.createUpdatePacket();
        if (packet != null) MinecraftServer.mcc$instance().playerManager.sendToAll(packet);
    }

    public static void sendChatToAll(String name, String message) { sendChatToAll(name + ": " + message); }

    public static void sendChatToAll(String message) { chat(message, false); }

    public static void sendChatToOps(String name, String message) { sendChatToOps("\u00a77(" + name + ": " + message + ")"); }

    public static void sendChatToOps(String message) { chat(message, true); }

    private static void chat(String message, boolean operators) {
        var manager = MinecraftServer.mcc$instance().playerManager;
        for (Object object : java.util.List.copyOf(manager.players)) {
            var player = (ServerPlayerEntity) object;
            if (!operators || manager.isOperator(player.name)) player.sendMessage(message);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").info("{}", message);
    }

    public static World GetPlayerWorld(PlayerEntity player) {
        for (World world : MinecraftServer.mcc$get$worlds(MinecraftServer.mcc$instance())) if (world.players.contains(player)) return world;
        return null;
    }

    // ------------------------------------------------------------------------------------------------------------ receiving

    /** On a client. */
    public static void HandleAllPackets(Packet230ModLoader packet) {
        packet230Received = true;
        if (packet.modId != OWN_ID) {
            BaseModMp mod = mod(packet.modId);
            if (mod != null) {
                org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.PACKET, mod.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(mod.getClass()));
                mod.HandlePacket(packet);
            }
            return;
        }
        if (packet.packetType == MOD_CHECK) {
            // the server asks which mods this client has
            var answer = new Packet230ModLoader();
            answer.modId = OWN_ID;
            answer.packetType = MOD_CHECK;
            answer.dataString = ModLoader.getLoadedMods().stream().map(BaseMod::toString).toArray(String[]::new);
            toServer(answer);
        } else if (packet.packetType == TILE_ENTITY) {
            int[] data = packet.dataInt;
            if (data == null || data.length < 5) {
                Log("Bad TileEntityPacket received.");
                return;
            }
            BaseModMp mod = mod(data[0]);
            if (mod != null) mod.HandleTileEntityPacket(data[1], data[2], data[3], data[4], java.util.Arrays.copyOfRange(data, 5, data.length), packet.dataFloat, packet.dataString);
        }
    }

    /** On a server, from a player. */
    public static void HandleAllPackets(Packet230ModLoader packet, ServerPlayerEntity player) {
        if (packet.modId != OWN_ID) {
            BaseModMp mod = mod(packet.modId);
            if (mod != null) {
                org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.PACKET, mod.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(mod.getClass()));
                mod.HandlePacket(packet, player);
            }
        } else if (packet.packetType == MOD_CHECK) {
            // logged only: the original also turned away a player whose mods differed, which the native mod list check has done already
            var names = new java.util.StringJoiner(", ").setEmptyValue("no mods");
            for (String mod : packet.dataString) {
                int at = mod.lastIndexOf("mod_");
                if (at >= 0) names.add(mod.substring(at));
            }
            Log(player.name + " joined with " + names);
        } else if (packet.packetType == SEND_KEY) {
            if (packet.dataInt.length != 2) {
                System.out.println("SendKey packet received with missing data.");
                return;
            }
            BaseModMp mod = mod(packet.dataInt[0]);
            if (mod != null) mod.HandleSendKey(player, packet.dataInt[1]);
        }
    }

    /** A player joined: it is asked for its mods, and each mod is told. */
    public static void HandleAllLogins(ServerPlayerEntity player) {
        var check = new Packet230ModLoader();
        check.modId = OWN_ID;
        check.packetType = MOD_CHECK;
        player.networkHandler.sendPacket(check);
        eachMod(mod -> mod.HandleLogin(player));
    }

    // ------------------------------------------------------------------------------------------------------------ commands

    public static void getCommandInfo(CommandOutput output) { eachMod(mod -> mod.GetCommandInfo(output)); }

    /** Every mod is asked, also after one has answered. */
    public static boolean handleCommand(String command, String username, CommandOutput output, ServerCommandHandler console) {
        boolean handled = false;
        for (BaseMod mod : ModLoader.getLoadedMods())
            if (mod instanceof BaseModMp mp) {
                org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.COMMAND, mp.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(mp.getClass()));
                if (mp.HandleCommand(command, username, output, console)) handled = true;
            }
        return handled;
    }
}
