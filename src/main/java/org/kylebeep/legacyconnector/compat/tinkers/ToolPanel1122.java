package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}, client: the panel beside a 1.12.2 add-on's tool at the Tool Station and Tool Forge of Tinkers'
 * Construct 1.7.10. The 1.7.10 panel prints numbers for its own tool classes only. For an add-on's tool it shows what the 1.12.2 station shows for it:
 * the tool's own {@code getInformation} and below it the traits of that station's second panel. That station scrolls a long
 * list; this panel has no scroll bar and writes it smaller. The loader's {@code TinkersStationHooks1710} calls {@link #draw}.
 */
public final class ToolPanel1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final AtomicBoolean FAILED = new AtomicBoolean();
    /** The 1.7.10 panel: its text is 115 wide (the screen's own wrap width), its lines 10 apart from y 28, and its lower edge begins at y 169. */
    private static final int WIDTH = 115, HEIGHT = 169 - 28;
    /** The sizes of the text; the first in which the list fits is taken. */
    private static final float[] SIZES = {1, 0.75F, 0.5F, 0.4F};

    /** What the open screen shows: worked out when the tool changes, as the 1.12.2 station does, and not in every frame. */
    private static net.minecraft.world.item.ItemStack shownTool = net.minecraft.world.item.ItemStack.EMPTY;
    private static WeakReference<Object> shownIn = new WeakReference<>(null);
    private static String shownTitle;
    private static Text shownText;

    private ToolPanel1122() {}

    /** What an add-on's tool lists: its name, its information lines and its traits, unwrapped. */
    public record Content(String title, List<String> information, String heading, List<String> traits) {}

    /** The wrapped lines and the size they are written in. */
    record Text(float size, List<String> lines) {}

    /** @return true when the stack is an add-on's tool and its panel is drawn; else the original draws */
    public static boolean draw(ItemStack stack, int x, int y) {
        try {
            if (!Tools1122On1710.isAddonTool(stack)) return false;
            var font = Minecraft.getMinecraft().fontRenderer;
            Object screen = net.minecraft.client.Minecraft.getInstance().screen;
            if (shownIn.get() != screen || !net.minecraft.world.item.ItemStack.matches(shownTool, stack.mcc$modern())) {
                shownTool = stack.mcc$modern().copy(); // first, so that a tool that fails is asked once
                shownIn = new WeakReference<>(screen);
                shownText = null;
                Content content = content(stack);
                if (content != null) {
                    shownTitle = "\u00a7n" + content.title();
                    shownText = fit(content, font::listFormattedStringToWidth);
                }
            }
            if (shownText == null) return false;
            font.drawStringWithShadow(shownTitle, x + 55 - font.getStringWidth(shownTitle) / 2, y + 8, -1);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate((float) x, y + 28F, 0F);
                GlStateManager.scale(shownText.size(), shownText.size(), 1F);
                for (int i = 0; i < shownText.lines().size(); i++) font.drawString(shownText.lines().get(i), 0, i * 10, -1);
            } finally {
                GlStateManager.popMatrix();
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (FAILED.compareAndSet(false, true)) {
                LOG.warn("The tool stations show no numbers for a 1.12.2 add-on's tool (logged once)",
                        e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e);
            }
            return false;
        }
    }

    /** Null when the stack is not an add-on's tool that lists anything. */
    public static Content content(ItemStack stack) throws ReflectiveOperationException {
        if (!Tools1122On1710.isAddonTool(stack)) return null;
        var view = Stacks1122.fromModern(stack.mcc$modern().copy());
        Object item = view.getItem();
        ClassLoader loader = item.getClass().getClassLoader();
        Class<?> display = Class.forName(API + "library.tinkering.IToolStationDisplay", true, loader);
        if (!display.isInstance(item)) return null;
        var stackClass = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
        String title = (String) display.getMethod("getLocalizedToolName").invoke(item);
        List<String> information = new ArrayList<>();
        for (Object line : (List<?>) display.getMethod("getInformation", stackClass).invoke(item, view)) information.add(String.valueOf(line));

        List<String> traits = new ArrayList<>();
        Method readTag = Class.forName(API + "library.modifiers.ModifierNBT", true, loader).getMethod("readTag", NBTTagCompound.class);
        Method modifier = Class.forName(API + "library.TinkerRegistry", true, loader).getMethod("getModifier", String.class);
        Class<?> api = Class.forName(API + "library.modifiers.IModifier", true, loader);
        Method hidden = api.getMethod("isHidden"), tooltip = api.getMethod("getTooltip", NBTTagCompound.class, boolean.class);
        NBTTagList list = (NBTTagList) Class.forName(API + "library.utils.TagUtil", true, loader).getMethod("getModifiersTagList", stackClass).invoke(null, view);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            Object data = readTag.invoke(null, tag);
            Object found = modifier.invoke(null, (String) data.getClass().getField("identifier").get(data));
            if (found == null || (boolean) hidden.invoke(found)) continue;
            traits.add((String) data.getClass().getMethod("getColorString").invoke(data) + tooltip.invoke(found, tag, true));
        }
        if (traits.isEmpty()) traits.add(I18n.translateToLocal("gui.toolstation.noTraits"));
        return new Content(title, information, I18n.translateToLocal("gui.toolstation.traits"), traits);
    }

    /** How many lines of this size stand above the lower edge; the last needs its letters only, which are 8 high. */
    private static int room(float size) {
        return (int) ((HEIGHT / size + 2) / 10);
    }

    /** The list in the largest size in which all of it fits. */
    static Text fit(Content content, BiFunction<String, Integer, List<String>> wrap) {
        for (float size : SIZES) {
            List<String> all = lines(content, line -> wrap.apply(line, (int) (WIDTH / size)), Integer.MAX_VALUE);
            if (all.size() <= room(size)) return new Text(size, all);
        }
        float size = SIZES[SIZES.length - 1];
        return new Text(size, lines(content, line -> wrap.apply(line, (int) (WIDTH / size)), room(size)));
    }

    /** The wrapped lines under the title; what is over the limit is cut, and the last line then says so. */
    static List<String> lines(Content content, Function<String, List<String>> wrap, int max) {
        List<String> out = new ArrayList<>();
        for (String line : content.information()) out.addAll(wrap.apply(line));
        out.add("");
        out.addAll(wrap.apply("\u00a7n" + content.heading()));
        for (String line : content.traits()) out.addAll(wrap.apply(line));
        if (out.size() <= max) return out;
        List<String> cut = new ArrayList<>(out.subList(0, max - 1));
        cut.add("...");
        return cut;
    }
}
