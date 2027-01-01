package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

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
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.TutorialToast t && t.mcc$wrapped() instanceof Toast m) return m;
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast s) return (Toast) s.mcc$modern();
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.AdvancementToast a) return a.mcc$modern();
        return null;
    }

    static boolean drawnByLayer(Class<?> cls) {
        try {
            String owner = org.kylebeep.legacyconnector.util.Declared.publicOwner(cls, "draw", GuiToast.class, long.class).getName();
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

    // ------------------------------------------------------------------ a mod's own toast stack in place of the modern one

    private static boolean warnedDraw;

    /**
     * A modern toast entering a mod's own stack ({@code GuiToast.mcc$install}): it joins that stack's queue as the 1.12.2 class it is
     * (advancement, recipe, system, tutorial; any other toast is a modded one), so the stack's own rules see it. False without such a stack.
     */
    public static boolean addToInstalled(Toast modern) {
        GuiToast stack = GuiToast.mcc$installed();
        if (stack == null || modern == null) return false;
        if (modern instanceof Adapter a) {
            stack.add(a.legacy);
            return true;
        }
        stack.add(legacyOf(modern));
        return true;
    }

    /** The 1.12.2 toast a modern toast is in a mod's own stack. */
    static IToast legacyOf(Toast modern) {
        var owner = legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast.mcc$owner(modern);
        if (owner != null) return owner;
        if (modern instanceof net.minecraft.client.gui.components.toasts.AdvancementToast a)
            return legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.AdvancementToast.mcc$of(a);
        if (modern instanceof net.minecraft.client.gui.components.toasts.RecipeToast)
            return legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.RecipeToast.mcc$wrap(modern);
        if (modern instanceof net.minecraft.client.gui.components.toasts.TutorialToast)
            return legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.TutorialToast.mcc$wrap(modern);
        if (modern instanceof net.minecraft.client.gui.components.toasts.SystemToast)
            return legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast.mcc$wrap(modern);
        return new Modern(modern);
    }

    /** The modern toast a 1.12.2 toast in a mod's own stack stands for, or null (a mod's own toast). */
    static Toast modernIn(IToast legacy) {
        Object m = null;
        if (legacy instanceof Modern w) m = w.modern;
        else if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.RecipeToast r) m = r.mcc$wrapped();
        else if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.TutorialToast t) m = t.mcc$wrapped();
        else if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast s)
            m = s.mcc$wrapped() != null ? s.mcc$wrapped() : s.mcc$modern();
        else if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.AdvancementToast a) m = a.mcc$modern();
        return m instanceof Toast t ? t : null;
    }

    /** The modern manager's {@code getToast} over a mod's own stack (the game updates a showing toast through it). */
    @SuppressWarnings("unchecked")
    public static <T extends Toast> T findInInstalled(GuiToast stack, Class<? extends T> cls, Object token) {
        for (var instance : stack.visible) {
            if (instance == null) continue;
            Toast m = modernIn(instance.getToast());
            if (cls.isInstance(m) && java.util.Objects.equals(m.getToken(), token)) return (T) m;
        }
        for (IToast legacy : stack.toastsQueue) {
            Toast m = modernIn(legacy);
            if (cls.isInstance(m) && java.util.Objects.equals(m.getToken(), token)) return (T) m;
        }
        // a stack around the game's own one keeps its toasts there
        return stack == GuiToast.mcc$INSTANCE ? null : findInInstalled(GuiToast.mcc$INSTANCE, cls, token);
    }

    /** Draws a mod's own stack in place of the modern one, once per frame. */
    public static void renderInstalled(GuiToast stack, GuiGraphics graphics) {
        RenderContext.beginGui(graphics);
        try {
            stack.drawToast(new legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution(
                    legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft()));
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (!warnedDraw) {
                warnedDraw = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("A mod's toast stack {} failed to draw: {}", stack.getClass().getName(), e.toString());
            }
        } finally {
            RenderContext.end();
        }
    }

    private static boolean warnedAchievement;

    /** Draws 1.8.9's achievement window of the stack while a mod shows one ({@code GuiToast.displayAchievement} or its fields). */
    public static void renderAchievementWindow(GuiGraphics graphics) {
        GuiToast stack = GuiToast.mcc$current();
        if (stack.achievement == null || stack.notificationTime == 0L) return;
        RenderContext.beginGui(graphics);
        try {
            stack.updateAchievementWindow();
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            stack.clearAchievements();
            if (!warnedAchievement) {
                warnedAchievement = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy achievement window failed to draw: {}", e.toString());
            }
        } finally {
            RenderContext.end();
        }
    }

    /** 1.12.2's toast slot: every toast of a legacy stack is drawn in it, slots are 32 apart and slide in by 160. */
    static final int SLOT_WIDTH = 160, SLOT_HEIGHT = 32;

    /**
     * Draws a modern toast at the legacy toast's origin (the legacy stack placed it). A modern toast larger than 1.12.2's slot (a long or
     * multi-line system toast, a modded toast) is scaled down to fit it, against the slot's right edge and centred in its height, so it
     * neither covers the next slot nor runs off the screen.
     */
    public static IToast.Visibility drawModern(Object modern, long delta) {
        if (!(modern instanceof Toast toast)) return IToast.Visibility.HIDE;
        var gui = RenderContext.gui();
        if (gui == null) return delta >= 5000L ? IToast.Visibility.HIDE : IToast.Visibility.SHOW;
        float[] fit = fitInSlot(toast.width(), toast.height());
        boolean scaled = fit[0] != 1.0F;
        if (scaled) {
            gui.pose().pushPose();
            gui.pose().translate(fit[1], fit[2], 0.0F);
            gui.pose().scale(fit[0], fit[0], 1.0F);
        }
        try {
            return toast.render(gui, net.minecraft.client.Minecraft.getInstance().getToasts(), delta) == Toast.Visibility.HIDE
                    ? IToast.Visibility.HIDE : IToast.Visibility.SHOW;
        } finally {
            if (scaled) gui.pose().popPose();
        }
    }

    /** The scale and offset ({scale, x, y}) that fit a toast of this size into 1.12.2's slot: {1, 0, 0} when it fits. */
    static float[] fitInSlot(int width, int height) {
        if (width <= SLOT_WIDTH && height <= SLOT_HEIGHT) return new float[] {1.0F, 0.0F, 0.0F};
        float scale = Math.min((float) SLOT_WIDTH / Math.max(1, width), (float) SLOT_HEIGHT / Math.max(1, height));
        scale = Math.min(1.0F, scale);
        return new float[] {scale, SLOT_WIDTH - width * scale, (SLOT_HEIGHT - height * scale) / 2.0F};
    }

    // ------------------------------------------------------------------ 1.12.2's TutorialToast built by a mod

    /** The modern tutorial toast of 1.12.2's constructor (icon by its 1.12.2 name; every 1.12.2 icon is a modern one). */
    public static Object tutorial(String icon, net.minecraft.network.chat.Component title, net.minecraft.network.chat.Component subtitle, boolean progress) {
        return new net.minecraft.client.gui.components.toasts.TutorialToast(tutorialIcon(icon), title, subtitle, progress);
    }

    static net.minecraft.client.gui.components.toasts.TutorialToast.Icons tutorialIcon(String icon) {
        try {
            return icon == null ? net.minecraft.client.gui.components.toasts.TutorialToast.Icons.MOVEMENT_KEYS
                    : net.minecraft.client.gui.components.toasts.TutorialToast.Icons.valueOf(icon);
        } catch (IllegalArgumentException e) {
            return net.minecraft.client.gui.components.toasts.TutorialToast.Icons.MOVEMENT_KEYS;
        }
    }

    public static void hideTutorial(Object modern) {
        if (modern instanceof net.minecraft.client.gui.components.toasts.TutorialToast t) t.hide();
    }

    public static void tutorialProgress(Object modern, float progress) {
        if (modern instanceof net.minecraft.client.gui.components.toasts.TutorialToast t) t.updateProgress(progress);
    }

    public static void drawTutorialIcon(String icon, int x, int y) {
        var gui = RenderContext.gui();
        if (gui != null) tutorialIcon(icon).render(gui, x, y);
    }

    /** A modern toast of another mod in a mod's own stack (a modded toast to that stack's rules). */
    private static final class Modern implements IToast {
        private final Toast modern;

        Modern(Toast modern) {
            this.modern = modern;
        }

        @Override
        public Visibility draw(GuiToast toastGui, long delta) {
            return drawModern(modern, delta);
        }

        @Override
        public Object getType() {
            Object t = modern.getToken();
            return t == null ? NO_TOKEN : t;
        }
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
                RenderContext.failed();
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
