package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * The {@code draw} and {@code drawShadow} methods 1.19.2's {@code Font} had and that a mod's font has as its own (one that never draws a shadow, one that
 * glows). The game drew its texts through them (a text field: {@code drawShadow(pose, text, x, y, color)}); since 1.20 {@code GuiGraphicsExtractor} calls
 * {@code drawInBatch} itself, so a font with its own is asked there and in the layer's helpers. Render thread only.
 */
public final class OwnFonts1192 {
    private OwnFonts1192() {}

    private record Key(String method, List<Class<?>> parameters) {}

    private static final ClassValue<Map<Key, MethodHandle>> OWN = new ClassValue<>() {
        @Override
        protected Map<Key, MethodHandle> computeValue(Class<?> type) {
            Map<Key, MethodHandle> own = new HashMap<>();
            for (Class<?> text : List.of(String.class, FormattedCharSequence.class, Component.class)) {
                for (String method : List.of("draw", "drawShadow")) add(own, type, method, int.class, PoseStack.class, text, float.class, float.class, int.class);
            }
            add(own, type, "drawShadow", int.class, PoseStack.class, String.class, float.class, float.class, int.class, boolean.class);
            add(own, type, "drawWordWrap", void.class, FormattedText.class, int.class, int.class, int.class, int.class);
            return own;
        }
    };

    private static void add(Map<Key, MethodHandle> own, Class<?> type, String method, Class<?> returns, Class<?>... parameters) {
        var m = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, method, returns, parameters);
        if (m != null) own.put(new Key(method, List.of(parameters)), m.handle());
    }

    private static MethodHandle own(Font font, String method, Class<?>... parameters) {
        return font == null || font.getClass() == Font.class ? null : OWN.get(font.getClass()).get(new Key(method, List.of(parameters)));
    }

    /** What the font's own {@code draw} or {@code drawShadow} of a text of that type answers, or null when it has none. */
    static Integer ask(Font font, Class<?> textType, PoseStack pose, Object text, float x, float y, int color, boolean shadow) {
        MethodHandle own = own(font, shadow ? "drawShadow" : "draw", PoseStack.class, textType, float.class, float.class, int.class);
        return own == null ? null : (Integer) OwnMethods1201.invoke(own, font, pose, text, x, y, color);
    }

    static Integer askShadow(Font font, PoseStack pose, String text, float x, float y, int color, boolean bidirectional) {
        MethodHandle own = own(font, "drawShadow", PoseStack.class, String.class, float.class, float.class, int.class, boolean.class);
        return own == null ? null : (Integer) OwnMethods1201.invoke(own, font, pose, text, x, y, color, bidirectional);
    }

    static boolean askWordWrap(Font font, FormattedText text, int x, int y, int lineWidth, int color) {
        MethodHandle own = own(font, "drawWordWrap", FormattedText.class, int.class, int.class, int.class, int.class);
        if (own == null) return false;
        OwnMethods1201.invoke(own, font, text, x, y, lineWidth, color);
        return true;
    }

    /** A text {@code GuiGraphicsExtractor} is about to draw: the font's own method draws it at once, after what waits in the batch, as 1.19.2 did; null when it has none. */
    public static Integer ofGraphics(GuiGraphicsExtractor graphics, Font font, Class<?> textType, Object text, float x, float y, int color, boolean shadow) {
        if (own(font, shadow ? "drawShadow" : "draw", PoseStack.class, textType, float.class, float.class, int.class) == null) return null;
        graphics.flush();
        return ask(font, textType, graphics.pose(), text, x, y, color, shadow);
    }

    /** The flag 1.19.3 made a display mode ({@code drawInBatch}). */
    public static boolean seeThrough(Font.DisplayMode mode) {
        return mode == Font.DisplayMode.SEE_THROUGH;
    }
}
