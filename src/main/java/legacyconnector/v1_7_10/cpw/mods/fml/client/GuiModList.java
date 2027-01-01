package legacyconnector.v1_7_10.cpw.mods.fml.client;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;

/** FML's mod list; displaying it opens NeoForge's mod list (see ClientGui). Mods subclass it for their own mod lists. */
public class GuiModList extends GuiScreen {
    protected GuiScreen mainMenu;
    // FML's list state (mods read and set it by reflection to add entries or pick a mod; the screen shown is NeoForge's list)
    private java.util.ArrayList<legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> mods =
            new java.util.ArrayList<>(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getModList());
    private Object modList;
    private int selected = -1;
    private legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer selectedMod;
    private int listWidth;
    private GuiButton configModButton;
    private GuiButton disableModButton;

    public GuiModList(GuiScreen mainMenu) {
        this.mainMenu = mainMenu;
    }

    public GuiScreen mcc$parent() {
        return mainMenu;
    }

    /** FML's three buttons (the two for a mod show once one is selected); a coremod's hook at the end adds its own. */
    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        for (var mod : mods) {
            listWidth = Math.max(listWidth, fontRendererObj.getStringWidth(mod.getName()) + 10);
            listWidth = Math.max(listWidth, fontRendererObj.getStringWidth(mod.getVersion()) + 10);
        }
        listWidth = Math.min(listWidth, 150);
        buttonList.add(new GuiButton(6, width / 2 - 75, height - 38, legacyconnector.v1_7_10.net.minecraft.client.resources.I18n.format("gui.done")));
        configModButton = new GuiButton(20, 10, height - 60, listWidth, 20, "Config");
        disableModButton = new GuiButton(21, 10, height - 38, listWidth, 20, "Disable");
        configModButton.visible = disableModButton.visible = selectedMod != null;
        buttonList.add(configModButton);
        buttonList.add(disableModButton);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.MOD_LIST.listed()) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.modList(this);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.enabled && button.id == 6) mc.displayGuiScreen(mainMenu);
        else super.actionPerformed(button);
    }

    /** Writes a line of a mod's description; the place of the next one. */
    public int drawLine(String line, int offset, int shifty) {
        fontRendererObj.drawString(line, offset, shifty, 0xd7edea);
        return shifty + 10;
    }
}
