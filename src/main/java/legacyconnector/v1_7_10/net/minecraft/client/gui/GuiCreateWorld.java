package legacyconnector.v1_7_10.net.minecraft.client.gui;

/**
 * 1.7.10's new-world screen; displaying it opens the modern world creation screen (see ClientGui). The settings screens of mods' world types get the
 * one standing for the open creation screen and write their settings text into it.
 */
public class GuiCreateWorld extends GuiScreen {
    protected GuiScreen field_146332_f;
    /** The settings text of the world type (the {@code generatorOptions} of the world's data). */
    public String field_146334_a = "";
    /** The chosen type's place in {@code WorldType.worldTypes}. */
    public int field_146331_K;

    /** Whether the second page ("More World Options") is in view. */
    public boolean field_146344_y;
    public GuiButton field_146343_z;
    public GuiButton field_146324_A;
    public GuiButton field_146325_B;
    public GuiButton field_146326_C;
    public GuiButton field_146320_D;
    public GuiButton field_146321_E;
    public GuiButton field_146322_F;

    public GuiCreateWorld(GuiScreen parent) {
        this.field_146332_f = parent;
    }

    public GuiScreen mcc$parent() {
        return field_146332_f;
    }
}
