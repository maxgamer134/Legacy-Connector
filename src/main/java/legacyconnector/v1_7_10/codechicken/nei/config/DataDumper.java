package legacyconnector.v1_7_10.codechicken.nei.config;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import legacyconnector.v1_7_10.codechicken.lib.gui.GuiDraw;
import legacyconnector.v1_7_10.codechicken.lib.vec.Rectangle4i;
import legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig;
import legacyconnector.v1_7_10.codechicken.nei.NEIClientUtils;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;

/**
 * NEI's data dumper: an option with a button that writes a table (header, rows) to a file in {@code dumps/}, and one that changes the mode (all,
 * free or used ids). Without NEI's options screen nobody presses the buttons; a mod can still call {@link #dumpFile}.
 */
public abstract class DataDumper extends Option {
    public DataDumper(String name) {
        super(name);
    }

    public abstract String[] header();

    public abstract Iterable<String[]> dump(int mode);

    public String renderName() {
        return translateN(name + "s");
    }

    /** Writes the file and tells the player; a failure is only logged. */
    public void dumpFile() {
        try {
            File file = new File(mcc$gameDir(), "dumps/" + getFileName(name.replaceFirst(".+\\.", "")));
            file.getParentFile().mkdirs();
            dumpTo(file);
            NEIClientUtils.printChatMessage(dumpMessage(file));
        } catch (Exception e) {
            NEIClientConfig.logger.error("Error dumping {} mode: {}", renderName(), getMode(), e);
        }
    }

    private static File mcc$gameDir() {
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile();
    }

    public String getFileName(String prefix) {
        return prefix + getFileExtension();
    }

    public String getFileExtension() {
        return ".csv";
    }

    public IChatComponent dumpMessage(File file) {
        return new ChatComponentTranslation("nei.options.tools.dump.dumped", translateN(name), "dumps/" + file.getName());
    }

    public void dumpTo(File file) throws IOException {
        int mode = getMode();
        try (PrintWriter w = new PrintWriter(file)) {
            w.println(concat(header()));
            for (String[] line : dump(mode)) w.println(concat(line));
        }
    }

    /** One line of comma separated values; a value with a comma or a quote after its first character is quoted. */
    public static String concat(String[] header) {
        StringBuilder sb = new StringBuilder();
        for (String s : header) {
            if (sb.length() > 0) sb.append(',');
            if (s == null) s = "null";
            sb.append(s.indexOf(',') > 0 || s.indexOf('"') > 0 ? '"' + s.replace("\"", "\"\"") + '"' : s);
        }
        return sb.toString();
    }

    @Override
    public void draw(int mousex, int mousey, float frame) {
        drawPrefix();
        if (modeCount() > 1) drawButton(mousex, mousey, modeButtonSize(), modeButtonText());
        drawButton(mousex, mousey, dumpButtonSize(), dumpButtonText());
    }

    public void drawPrefix() {
        GuiDraw.drawString(renderName(), 10, 6, -1);
    }

    /** 80 wide at the right end of the row. */
    public Rectangle4i dumpButtonSize() {
        return new Rectangle4i(slot.slotWidth() - 80, 0, 80, 20);
    }

    /** 60 wide, before the dump button. */
    public Rectangle4i modeButtonSize() {
        return new Rectangle4i(dumpButtonSize().x - 66, 0, 60, 20);
    }

    public String dumpButtonText() {
        return StatCollector.translateToLocal("nei.options.tools.dump.dump");
    }

    public String modeButtonText() {
        return StatCollector.translateToLocal("nei.options.tools.dump.mode." + getMode());
    }

    public int getMode() {
        return renderTag().getIntValue(0);
    }

    public void drawButton(int mousex, int mousey, Rectangle4i b, String text) {
        boolean hover = b.contains(mousex, mousey);
        // NEI cut the button out of the game's widget texture, which modern versions no longer have as one sheet
        legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.mcc$box(b.x, b.y, b.x + b.w, b.y + b.h, hover ? 0xFF7078A0 : 0xFF606060);
        GuiDraw.drawStringC(text, b.x, b.y, b.w, b.h, getTextColour(hover));
    }

    public int getButtonTex(boolean hover) {
        return hover ? 2 : 1;
    }

    public int getTextColour(boolean hover) {
        return hover ? -96 : -2039584;
    }

    @Override
    public void mouseClicked(int mousex, int mousey, int button) {
        if (modeCount() > 1 && modeButtonSize().contains(mousex, mousey)) {
            NEIClientUtils.playClickSound();
            getTag().setIntValue((getMode() + 1) % modeCount());
        } else if (dumpButtonSize().contains(mousex, mousey)) {
            NEIClientUtils.playClickSound();
            dumpFile();
        }
    }

    public int modeCount() {
        return 3;
    }
}
