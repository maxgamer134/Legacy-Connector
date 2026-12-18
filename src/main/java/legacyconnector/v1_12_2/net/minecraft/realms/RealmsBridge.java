package legacyconnector.v1_12_2.net.minecraft.realms;

import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenRealmsProxy;

/** 1.12's way into Realms from a title screen (custom main menus have a Realms button); the Realms client is the modern game's. */
public class RealmsBridge extends RealmsScreen {
    public RealmsBridge() {
    }

    /** Opens the Realms screen, returning to {@code parent} when it closes (1.12 loaded the Realms main screen by reflection). */
    public void switchToRealms(GuiScreen parent) {
        try {
            Client.open(parent);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Realms").warn("Could not open Realms", e);
        }
    }

    /** The client-only part (a dedicated server never loads it). */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Client {
        static void open(GuiScreen parent) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var back = parent == null ? mc.screen : org.kylepitcock.legacyconnector.v1_12_2.client.ClientGui1122.host(parent);
            mc.setScreen(new com.mojang.realmsclient.RealmsMainScreen(back));
        }
    }

    /** 1.12 answered null when the Realms notifications could not be shown; the modern title screen shows its own. */
    public GuiScreenRealmsProxy getNotificationScreen(GuiScreen parent) {
        return null;
    }
}
