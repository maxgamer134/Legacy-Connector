package legacyconnector.v1_12_2.net.minecraft.client.gui;

/** The end poem and credits. Displaying it shows the modern credits screen, which runs {@code onFinished} when it closes. */
public class GuiWinGame extends GuiScreen {
    /** The credits' lines (mods add theirs by reflection; the modern credits screen reads its own file). */
    private java.util.List<String> lines = new java.util.ArrayList<>();
    private final boolean poem;
    private final Runnable onFinished;

    /** 1.8: the poem and the credits as after the End; closing it asks the server to bring the player back, when there is a player. */
    public GuiWinGame() {
        this(true, GuiWinGame::backToWorld);
    }

    private static void backToWorld() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(
                    net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        }
        mc.setScreen(null);
    }

    public GuiWinGame(boolean poemIn, Runnable onFinishedIn) {
        this.poem = poemIn;
        this.onFinished = onFinishedIn;
    }

    /** The modern credits screen this one stands for. */
    public net.minecraft.client.gui.screens.Screen mcc$modern() {
        return new net.minecraft.client.gui.screens.WinScreen(poem, this::sendRespawnPacket);
    }

    /** At its end or at escape: what is to be done then, and no screen any more. */
    private void sendRespawnPacket() {
        if (onFinished != null) onFinished.run();
        net.minecraft.client.Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }
}
