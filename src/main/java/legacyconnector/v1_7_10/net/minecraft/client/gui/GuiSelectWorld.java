package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;

/** 1.7.10's world list; displaying it opens the modern world selection screen (see ClientGui). */
public class GuiSelectWorld extends GuiScreen implements GuiYesNoCallback, MccParented {
    protected GuiScreen field_146632_a;
    protected String field_146628_f = "Select world";
    private boolean field_146634_i;
    /** Phantom field: the worlds listed, last played first; read when first asked for, as the modern screen draws the list. */
    @Deprecated
    private java.util.List field_146639_s;
    /** Phantom field: the row chosen in {@link #field_146639_s}, -1 for none: the one chosen in the modern screen while that is open. */
    @Deprecated
    private int field_146640_r;
    private java.util.List mcc$worlds;
    private int mcc$chosen = -1;
    /** A folder that is not in the list, read again already: this is asked every frame. */
    private String mcc$unlisted;

    public GuiSelectWorld(GuiScreen parent) {
        this.field_146632_a = parent;
    }

    public GuiScreen mcc$parent() {
        return field_146632_a;
    }

    /** The "delete this world?" question for the named world. */
    public static GuiYesNo func_152129_a(GuiYesNoCallback callback, String worldName, int id) {
        String question = I18n.format("selectWorld.deleteQuestion");
        String warning = "'" + worldName + "' " + I18n.format("selectWorld.deleteWarning");
        return new GuiYesNo(callback, question, warning, I18n.format("selectWorld.deleteButton"), I18n.format("gui.cancel"), id);
    }

    public static java.util.List mcc$get$field_146639_s(GuiSelectWorld self) {
        if (self.mcc$worlds == null) self.func_146627_h();
        return self.mcc$worlds;
    }

    public static void mcc$set$field_146639_s(GuiSelectWorld self, java.util.List worlds) {
        self.mcc$worlds = worlds;
    }

    public static int mcc$get$field_146640_r(GuiSelectWorld self) {
        String[] shown = org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710.chosenWorld(self);
        return shown == null ? self.mcc$chosen : self.mcc$row(shown[0]);
    }

    public static void mcc$set$field_146640_r(GuiSelectWorld self, int row) {
        self.mcc$chosen = row;
    }

    /** The row of a world by its folder; a list from before the world was made or deleted is read again. */
    private int mcc$row(String folder) {
        if (folder == null) return -1;
        int row = mcc$rowIn(mcc$get$field_146639_s(this), folder);
        if (row >= 0 || folder.equals(mcc$unlisted)) return row;
        func_146627_h();
        row = mcc$rowIn(mcc$worlds, folder);
        mcc$unlisted = row < 0 ? folder : null;
        return row;
    }

    private static int mcc$rowIn(java.util.List worlds, String folder) {
        for (int i = 0; i < worlds.size(); i++) {
            if (worlds.get(i) instanceof legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatComparator world && folder.equals(world.getFileName())) return i;
        }
        return -1;
    }

    /** Reads the list of worlds. */
    private void func_146627_h() {
        mcc$read(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getSaveLoader());
    }

    private void mcc$read(legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveFormat saves) {
        mcc$worlds = saves.getSaveList();
        java.util.Collections.sort(mcc$worlds);
        mcc$chosen = -1;
    }

    /** The folder of the world in a row. */
    protected String func_146621_a(int row) {
        return ((legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatComparator) mcc$get$field_146639_s(this).get(row)).getFileName();
    }

    /** The name of the world in a row; one without a name is "World" and its number. */
    protected String func_146614_d(int row) {
        String name = ((legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatComparator) mcc$get$field_146639_s(this).get(row)).getDisplayName();
        return name == null || name.isEmpty() ? I18n.format("selectWorld.world") + " " + (row + 1) : name;
    }
}
