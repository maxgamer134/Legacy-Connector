package legacyconnector.v1_12_2.net.minecraft.client.gui.toasts;

import java.util.Arrays;
import java.util.Deque;
import java.util.Objects;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.Gui;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;

/**
 * The toast stack ({@code Minecraft.getToastGui()}).
 *
 * <p>The game's own stack ({@link #mcc$INSTANCE}) is the modern toast manager: legacy toasts are shown by it and drawn by their own code.
 * A mod that puts its own stack in place ({@code mc.toastGui = new MyGuiToast()}, a {@code GuiToast} subclass: position, count, slide
 * and which toasts are let in) gets 1.12.2's stack as it was, the {@link #visible} slots, the {@link #toastsQueue} and {@link ToastInstance}'s
 * slide, and that stack replaces the modern one: every modern toast (advancements, recipes, tutorial hints, other mods') enters it as the
 * matching 1.12.2 toast class, and the game draws it in place of the modern stack ({@code ToastComponentLegacyStackMixin}). A stack a mod
 * only keeps for itself runs the same 1.12.2 code on its own.
 */
public class GuiToast extends Gui {
    public static final GuiToast mcc$INSTANCE = new GuiToast(null);
    private static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation ACHIEVEMENT_BG =
            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/gui/achievement/achievement_background.png");
    /** The stack a mod put in place of the game's, or null. */
    private static volatile GuiToast mcc$installed;
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            mcc$INSTANCE.mcc$clearLocal();
            var installed = mcc$installed;
            if (installed != null) installed.mcc$clearLocal();
        });
    }

    /** 1.12.2's fields (Forge access transformers made them public; mods replace the slots and the queue). */
    public Minecraft mc;
    public ToastInstance<?>[] visible = new ToastInstance[5];
    public Deque<IToast> toastsQueue = new java.util.ArrayDeque<>();

    public GuiToast(Minecraft mcIn) {
        this.mc = mcIn;
    }

    /**
     * Set while the game's own stack passes a call on to the installed one. A mod's stack may wrap the one it replaced and hand every call back
     * to it (Aether's): that call is for the 1.12.2 stack this object was, with its own slots. Passed on once more it never came back.
     */
    private static final ThreadLocal<Boolean> mcc$PASSING = ThreadLocal.withInitial(() -> false);

    /** Lets the installed stack answer a call to the game's own one; false when this stack has to answer itself. */
    private boolean mcc$passOn(java.util.function.Consumer<GuiToast> call) {
        GuiToast stack = mcc$installed;
        if (this != mcc$INSTANCE || stack == null || mcc$PASSING.get()) return false;
        mcc$PASSING.set(true);
        try {
            call.accept(stack);
        } finally {
            mcc$PASSING.set(false);
        }
        return true;
    }

    /** Whether this is the game's own stack, shown by the modern toast manager. */
    private boolean mcc$modernStack() {
        return this == mcc$INSTANCE && mcc$installed == null;
    }

    /** {@code Minecraft.toastGui = gui}: a mod's own stack replaces the game's (the game's own, or null, puts the modern one back). */
    public static void mcc$install(GuiToast gui) {
        mcc$installed = gui == mcc$INSTANCE ? null : gui;
    }

    /** The stack a mod put in place of the game's, or null. */
    public static GuiToast mcc$installed() {
        return mcc$installed;
    }

    /** The stack {@code Minecraft.getToastGui()} gives. */
    public static GuiToast mcc$current() {
        GuiToast g = mcc$installed;
        return g != null ? g : mcc$INSTANCE;
    }

    public void add(IToast toastIn) {
        if (toastIn == null) return;
        if (mcc$passOn(stack -> stack.add(toastIn))) return;
        if (mcc$modernStack()) {
            org.kylebeep.legacyconnector.v1_12_2.client.LegacyToasts1122.add(this, toastIn);
        } else {
            toastsQueue.add(toastIn);
        }
    }

    @SuppressWarnings("unchecked")
    public <T extends IToast> T getToast(Class<? extends T> toastClass, Object type) {
        Object[] found = new Object[1];
        if (mcc$passOn(stack -> found[0] = stack.getToast(toastClass, type))) return (T) found[0];
        if (mcc$modernStack()) return org.kylebeep.legacyconnector.v1_12_2.client.LegacyToasts1122.find(toastClass, type);
        for (ToastInstance<?> instance : visible) {
            if (instance != null && toastClass.isInstance(instance.getToast()) && Objects.equals(instance.getToast().getType(), type)) {
                return (T) instance.getToast();
            }
        }
        for (IToast toast : toastsQueue) {
            if (toastClass.isInstance(toast) && Objects.equals(toast.getType(), type)) return (T) toast;
        }
        return null;
    }

    public void clear() {
        if (mcc$passOn(GuiToast::clear)) return;
        if (mcc$modernStack()) {
            net.minecraft.client.Minecraft.getInstance().getToastManager().clear();
        } else {
            mcc$clearLocal();
        }
    }

    private void mcc$clearLocal() {
        Arrays.fill(visible, null);
        toastsQueue.clear();
    }

    /**
     * Draws the toasts. The game's own stack is drawn by the game every frame (mods call this to draw it over their own screens); a mod's
     * stack runs 1.12.2's loop: each slot draws its toast, a finished one frees the slot, a free slot takes the next queued toast.
     */
    public void drawToast(legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution resolution) {
        if (mcc$passOn(stack -> stack.drawToast(resolution))) return;
        if (mcc$modernStack()) {
            var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
            if (gui != null) net.minecraft.client.Minecraft.getInstance().getToastManager().render(gui);
            return;
        }
        if (net.minecraft.client.Minecraft.getInstance().options.hideGui) return;
        int width = resolution.getScaledWidth();
        for (int i = 0; i < visible.length; ++i) {
            ToastInstance<?> instance = visible[i];
            if (instance != null && instance.render(width, i)) visible[i] = null;
            if (visible[i] == null && !toastsQueue.isEmpty()) visible[i] = new ToastInstance<>(toastsQueue.removeFirst());
        }
    }

    // ------------------------------------------------------------------ 1.8.9's achievement window (GuiAchievement)

    /** The achievement the window shows, its two lines and when it was shown; mods write them to show a window of their own. */
    public legacyconnector.v1_12_2.net.minecraft.stats.Achievement achievement;
    public String achievementTitle;
    public String achievementDescription;
    /** The time the window was shown at, 0 while it is closed. */
    public long notificationTime;
    public boolean permanentNotification;

    /** Shows "Achievement get!" with the achievement's name for three seconds. */
    public void displayAchievement(legacyconnector.v1_12_2.net.minecraft.stats.Achievement achievementIn) {
        this.achievementTitle = legacyconnector.v1_12_2.net.minecraft.client.resources.I18n.format("achievement.get");
        this.achievementDescription = achievementIn.getStatName().getUnformattedText();
        this.notificationTime = Minecraft.getSystemTime();
        this.achievement = achievementIn;
        this.permanentNotification = false;
    }

    /** Shows the achievement's description until {@link #clearAchievements} (1.8.9's "open your inventory" hint). */
    public void displayUnformattedAchievement(legacyconnector.v1_12_2.net.minecraft.stats.Achievement achievementIn) {
        this.achievementTitle = achievementIn.getStatName().getUnformattedText();
        this.achievementDescription = achievementIn.getDescription();
        this.notificationTime = Minecraft.getSystemTime() + 2500L;
        this.achievement = achievementIn;
        this.permanentNotification = true;
    }

    public void clearAchievements() {
        this.achievement = null;
        this.notificationTime = 0L;
    }

    /** How far the window is above its place, in pixels, {@code progress} (0 to 1) into its time: it drops in and goes up again. */
    public static int mcc$achievementOffset(double progress) {
        double shown = progress * 2.0D;
        if (shown > 1.0D) shown = 2.0D - shown;
        double hidden = Math.max(0.0D, 1.0D - shown * 4.0D);
        hidden *= hidden;
        hidden *= hidden;
        return (int) (hidden * 36.0D);
    }

    /**
     * Draws the window in the top right corner. The game calls it every frame, below the modern toasts. 1.8.9 set up its own projection
     * here; the modern game's frame has the same one (GUI-scaled pixels from the top left).
     */
    public void updateAchievementWindow() {
        if (achievement == null || notificationTime == 0L || Minecraft.mcc$get$player(getMinecraft()) == null) return;
        double progress = (double) (Minecraft.getSystemTime() - notificationTime) / 3000.0D;
        if (!permanentNotification) {
            if (progress < 0.0D || progress > 1.0D) {
                this.notificationTime = 0L;
                return;
            }
        } else if (progress > 0.5D) {
            progress = 0.5D;
        }
        if (org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui() == null) return;
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        int x = new legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution(getMinecraft()).getScaledWidth() - 160;
        int y = -mcc$achievementOffset(progress);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        getMinecraft().getTextureManager().bindTexture(ACHIEVEMENT_BG);
        GlStateManager.disableLighting();
        drawTexturedModalRect(x, y, 96, 202, 160, 32);
        var font = legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE;
        // a mod that writes the fields may leave a line out; 1.8.9's font took null as nothing to draw only since Forge
        if (permanentNotification) {
            if (achievementDescription != null) font.drawSplitString(achievementDescription, x + 30, y + 7, 120, -1);
        } else {
            if (achievementTitle != null) font.drawString(achievementTitle, x + 30, y + 7, -256);
            if (achievementDescription != null) font.drawString(achievementDescription, x + 30, y + 18, -1);
        }
        legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableColorMaterial();
        GlStateManager.enableLighting();
        getMinecraft().getRenderItem().renderItemAndEffectIntoGUI(achievement.icon, x + 8, y + 8);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
    }

    public Minecraft getMinecraft() {
        return mc != null ? mc : Minecraft.getMinecraft();
    }

    /** A toast in a slot: it slides in, is drawn until it says HIDE, then slides out (600 ms each way). */
    public class ToastInstance<T extends IToast> {
        public final T toast;
        public long animationTime = -1L;
        public long visibleTime = -1L;
        public IToast.Visibility visibility = IToast.Visibility.SHOW;

        public ToastInstance(T toastIn) {
            this.toast = toastIn;
        }

        public T getToast() {
            return toast;
        }

        /** How far the toast has slid in, 0 to 1 (eased). */
        protected float getVisibility(long now) {
            float f = Math.max(0.0F, Math.min(1.0F, (float) (now - animationTime) / 600.0F));
            f = f * f;
            return visibility == IToast.Visibility.HIDE ? 1.0F - f : f;
        }

        /** Draws the toast in slot {@code arrayPos} at the right edge; true when it has slid out and the slot is free. */
        public boolean render(int scaledWidth, int arrayPos) {
            long now = Minecraft.getSystemTime();
            if (animationTime == -1L) {
                animationTime = now;
                visibility.playSound(getMinecraft().getSoundHandler());
            }
            if (visibility == IToast.Visibility.SHOW && now - animationTime <= 600L) visibleTime = now;
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) scaledWidth - 160.0F * getVisibility(now), (float) (arrayPos * 32), (float) (500 + arrayPos));
            IToast.Visibility shown;
            try {
                shown = toast.draw(GuiToast.this, now - visibleTime);
            } finally {
                GlStateManager.popMatrix();
            }
            if (shown == null) shown = IToast.Visibility.HIDE;
            if (shown != visibility) {
                animationTime = now - (long) (int) ((1.0F - getVisibility(now)) * 600.0F);
                visibility = shown;
                visibility.playSound(getMinecraft().getSoundHandler());
            }
            return visibility == IToast.Visibility.HIDE && now - animationTime > 600L;
        }
    }
}
