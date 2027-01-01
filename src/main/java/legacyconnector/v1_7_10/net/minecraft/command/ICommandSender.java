package legacyconnector.v1_7_10.net.minecraft.command;

import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;

public interface ICommandSender {
    String getCommandSenderName();

    /** New in 1.7: a mod's own sender for an older version has only the plain name. */
    default IChatComponent getFormattedCommandSenderName() {
        return new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(getCommandSenderName());
    }

    void addChatMessage(IChatComponent message);

    boolean canCommandSenderUseCommand(int permissionLevel, String command);

    ChunkCoordinates getPlayerCoordinates();

    /** New in 1.6: a mod's own sender for an older version names no world, its commands ran for the server's first one. */
    default World getEntityWorld() {
        var server = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.getServer();
        return server == null ? null : server.getEntityWorld();
    }

    /** 1.4.7: the text of a translation key, formatted with the arguments, in the sender's language. */
    default String translateString(String key, Object... args) {
        return legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocalFormatted(key, args);
    }
}
