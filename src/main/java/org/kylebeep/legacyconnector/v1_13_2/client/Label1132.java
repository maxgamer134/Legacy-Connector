package org.kylebeep.legacyconnector.v1_13_2.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152;

/** 1.13.2's {@code GuiLabel}: lines of text in a box, which a screen kept beside its buttons. The game itself made none any more. Client only. */
public class Label1132 {
    private final Font font;
    private final List<String> lines = new ArrayList<>();
    private final int color;
    private boolean centered;
    public int field_146167_a;
    public int field_146161_f;
    public int field_146162_g;
    public int field_146174_h;
    public boolean field_146172_j = true;

    public Label1132(Font font, int id, int x, int y, int width, int height, int color) {
        this.font = font;
        this.field_146162_g = x;
        this.field_146174_h = y;
        this.field_146167_a = width;
        this.field_146161_f = height;
        this.color = color;
    }

    /** {@code addLine(key)}. */
    public void func_175202_a(String key) {
        lines.add(I18n.get(key));
    }

    /** {@code setCentered()}. */
    public Label1132 func_175203_a() {
        centered = true;
        return this;
    }

    /** {@code render(mouseX, mouseY, partialTicks)}. */
    public void func_194997_a(int mouseX, int mouseY, float partialTick) {
        GuiGraphicsExtractor g = Gui1152.graphics();
        if (!field_146172_j || g == null) return;
        int y = field_146174_h + field_146161_f / 2 - lines.size() * 10 / 2;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (centered) g.drawCenteredString(font, line, field_146162_g + field_146167_a / 2, y + i * 10, color);
            else g.drawString(font, line, field_146162_g, y + i * 10, color);
        }
    }
}
