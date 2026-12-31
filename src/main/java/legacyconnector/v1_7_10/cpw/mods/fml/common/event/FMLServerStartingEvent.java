package legacyconnector.v1_7_10.cpw.mods.fml.common.event;

import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.net.minecraft.command.ICommand;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CommandBridge1710;

public class FMLServerStartingEvent extends FMLStateEvent {
    private final MinecraftServer server;

    public FMLServerStartingEvent(MinecraftServer server) {
        this.server = server;
        legacyconnector.v1_7_10.net.minecraft.command.CommandHandler.mcc$flushPending(server);
    }

    public MinecraftServer getServer() {
        return server;
    }

    /** Into the server's own handler, where mods look commands up; that gives it to the game ({@link CommandBridge1710}). */
    public void registerServerCommand(ICommand command) {
        legacyconnector.v1_7_10.net.minecraft.command.CommandHandler.mcc$register(server, command);
    }

    @Override
    public legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.ModState getModState() {
        return legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.ModState.AVAILABLE;
    }
}
