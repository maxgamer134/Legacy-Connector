package legacyconnector.v1_12_2.net.minecraft.client.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackListEntry;
import legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackListEntryFound;
import legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository;

/**
 * The resource packs screen; displaying it shows the game's pack selection screen (choosing packs applies them, as the options screen does).
 * Its lists are the repository's available and selected packs. A mod's subclass is shown as the legacy screen it is, with 1.12.2's two lists.
 */
public class GuiScreenResourcePacks extends GuiScreen {
    private final GuiScreen parentScreen;
    private List<ResourcePackListEntry> availableResourcePacks;
    private List<ResourcePackListEntry> selectedResourcePacks;
    private GuiResourcePackAvailable availableResourcePacksList;
    private GuiResourcePackSelected selectedResourcePacksList;
    private boolean changed;

    public GuiScreenResourcePacks(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    private void mcc$fill() {
        if (availableResourcePacks != null) return;
        var repository = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourcePackRepository();
        availableResourcePacks = new ArrayList<>();
        selectedResourcePacks = new ArrayList<>();
        List<ResourcePackRepository.Entry> selected = repository.getRepositoryEntries();
        for (var e : repository.getRepositoryEntriesAll()) {
            if (!selected.contains(e)) availableResourcePacks.add(new ResourcePackListEntryFound(this, e));
        }
        for (int i = selected.size() - 1; i >= 0; i--) selectedResourcePacks.add(new ResourcePackListEntryFound(this, selected.get(i)));
    }

    @Override
    public void initGui() {
        buttonList.add(new GuiOptionButton(2, width / 2 - 154, height - 48, I18n.format("resourcePack.openFolder")));
        buttonList.add(new GuiOptionButton(1, width / 2 + 4, height - 48, I18n.format("gui.done")));
        if (!changed) {
            availableResourcePacks = null;
            mc.getResourcePackRepository().updateRepositoryEntriesAll();
            mcc$fill();
            selectedResourcePacks.add(new legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackListEntryDefault(this));
        }
        availableResourcePacksList = new GuiResourcePackAvailable(mc, 200, height, availableResourcePacks);
        availableResourcePacksList.setSlotXBoundsFromLeft(width / 2 - 204);
        availableResourcePacksList.registerScrollButtons(7, 8);
        selectedResourcePacksList = new GuiResourcePackSelected(mc, 200, height, selectedResourcePacks);
        selectedResourcePacksList.setSlotXBoundsFromLeft(width / 2 + 4);
        selectedResourcePacksList.registerScrollButtons(7, 8);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        // a subclass with lists of its own never ran initGui here; 1.12.2 threw a NullPointerException it had to catch
        if (availableResourcePacksList == null) return;
        selectedResourcePacksList.handleMouseInput();
        availableResourcePacksList.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (availableResourcePacksList == null) return;
        availableResourcePacksList.mouseClicked(mouseX, mouseY, mouseButton);
        selectedResourcePacksList.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) return;
        if (button.id == 2) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.openFile(mc.getResourcePackRepository().getDirResourcepacks());
        } else if (button.id == 1) {
            if (changed) {
                List<ResourcePackRepository.Entry> chosen = new ArrayList<>();
                for (ResourcePackListEntry entry : selectedResourcePacks) {
                    if (entry instanceof ResourcePackListEntryFound found) chosen.add(0, found.getResourcePackEntry());
                }
                mc.getResourcePackRepository().setRepositories(chosen); // writes the options and reloads the resources too, unless the list is a mod's own
                if (mc.getResourcePackRepository().mcc$own()) mc.refreshResources();
            }
            mc.displayGuiScreen(parentScreen);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawBackground(0);
        if (availableResourcePacksList != null) {
            availableResourcePacksList.drawScreen(mouseX, mouseY, partialTicks);
            selectedResourcePacksList.drawScreen(mouseX, mouseY, partialTicks);
        }
        drawCenteredString(fontRenderer, I18n.format("resourcePack.title"), width / 2, 16, 0xFFFFFF);
        drawCenteredString(fontRenderer, I18n.format("resourcePack.folderInfo"), width / 2 - 77, height - 26, 0x808080);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    public boolean hasResourcePackEntry(ResourcePackListEntry entry) {
        return getSelectedResourcePacks().contains(entry);
    }

    public List<ResourcePackListEntry> getListContaining(ResourcePackListEntry entry) {
        return hasResourcePackEntry(entry) ? getSelectedResourcePacks() : getAvailableResourcePacks();
    }

    public List<ResourcePackListEntry> getAvailableResourcePacks() {
        mcc$fill();
        return availableResourcePacks;
    }

    public List<ResourcePackListEntry> getSelectedResourcePacks() {
        mcc$fill();
        return selectedResourcePacks;
    }

    public void markChanged() {
        changed = true;
    }

    /** The game's screen doing the same job (not a 1.12 method); null while a mod's own list of packs is in use, which only this screen shows. */
    public net.minecraft.client.gui.screens.Screen mcc$modern(net.minecraft.client.gui.screens.Screen parent) {
        if (legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourcePackRepository().mcc$own()) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return new net.minecraft.client.gui.screens.packs.PackSelectionScreen(mc.getResourcePackRepository(), repo -> {
            mc.options.updateResourcePacks(repo);
            if (parentScreen != null) legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(parentScreen);
            else mc.setScreen(parent);
        }, mc.getResourcePackDirectory(), net.minecraft.network.chat.Component.translatable("resourcePack.title"));
    }
}
