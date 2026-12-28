package legacyconnector.v1_12_2.net.minecraft.client.gui;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkGeneratorSettings;
import legacyconnector.v1_12_2.org.lwjgl.input.Keyboard;

/** The presets of {@link GuiCustomizeWorldScreen} and the text to share one by. */
public class GuiScreenCustomizePresets extends GuiScreen {
    private static final List<Info> PRESETS = new ArrayList<>();

    private ListPreset list;
    private GuiButton select;
    private GuiTextField export;
    private final GuiCustomizeWorldScreen parent;
    protected String title = "Customize World Presets";
    private String shareText, listText;

    public GuiScreenCustomizePresets(GuiCustomizeWorldScreen parentIn) {
        this.parent = parentIn;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        Keyboard.enableRepeatEvents(true);
        title = I18n.format("createWorld.customize.custom.presets.title");
        shareText = I18n.format("createWorld.customize.presets.share");
        listText = I18n.format("createWorld.customize.presets.list");
        export = new GuiTextField(2, fontRenderer, 50, 40, width - 100, 20);
        export.setMaxStringLength(2000);
        export.setText(parent.saveValues());
        list = new ListPreset();
        select = addButton(new GuiButton(0, width / 2 - 102, height - 27, 100, 20, I18n.format("createWorld.customize.presets.select")));
        addButton(new GuiButton(1, width / 2 + 3, height - 27, 100, 20, I18n.format("gui.cancel")));
        updateButtonValidity();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        export.updateCursorCounter();
        super.updateScreen();
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        list.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws java.io.IOException {
        export.mouseClicked(mouseX, mouseY, mouseButton);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws java.io.IOException {
        if (!export.textboxKeyTyped(typedChar, keyCode)) super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws java.io.IOException {
        if (button.id == 0) parent.loadValues(export.getText());
        else if (button.id != 1) return;
        mc.displayGuiScreen(parent);
    }

    public void updateButtonValidity() {
        select.enabled = hasValidSelection();
    }

    private boolean hasValidSelection() {
        return list.selected >= 0 && list.selected < PRESETS.size() || export.getText().length() > 1;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        list.drawScreen(mouseX, mouseY, partialTicks);
        drawCenteredString(fontRenderer, title, width / 2, 8, 0xFFFFFF);
        drawString(fontRenderer, shareText, 50, 30, 0xA0A0A0);
        drawString(fontRenderer, listText, 50, 70, 0xA0A0A0);
        export.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** One preset: the numbers are the settings from coordinateScale to biomeScaleOffset, everything else is as in a new world. */
    private static void preset(String name, String image, int seaLevel, boolean lavaOceans, float... noise) {
        ChunkGeneratorSettings.Factory s = new ChunkGeneratorSettings.Factory();
        s.coordinateScale = noise[0];
        s.heightScale = noise[1];
        s.upperLimitScale = noise[2];
        s.lowerLimitScale = noise[3];
        s.depthNoiseScaleX = noise[4];
        s.depthNoiseScaleZ = noise[5];
        s.depthNoiseScaleExponent = noise[6];
        s.mainNoiseScaleX = noise[7];
        s.mainNoiseScaleY = noise[8];
        s.mainNoiseScaleZ = noise[9];
        s.baseSize = noise[10];
        s.stretchY = noise[11];
        s.biomeDepthWeight = noise[12];
        s.biomeDepthOffset = noise[13];
        s.biomeScaleWeight = noise[14];
        s.biomeScaleOffset = noise[15];
        s.seaLevel = seaLevel;
        s.useLavaOceans = lavaOceans;
        PRESETS.add(new Info(I18n.format("createWorld.customize.custom.preset." + name), new ResourceLocation("textures/gui/presets/" + image + ".png"), s));
    }

    static {
        preset("waterWorld", "water", 255, false, 684.412F, 684.412F, 512.0F, 512.0F, 200.0F, 200.0F, 0.5F, 5000.0F, 1000.0F,
                5000.0F, 8.5F, 8.0F, 2.0F, 0.5F, 2.0F, 0.375F);
        preset("isleLand", "isles", 63, false, 3000.0F, 6000.0F, 250.0F, 512.0F, 200.0F, 200.0F, 0.5F, 80.0F, 160.0F,
                80.0F, 8.5F, 10.0F, 1.0F, 0.0F, 1.0F, 0.0F);
        preset("caveDelight", "delight", 63, false, 684.412F, 684.412F, 512.0F, 512.0F, 200.0F, 200.0F, 0.5F, 5000.0F, 1000.0F,
                5000.0F, 8.5F, 5.0F, 2.0F, 1.0F, 4.0F, 1.0F);
        preset("mountains", "madness", 63, false, 738.41864F, 157.69133F, 801.4267F, 1254.1643F, 374.93652F, 288.65228F, 1.2092624F, 1355.9908F, 745.5343F,
                1183.464F, 1.8758626F, 1.7137525F, 1.7553768F, 3.4701107F, 1.0F, 2.535211F);
        preset("drought", "drought", 20, false, 684.412F, 684.412F, 512.0F, 512.0F, 200.0F, 200.0F, 0.5F, 1000.0F, 3000.0F,
                1000.0F, 8.5F, 10.0F, 1.0F, 0.0F, 1.0F, 0.0F);
        preset("caveChaos", "chaos", 6, false, 684.412F, 684.412F, 2.0F, 64.0F, 200.0F, 200.0F, 0.5F, 80.0F, 160.0F,
                80.0F, 8.5F, 12.0F, 1.0F, 0.0F, 1.0F, 0.0F);
        preset("goodLuck", "luck", 40, true, 684.412F, 684.412F, 512.0F, 512.0F, 200.0F, 200.0F, 0.5F, 80.0F, 160.0F,
                80.0F, 8.5F, 12.0F, 1.0F, 0.0F, 1.0F, 0.0F);
    }

    static class Info {
        public String name;
        public ResourceLocation texture;
        public ChunkGeneratorSettings.Factory settings;

        Info(String name, ResourceLocation texture, ChunkGeneratorSettings.Factory settings) {
            this.name = name;
            this.texture = texture;
            this.settings = settings;
        }

        /** The modern game kept one of the seven pictures (and a resource pack may have the others). */
        boolean hasPicture() {
            return net.minecraft.client.Minecraft.getInstance().getResourceManager()
                    .getResource(net.minecraft.resources.Identifier.withDefaultNamespace(texture.getPath())).isPresent();
        }
    }

    class ListPreset extends GuiSlot {
        public int selected = -1;

        ListPreset() {
            super(GuiScreenCustomizePresets.this.mc, GuiScreenCustomizePresets.this.width, GuiScreenCustomizePresets.this.height, 80,
                    GuiScreenCustomizePresets.this.height - 32, 38);
        }

        @Override
        protected int getSize() {
            return PRESETS.size();
        }

        @Override
        protected void elementClicked(int slotIndex, boolean isDoubleClick, int mouseX, int mouseY) {
            selected = slotIndex;
            updateButtonValidity();
            export.setText(PRESETS.get(slotIndex).settings.toString());
        }

        @Override
        protected boolean isSelected(int slotIndex) {
            return slotIndex == selected;
        }

        @Override
        protected void drawBackground() {
        }

        private void picture(Info preset, int x, int y) {
            drawHorizontalLine(x - 1, x + 32, y - 1, 0xFFE0E0E0);
            drawHorizontalLine(x - 1, x + 32, y + 32, 0xFFA0A0A0);
            drawVerticalLine(x - 1, y - 1, y + 32, 0xFFE0E0E0);
            drawVerticalLine(x + 32, y - 1, y + 32, 0xFFA0A0A0);
            if (!preset.hasPicture()) return;
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager().bindTexture(preset.texture);
            drawModalRectWithCustomSizedTexture(x, y, 0.0F, 0.0F, 32, 32, 32.0F, 32.0F);
        }

        @Override
        protected void drawSlot(int slotIndex, int xPos, int yPos, int heightIn, int mouseXIn, int mouseYIn, float partialTicks) {
            Info preset = PRESETS.get(slotIndex);
            picture(preset, xPos + 5, yPos);
            GuiScreenCustomizePresets.this.fontRenderer.drawString(preset.name, xPos + 42, yPos + 14, 0xFFFFFF);
        }
    }
}
