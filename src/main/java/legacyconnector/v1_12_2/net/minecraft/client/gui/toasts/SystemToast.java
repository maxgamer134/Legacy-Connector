package legacyconnector.v1_12_2.net.minecraft.client.gui.toasts;

import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * A plain text toast (the narrator toggle, tutorial hints): a title and an optional subtitle, shown five seconds after its last update.
 * Every legacy toast shows as the modern advancement toast: this one is a modern toast in the advancement frame ({@link #mcc$modern}),
 * which {@link GuiToast#add} shows itself, {@link #setDisplayedText} updates and {@link #draw} (a mod's subclass calling super) renders.
 */
public class SystemToast implements IToast {
    private final Type type;
    private final Framed modern;
    /** 1.12's own fields (mods read them by reflection): the text shown, as formatted strings, and when it was last updated. */
    private String title;
    private String subtitle;
    private long firstDrawTime;
    private boolean newDisplay;

    /** A modern system toast this one stands for (it entered a mod's own toast stack, {@link GuiToast#mcc$install}), or null. */
    private Object mcc$wrapped;

    /** A modern system toast (a world or pack message) as this class, drawn as itself. */
    public static SystemToast mcc$wrap(Object modern) {
        SystemToast t = new SystemToast(Type.TUTORIAL_HINT, null, null);
        t.mcc$wrapped = modern;
        return t;
    }

    /** The modern toast a wrapped one stands for, or null. */
    public Object mcc$wrapped() {
        return mcc$wrapped;
    }

    public SystemToast(Type typeIn, ITextComponent titleComponent, ITextComponent subtitleComponent) {
        this.type = typeIn;
        this.modern = new Framed(this, typeIn, title(titleComponent), subtitle(subtitleComponent));
        keepText(titleComponent, subtitleComponent);
    }

    private void keepText(ITextComponent titleComponent, ITextComponent subtitleComponent) {
        this.title = titleComponent == null ? "" : titleComponent.getFormattedText();
        this.subtitle = subtitleComponent == null ? null : subtitleComponent.getFormattedText();
    }

    private static Component title(ITextComponent c) {
        return c == null ? Component.empty() : c.mcc$modern();
    }

    private static Component subtitle(ITextComponent c) {
        return c == null ? null : c.mcc$modern();
    }

    /** The modern toast this one is (a client-only type, so typed as Object here: a dedicated server verifies this class). */
    public Object mcc$modern() {
        return modern;
    }

    /** The legacy toast a modern toast of this kind belongs to, or null. */
    public static SystemToast mcc$owner(Object modern) {
        return modern instanceof Framed f ? f.owner : null;
    }

    /** The modern toast class every legacy system toast is (lookups by kind search it). */
    public static Class<?> mcc$modernClass() {
        return Framed.class;
    }

    @Override
    public Visibility draw(GuiToast toastGui, long delta) {
        if (mcc$wrapped != null) return org.kylebeep.legacyconnector.v1_12_2.client.LegacyToasts1122.drawModern(mcc$wrapped, delta);
        var gui = RenderContext.gui();
        if (gui == null) return delta - modern.shownAt < Framed.DISPLAY_MS ? Visibility.SHOW : Visibility.HIDE;
        return modern.drawFrame(gui, delta) ? Visibility.SHOW : Visibility.HIDE;
    }

    public void setDisplayedText(ITextComponent titleComponent, ITextComponent subtitleComponent) {
        modern.reset(title(titleComponent), subtitle(subtitleComponent));
        keepText(titleComponent, subtitleComponent);
        newDisplay = true;
    }

    @Override
    public Type getType() {
        return mcc$wrapped != null ? null : type;
    }

    /** Shows a system toast of this kind, or updates the one showing. */
    public static void addOrUpdate(GuiToast guiToast, Type type, ITextComponent title, ITextComponent subtitle) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        mc.execute(() -> {
            Framed showing = mc.getToasts().getToast(Framed.class, type);
            if (showing != null) showing.owner.setDisplayedText(title, subtitle);
            else (guiToast != null ? guiToast : GuiToast.mcc$INSTANCE).add(new SystemToast(type, title, subtitle));
        });
    }

    public enum Type {
        NARRATOR_TOGGLE,
        TUTORIAL_HINT
    }

    /** The modern toast: the advancement frame, a yellow title and a white subtitle, like the advancement toast's text. */
    static final class Framed implements Toast {
        static final long DISPLAY_MS = 5000L;
        private static final net.minecraft.resources.Identifier BACKGROUND = net.minecraft.resources.Identifier.withDefaultNamespace("toast/advancement");
        private final SystemToast owner;
        private final Type type;
        private Component title;
        private Component subtitle;
        private long shownAt;
        private boolean changed;

        Framed(SystemToast owner, Type type, Component title, Component subtitle) {
            this.owner = owner;
            this.type = type;
            this.title = title;
            this.subtitle = subtitle;
        }

        void reset(Component title, Component subtitle) {
            this.title = title;
            this.subtitle = subtitle;
            this.changed = true;
        }

        @Override
        public Visibility render(GuiGraphicsExtractor gui, ToastComponent toasts, long time) {
            if (changed) {
                shownAt = time;
                changed = false;
            }
            owner.firstDrawTime = shownAt;
            owner.newDisplay = false;
            var font = toasts.getMinecraft().font;
            gui.blitSprite(BACKGROUND, 0, 0, width(), height());
            if (subtitle == null) {
                gui.drawString(font, title, 8, 12, -256, false);
            } else {
                gui.drawString(font, title, 8, 7, -256, false);
                gui.drawString(font, subtitle, 8, 18, -1, false);
            }
            double length = DISPLAY_MS * toasts.getNotificationDisplayTimeMultiplier();
            return time - shownAt < length ? Visibility.SHOW : Visibility.HIDE;
        }

        /** Draws the toast; true while it is still showing. */
        boolean drawFrame(GuiGraphicsExtractor gui, long time) {
            return render(gui, net.minecraft.client.Minecraft.getInstance().getToasts(), time) == Visibility.SHOW;
        }

        @Override
        public Object getToken() {
            return type;
        }
    }
}
