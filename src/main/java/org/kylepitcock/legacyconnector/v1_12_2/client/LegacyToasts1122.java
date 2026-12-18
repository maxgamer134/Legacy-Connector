package org.kylepitcock.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2 toasts as modern toasts: each frame runs the legacy draw (160x32 at the toast's origin) and keeps its visibility. */
public final class LegacyToasts1122 {
    private LegacyToasts1122() {}

    public static void add(GuiToast gui, IToast legacy) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        Toast modern = modernOf(legacy);
        Toast shown = modern != null ? modern : new Adapter(gui, legacy);
        mc.execute(() -> mc.getToasts().addToast(shown));
    }

    /**
     * The modern toast a 1.12 vanilla toast is, when the mod did not change how it draws: it is shown as that modern toast (its own frame,
     * sound, animation and updates). A mod's subclass with its own {@code draw}, and a mod's own toast, are drawn by their code.
     */
    static Toast modernOf(IToast legacy) {
        if (!drawnByLayer(legacy.getClass())) return null;
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast s) return (Toast) s.mcc$modern();
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.AdvancementToast a) return a.mcc$modern();
        return null;
    }

    static boolean drawnByLayer(Class<?> cls) {
        try {
            String owner = cls.getMethod("draw", GuiToast.class, long.class).getDeclaringClass().getName();
            return owner.startsWith("legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.");
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static <T extends IToast> T find(Class<? extends T> cls, Object type) {
        var toasts = net.minecraft.client.Minecraft.getInstance().getToasts();
        if (type instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast.Type kind) {
            @SuppressWarnings("unchecked")
            var framed = (Class<? extends Toast>) legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast.mcc$modernClass();
            var owner = legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast.mcc$owner(toasts.getToast(framed, kind));
            if (cls.isInstance(owner)) return (T) owner;
        }
        Adapter a = toasts.getToast(Adapter.class, type);
        return a != null && cls.isInstance(a.legacy) ? (T) a.legacy : null;
    }

    private static final class Adapter implements Toast {
        private final GuiToast gui;
        private final IToast legacy;

        Adapter(GuiToast gui, IToast legacy) {
            this.gui = gui;
            this.legacy = legacy;
        }

        @Override
        public Visibility render(GuiGraphics graphics, ToastComponent toastComponent, long timeSinceLastVisible) {
            RenderContext.beginGui(graphics);
            try {
                IToast.Visibility v = legacy.draw(gui, timeSinceLastVisible);
                return v == null ? Visibility.HIDE : v.mcc$modern();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy toast {} failed: {}", legacy.getClass().getName(), e.toString());
                return Visibility.HIDE;
            } finally {
                RenderContext.end();
            }
        }

        @Override
        public Object getToken() {
            Object t = legacy.getType();
            return t == null ? IToast.NO_TOKEN : t;
        }
    }
}
