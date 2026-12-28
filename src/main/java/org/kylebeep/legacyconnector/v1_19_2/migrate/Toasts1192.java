package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;

/**
 * Minecraft 1.18.2-1.19.2's toast slots, which a mod replacing the component fills with its own {@link ToastInstance1192}s and draws itself (its
 * {@code render(PoseStack)}, bridged to 1.21.1's {@code render(GuiGraphics)} by forward/1.19.2/mc-bridges.tsv): 1.18.2's {@code ToastManager.visible}
 * was an array of five, 1.19.2's a list of slot ranges. 1.21.1's list holds its own package-private instances (vanilla code casts what it finds there),
 * so the old field reads a per-component array or list of the stand-ins instead (forward/1.19.2/mc-calls.tsv); vanilla's {@code getToast} also looks
 * in them (ToastComponentLegacySlotsMixin), as it did in the old field, so recipe and system toasts still merge into the one already shown.
 */
public final class Toasts1192 {
    private Toasts1192() {}

    /** The 1.19.2 slot count. */
    public static final int SLOTS = 5;

    private static final Map<Object, ToastInstance1192<?>[]> VISIBLE = new WeakHashMap<>();
    private static final Map<Object, java.util.List<ToastInstance1192<?>>> VISIBLE_LIST = new WeakHashMap<>();

    /** {@code component.visible}: the component's slot array, made on first read. */
    public static ToastInstance1192<?>[] visible(Object component) {
        synchronized (VISIBLE) {
            return VISIBLE.computeIfAbsent(component, c -> new ToastInstance1192<?>[SLOTS]);
        }
    }

    /** {@code component.visible = slots}: a component replacing the toasts sizes its own slot array (a configured toast count). */
    public static void setVisible(Object component, ToastInstance1192<?>[] slots) {
        synchronized (VISIBLE) {
            if (slots == null) VISIBLE.remove(component);
            else VISIBLE.put(component, slots);
        }
    }

    /** 1.19.2's {@code component.visible}: the component's list of slot ranges, made on first read (the mod adds to and removes from it). */
    public static java.util.List<ToastInstance1192<?>> visibleList(Object component) {
        synchronized (VISIBLE_LIST) {
            return VISIBLE_LIST.computeIfAbsent(component, c -> new java.util.ArrayList<>());
        }
    }

    /** The toast of {@code type} with {@code token} in the component's legacy slots, or null (none, or no legacy code ever read them). */
    @SuppressWarnings("unchecked")
    public static <T extends Toast> T find(ToastManager component, Class<? extends T> type, Object token) {
        java.util.List<ToastInstance1192<?>> shown = new java.util.ArrayList<>();
        synchronized (VISIBLE) {
            ToastInstance1192<?>[] slots = VISIBLE.get(component);
            if (slots != null) shown.addAll(java.util.Arrays.asList(slots));
        }
        synchronized (VISIBLE_LIST) {
            java.util.List<ToastInstance1192<?>> list = VISIBLE_LIST.get(component);
            if (list != null) shown.addAll(list);
        }
        for (ToastInstance1192<?> slot : shown) {
            if (slot != null && type.isAssignableFrom(slot.getToast().getClass()) && slot.getToast().getToken().equals(token)) return (T) slot.getToast();
        }
        return null;
    }
}
