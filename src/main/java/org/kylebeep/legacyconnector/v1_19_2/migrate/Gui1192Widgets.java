package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Widget construction of Minecraft 1.19.2 on the 1.21.1 host ({@code forward/1.19.2/mc-calls.tsv}, stage 3): {@code Button}'s public constructors became
 * a protected one with a narration argument (and the builder), and {@code Button.OnTooltip} went away.
 */
public final class Gui1192Widgets {
    private Gui1192Widgets() {}

    /** {@code new Button(x, y, width, height, message, onPress)}. */
    public static Button button(int x, int y, int width, int height, Component message, Button.OnPress onPress) {
        return new LegacyButton1192(x, y, width, height, message, onPress, LegacyButtonOnTooltip.NO_TOOLTIP);
    }

    /** {@code new Button(x, y, width, height, message, onPress, onTooltip)}. */
    public static Button button(int x, int y, int width, int height, Component message, Button.OnPress onPress, LegacyButtonOnTooltip onTooltip) {
        return new LegacyButton1192(x, y, width, height, message, onPress, onTooltip);
    }

    /**
     * {@code super(x, y, width, height, message, onPress[, onTooltip])} of a 1.19.2 {@code Button} subclass becomes the protected 1.21.1 constructor; this
     * {@code =args} token supplies its narration argument (it takes the message only because a token must take an old argument).
     */
    public static Button.CreateNarration narration(Component message) {
        return LegacyButton1192.defaultNarration();
    }

    /** {@code Button.NO_TOOLTIP} read through the {@code mc-fields.tsv} row (a class method: the loader calls field helpers as class statics). */
    public static LegacyButtonOnTooltip noTooltip() {
        return LegacyButtonOnTooltip.NO_TOOLTIP;
    }

    /** Callbacks mods stored into buttons the layer did not make ({@code button.onTooltip = ...} on their own Button subclass). */
    private static final java.util.Map<Button, LegacyButtonOnTooltip> STORED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code button.onTooltip} (a protected field of 1.16-1.19.2's Button): the callback the button was made or later given, else none. */
    public static LegacyButtonOnTooltip onTooltip(Object button) {
        if (button instanceof LegacyButton1192 b) return b.legacyTooltip();
        LegacyButtonOnTooltip stored = button instanceof Button b ? STORED.get(b) : null;
        return stored != null ? stored : LegacyButtonOnTooltip.NO_TOOLTIP;
    }

    /** {@code button.onTooltip = callback}: the callback its {@code renderToolTip} runs from now on, as 1.16-1.19.2's Button read the field. */
    public static void setOnTooltip(Object button, LegacyButtonOnTooltip callback) {
        LegacyButtonOnTooltip value = callback == null ? LegacyButtonOnTooltip.NO_TOOLTIP : callback;
        if (button instanceof LegacyButton1192 b) {
            b.setLegacyTooltip(value);
        } else if (button instanceof Button b) {
            STORED.put(b, value);
        }
    }

    // ---- AbstractWidget.renderToolTip(PoseStack, int, int) of 1.19.2 (gone in 1.19.3, when widgets got Tooltip objects) ----
    // 1.19.2: AbstractWidget's was empty; Button's ran its OnTooltip; Button.renderButton and ImageButton.renderButton called it after drawing a
    // hovered or focused button. A translated widget keeps its own override under that name; these helpers stand in for the vanilla ones.

    /** The {@code renderToolTip(PoseStack, int, int)} a translated widget class declares (or inherits from a translated class), else null. */
    private static final ClassValue<MethodHandle> LEGACY_TOOLTIP = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod("renderToolTip", PoseStack.class, int.class, int.class);
                    if (Modifier.isStatic(m.getModifiers())) return null;
                    if (!m.trySetAccessible() && !Modifier.isPublic(m.getModifiers())) return null;
                    return MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException e) {
                    // look further up
                } catch (IllegalAccessException e) {
                    return null;
                }
            }
            return null;
        }
    };

    /** Whether instances of {@code type} have a 1.19.2 {@code renderToolTip} of a translated class. */
    static boolean hasLegacyToolTip(Class<?> type) {
        return LEGACY_TOOLTIP.get(type) != null;
    }

    /** {@code widget.renderToolTip(pose, mouseX, mouseY)} (a virtual call): the widget's own override, else what its vanilla class did. */
    public static void renderToolTip(AbstractWidget widget, PoseStack pose, int mouseX, int mouseY) {
        MethodHandle own = LEGACY_TOOLTIP.get(widget.getClass());
        if (own != null) {
            invoke(own, widget, pose, mouseX, mouseY);
        } else {
            buttonToolTip(widget, pose, mouseX, mouseY);
        }
    }

    /** What 1.19.2's Button.renderToolTip did: runs the button's OnTooltip (made with one by {@link #button}, or stored by the mod later). */
    private static void buttonToolTip(AbstractWidget widget, PoseStack pose, int mouseX, int mouseY) {
        if (!(widget instanceof Button b)) return;
        LegacyButtonOnTooltip callback = onTooltip(b);
        if (callback != LegacyButtonOnTooltip.NO_TOOLTIP) callback.onTooltip(b, pose, mouseX, mouseY);
    }

    /** {@code super.renderToolTip(...)} with no mod's method above it: Button's ran its OnTooltip (1.16.5 and 1.19.2 alike), AbstractWidget's was empty. */
    public static void widgetToolTip(AbstractWidget widget, PoseStack pose, int mouseX, int mouseY) {
        buttonToolTip(widget, pose, mouseX, mouseY);
    }

    /**
     * After a 1.21.1 Button or ImageButton drew itself (the mixin): 1.19.2 called {@code renderToolTip} there while the button was hovered or focused.
     * Only a translated class's own override runs here; a vanilla button's OnTooltip is run by {@link LegacyButton1192} itself.
     */
    public static void afterButtonDrawn(AbstractWidget button, GuiGraphics graphics, int mouseX, int mouseY) {
        if (!(button instanceof Button) || !button.isHoveredOrFocused()) return;
        MethodHandle own = LEGACY_TOOLTIP.get(button.getClass());
        if (own != null) invoke(own, button, Gui1192.pose(graphics), mouseX, mouseY);
    }

    private static void invoke(MethodHandle own, AbstractWidget widget, PoseStack pose, int mouseX, int mouseY) {
        try {
            own.invoke(widget, pose, mouseX, mouseY);
        } catch (Throwable t) {
            throw Gui1192Widgets.<RuntimeException>sneaky(t);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable t) throws T {
        throw (T) t;
    }
}
