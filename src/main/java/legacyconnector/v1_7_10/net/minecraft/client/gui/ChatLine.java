package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;

/** One line of the chat window: its text, the tick it was added and the id a mod gave it (0 for none). */
public class ChatLine {
    private int updateCounterCreated;
    private final IChatComponent lineString;
    private final int chatLineID;

    public ChatLine(int updateCounter, IChatComponent text, int id) {
        this.lineString = text;
        this.updateCounterCreated = updateCounter;
        this.chatLineID = id;
    }

    /** 1.2.5's line: a plain text of age 0. */
    public ChatLine(String text) {
        this(mcc$now(), text == null ? null : new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(text), 0);
    }

    /** The HUD's tick counter, 0 where there is no game (a server, a test). */
    private static int mcc$now() {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER) return 0;
        return Client.ticks();
    }

    private static final class Client {
        static int ticks() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null || mc.gui == null ? 0 : mc.gui.getGuiTicks();
        }
    }

    /** 1.2.5 counted a line's age up each tick where later versions keep the tick it was made. */
    public int mcc$age() {
        return mcc$now() - updateCounterCreated;
    }

    public void mcc$age(int age) {
        updateCounterCreated = mcc$now() - age;
    }

    public IChatComponent getChatComponent() {
        return lineString;
    }

    public int getUpdatedCounter() {
        return updateCounterCreated;
    }

    public int getChatLineID() {
        return chatLineID;
    }
}
