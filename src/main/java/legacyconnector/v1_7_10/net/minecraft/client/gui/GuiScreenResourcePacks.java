package legacyconnector.v1_7_10.net.minecraft.client.gui;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackListEntry;
import legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackListEntryDefault;
import legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackListEntryFound;
import legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackRepository;

/**
 * 1.7.10's resource packs screen; displaying it opens the game's own pack selection (see ClientGui). A mod's subclass is shown as the legacy screen
 * it is, with 1.7.10's two lists.
 */
public class GuiScreenResourcePacks extends GuiScreen {
    protected GuiScreen field_146965_f;
    private List field_146966_g;
    private List field_146969_h;
    private GuiResourcePackAvailable field_146970_i;
    private GuiResourcePackSelected field_146967_r;

    public GuiScreenResourcePacks(GuiScreen parent) {
        this.field_146965_f = parent;
    }

    public GuiScreen mcc$parent() {
        return field_146965_f;
    }

    @Override
    public void initGui() {
        buttonList.add(new GuiOptionButton(2, width / 2 - 154, height - 48, I18n.format("resourcePack.openFolder")));
        buttonList.add(new GuiOptionButton(1, width / 2 + 4, height - 48, I18n.format("gui.done")));
        field_146966_g = new ArrayList();
        field_146969_h = new ArrayList();
        ResourcePackRepository repository = mc.getResourcePackRepository();
        repository.updateRepositoryEntriesAll();
        List available = new ArrayList(repository.getRepositoryEntriesAll());
        List selected = repository.getRepositoryEntries();
        available.removeAll(selected);
        for (Object entry : available) field_146966_g.add(new ResourcePackListEntryFound(this, (ResourcePackRepository.Entry) entry));
        for (int i = selected.size() - 1; i >= 0; i--) field_146969_h.add(new ResourcePackListEntryFound(this, (ResourcePackRepository.Entry) selected.get(i)));
        field_146969_h.add(new ResourcePackListEntryDefault(this));
        field_146970_i = new GuiResourcePackAvailable(mc, 200, height, field_146966_g);
        field_146970_i.setSlotXBoundsFromLeft(width / 2 - 4 - 200);
        field_146970_i.registerScrollButtons(7, 8);
        field_146967_r = new GuiResourcePackSelected(mc, 200, height, field_146969_h);
        field_146967_r.setSlotXBoundsFromLeft(width / 2 + 4);
        field_146967_r.registerScrollButtons(7, 8);
    }

    /** Whether the pack is among the chosen ones. */
    public boolean hasResourcePackEntry(ResourcePackListEntry entry) {
        return field_146969_h.contains(entry);
    }

    /** The list the pack is in. */
    public List func_146962_b(ResourcePackListEntry entry) {
        return hasResourcePackEntry(entry) ? field_146969_h : field_146966_g;
    }

    public List func_146964_g() {
        return field_146966_g;
    }

    public List func_146963_h() {
        return field_146969_h;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == 2) {
            net.minecraft.util.Util.getPlatform().openFile(mc.getResourcePackRepository().getDirResourcepacks());
        } else if (button.id == 1) {
            List chosen = new ArrayList();
            for (Object entry : field_146969_h) if (entry instanceof ResourcePackListEntryFound found) chosen.add(0, found.func_148318_i());
            mc.getResourcePackRepository().func_148527_a(chosen);
            // writes the options and reloads the resources; packs of a mod's own are not in the options, so they need the reload asked for
            var game = net.minecraft.client.Minecraft.getInstance();
            game.options.updateResourcePacks(game.getResourcePackRepository());
            if (!mc.getResourcePackRepository().mcc$modEntryPacks().isEmpty()) mc.refreshResources();
            mc.displayGuiScreen(field_146965_f);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        // a subclass with lists of its own never ran initGui here
        if (field_146970_i == null) return;
        field_146970_i.func_148179_a(mouseX, mouseY, button);
        field_146967_r.func_148179_a(mouseX, mouseY, button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawBackground(0);
        if (field_146970_i != null) {
            field_146970_i.drawScreen(mouseX, mouseY, partialTicks);
            field_146967_r.drawScreen(mouseX, mouseY, partialTicks);
        }
        drawCenteredString(fontRendererObj, I18n.format("resourcePack.title"), width / 2, 16, 0xFFFFFF);
        drawCenteredString(fontRendererObj, I18n.format("resourcePack.folderInfo"), width / 2 - 77, height - 26, 0x808080);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
