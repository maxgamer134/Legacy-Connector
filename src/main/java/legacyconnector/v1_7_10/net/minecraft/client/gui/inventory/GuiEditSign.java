package legacyconnector.v1_7_10.net.minecraft.client.gui.inventory;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign;

/**
 * 1.7.10's sign editing screen. GuiOpenEvent names the modern sign editor by this class, with the sign it edits: mods cancel it and write the lines
 * themselves, or put a subclass in its place. Shown itself (a mod's own sign or subclass) it edits four lines of up to 15 characters and sends them when it closes.
 */
public class GuiEditSign extends GuiScreen {
    private TileEntitySign tileSign;
    private int updateCounter;
    private int editLine;
    private GuiButton doneBtn;

    public GuiEditSign(TileEntitySign sign) {
        this.tileSign = sign;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        doneBtn = new GuiButton(0, width / 2 - 100, height / 4 + 120, I18n.format("gui.done"));
        buttonList.add(doneBtn);
        if (tileSign != null) tileSign.setEditable(false);
    }

    @Override
    public void onGuiClosed() {
        if (tileSign == null) return;
        new legacyconnector.v1_7_10.net.minecraft.network.play.client.C12PacketUpdateSign(tileSign.xCoord, tileSign.yCoord, tileSign.zCoord, tileSign.signText).mcc$sendToServer();
        tileSign.setEditable(true);
    }

    @Override
    public void updateScreen() {
        ++updateCounter;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled || button.id != 0) return;
        if (tileSign != null) tileSign.markDirty();
        mc.displayGuiScreen(null);
    }

    @Override
    protected void keyTyped(char typed, int keyCode) {
        if (tileSign == null) return;
        if (keyCode == 200) editLine = editLine - 1 & 3;
        if (keyCode == 208 || keyCode == 28 || keyCode == 156) editLine = editLine + 1 & 3;
        String line = tileSign.signText[editLine] == null ? "" : tileSign.signText[editLine];
        if (keyCode == 14 && !line.isEmpty()) line = line.substring(0, line.length() - 1);
        if (typed >= ' ' && typed != 127 && typed != 167 && line.length() < 15) line = line + typed;
        tileSign.signText[editLine] = line;
        if (keyCode == 1) actionPerformed(doneBtn);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, I18n.format("sign.edit"), width / 2, 40, 16777215);
        int left = width / 2 - 50;
        int top = 70;
        mcc$box(left - 2, top - 2, left + 102, top + 42, 0xFF9C7B4A);
        mcc$box(left, top, left + 100, top + 40, 0xFFB8945F);
        if (tileSign != null) {
            for (int i = 0; i < 4; i++) {
                String line = tileSign.signText[i] == null ? "" : tileSign.signText[i];
                if (i == editLine && updateCounter / 6 % 2 == 0) line = "> " + line + " <";
                fontRendererObj.drawString(line, width / 2 - fontRendererObj.getStringWidth(line) / 2, top + 1 + i * 10, 0);
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
