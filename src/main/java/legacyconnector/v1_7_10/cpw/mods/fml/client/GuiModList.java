package legacyconnector.v1_7_10.cpw.mods.fml.client;

import java.util.ArrayList;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;

/**
 * FML's mod list. The game's own button opens NeoForge's list instead (see ClientGui); this screen is what a mod's better mod list builds on: it
 * calls {@code initGui} and {@code drawScreen} here and reads and moves the private state by reflection.
 */
public class GuiModList extends GuiScreen {
    protected GuiScreen mainMenu;
    private GuiSlotModList modList;
    private int selected = -1;
    private ModContainer selectedMod;
    private int listWidth;
    private ArrayList<ModContainer> mods = new ArrayList<>();
    private GuiButton configModButton;
    private GuiButton disableModButton;

    public GuiModList(GuiScreen mainMenu) {
        this.mainMenu = mainMenu;
        // child mods are listed with their parent, as FML did
        for (ModContainer mod : Loader.instance().getModList()) {
            ModMetadata metadata = mod.getMetadata();
            if (metadata != null && metadata.parentMod == null && metadata.parent != null && !metadata.parent.isEmpty()) {
                ModContainer parent = Loader.instance().getIndexedModList().get(metadata.parent);
                if (parent != null && parent != mod && parent.getMetadata() != null) {
                    metadata.parentMod = parent;
                    if (!parent.getMetadata().childMods.contains(mod)) parent.getMetadata().childMods.add(mod);
                    continue;
                }
            } else if (metadata != null && metadata.parentMod != null) {
                continue;
            }
            mods.add(mod);
        }
    }

    public GuiScreen mcc$parent() {
        return mainMenu;
    }

    /** The list and FML's three buttons (the two for a mod show once one is selected); a coremod's hook at the end adds its own. */
    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        for (ModContainer mod : mods) {
            listWidth = Math.max(listWidth, fontRendererObj.getStringWidth(mod.getName()) + 10);
            listWidth = Math.max(listWidth, fontRendererObj.getStringWidth(mod.getVersion()) + 10);
        }
        listWidth = Math.min(listWidth, 150);
        buttonList.add(new GuiButton(6, width / 2 - 75, height - 38, I18n.format("gui.done")));
        configModButton = new GuiButton(20, 10, height - 60, listWidth, 20, "Config");
        disableModButton = new GuiButton(21, 10, height - 38, listWidth, 20, "Disable");
        configModButton.visible = disableModButton.visible = selectedMod != null;
        buttonList.add(configModButton);
        buttonList.add(disableModButton);
        modList = new GuiSlotModList(this, mods, listWidth);
        modList.registerScrollButtons(buttonList, 7, 8);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.MOD_LIST.listed()) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.Client.modList(this);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.enabled && button.id == 6) {
            mc.displayGuiScreen(mainMenu);
            return;
        }
        if (button.enabled && button.id == 20 && selectedMod != null) {
            openConfig(selectedMod);
            return;
        }
        super.actionPerformed(button);
    }

    private void openConfig(ModContainer mod) {
        try {
            IModGuiFactory factory = FMLClientHandler.instance().getGuiFactoryFor(mod);
            mc.displayGuiScreen((GuiScreen) factory.mainConfigGuiClass().getConstructor(GuiScreen.class).newInstance(this));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").error("There was a critical issue trying to build the config GUI for {}", mod.getModId(), e);
        }
    }

    /** Writes a line of a mod's description; the place of the next one. */
    public int drawLine(String line, int offset, int shifty) {
        fontRendererObj.drawString(line, offset, shifty, 0xd7edea);
        return shifty + 10;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (modList != null) modList.drawScreen(mouseX, mouseY, partialTicks);
        drawCenteredString(fontRendererObj, "Mod List", width / 2, 16, 0xFFFFFF);
        int offset = listWidth + 20;
        if (selectedMod == null) {
            if (configModButton != null) configModButton.visible = disableModButton.visible = false;
        } else if (selectedMod.getMetadata() != null && !selectedMod.getMetadata().autogenerated) {
            drawDescribed(selectedMod, selectedMod.getMetadata(), offset);
        } else {
            int centre = (listWidth + width) / 2;
            drawCenteredString(fontRendererObj, selectedMod.getName(), centre, 35, 0xFFFFFF);
            drawCenteredString(fontRendererObj, "Version: " + selectedMod.getVersion(), centre, 45, 0xFFFFFF);
            drawCenteredString(fontRendererObj, "Mod State: " + Loader.instance().getModState(selectedMod), centre, 55, 0xFFFFFF);
            drawCenteredString(fontRendererObj, "No mod information found", centre, 65, 0xDDDDDD);
            drawCenteredString(fontRendererObj, "Ask your mod author to provide a mod mcmod.info file", centre, 75, 0xDDDDDD);
            if (configModButton != null) configModButton.visible = disableModButton.visible = false;
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawDescribed(ModContainer mod, ModMetadata metadata, int offset) {
        if (configModButton != null) {
            configModButton.visible = disableModButton.visible = true;
            disableModButton.enabled = false; // mods cannot be switched off while the game runs
            IModGuiFactory factory = FMLClientHandler.instance().getGuiFactoryFor(mod);
            configModButton.enabled = factory != null && factory.mainConfigGuiClass() != null;
        }
        int y = 35;
        if (metadata.logoFile != null && !metadata.logoFile.isEmpty()) {
            y += org.kylebeep.legacyconnector.v1_7_10.client.ModLogos.draw(mod.getSource(), metadata.logoFile, offset, 32);
        }
        fontRendererObj.drawStringWithShadow(String.valueOf(metadata.name), offset, y, 0xFFFFFF);
        y += 12;
        y = drawLine("Version: " + mod.getDisplayVersion() + " (" + mod.getVersion() + ")", offset, y);
        y = drawLine("Mod ID: '" + mod.getModId() + "' Mod State: " + Loader.instance().getModState(mod), offset, y);
        if (metadata.credits != null && !metadata.credits.isEmpty()) y = drawLine("Credits: " + metadata.credits, offset, y);
        y = drawLine("Authors: " + metadata.getAuthorList(), offset, y);
        y = drawLine("URL: " + metadata.url, offset, y);
        y = drawLine(metadata.childMods.isEmpty() ? "No child mods for this mod" : "Child mods: " + metadata.getChildModList(), offset, y);
        int rightSide = width - offset - 20;
        if (rightSide > 20 && metadata.description != null) fontRendererObj.drawSplitString(metadata.description, offset, y + 10, rightSide, 0xDDDDDD);
    }

    Minecraft getMinecraftInstance() {
        return mc;
    }

    FontRenderer getFontRenderer() {
        return fontRendererObj;
    }

    public void selectModIndex(int index) {
        selected = index;
        selectedMod = index >= 0 && index < mods.size() ? mods.get(index) : null;
    }

    public boolean modIndexSelected(int index) {
        return index == selected;
    }
}
