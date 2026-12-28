package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.junit.jupiter.api.Test;

/** 1.18.2-1.19.2 toast slots of a mod's own toast component (ToastControl): the array, the lookup vanilla's getToast makes, the stand-in's fade. */
class Toasts1192Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        // Toast.Visibility holds sound events
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private record TestToast(Object token) implements Toast {
        @Override
        public Visibility render(GuiGraphicsExtractor graphics, ToastManager component, long time) {
            return Visibility.SHOW;
        }

        @Override
        public Object getToken() {
            return token;
        }
    }

    @Test
    void eachComponentHasItsOwnFiveSlots() {
        ToastManager a = new ToastManager(null);
        ToastManager b = new ToastManager(null);
        ToastInstance1192<?>[] slots = Toasts1192.visible(a);
        assertEquals(5, slots.length);
        assertSame(slots, Toasts1192.visible(a), "the same array on every read: the mod writes into it");
        assertEquals(false, slots == Toasts1192.visible(b));
    }

    @Test
    void getToastFindsAToastInALegacySlot() {
        ToastManager c = new ToastManager(null);
        assertNull(Toasts1192.find(c, TestToast.class, "x"), "no legacy slots read yet");
        TestToast shown = new TestToast("recipes");
        Toasts1192.visible(c)[2] = new ToastInstance1192<>(c, shown);
        assertSame(shown, Toasts1192.find(c, TestToast.class, "recipes"));
        assertNull(Toasts1192.find(c, TestToast.class, "other"));
        java.util.Arrays.fill(Toasts1192.visible(c), null); // the mod's clear()
        assertNull(Toasts1192.find(c, TestToast.class, "recipes"));
    }

    /** 1.19.2: a slot range in the component's own list, which getToast also searches; the list is apart from vanilla's own. */
    @Test
    void getToastFindsAToastInALegacySlotRange() {
        ToastManager c = new ToastManager(null);
        java.util.List<ToastInstance1192<?>> list = Toasts1192.visibleList(c);
        assertSame(list, Toasts1192.visibleList(c), "the same list on every read: the mod adds to it");
        TestToast shown = new TestToast("system");
        ToastInstance1192<TestToast> range = new ToastInstance1192<>(c, shown, 3, 2);
        assertEquals(3, range.index);
        assertEquals(2, range.slotCount);
        list.add(range);
        assertSame(shown, Toasts1192.find(c, TestToast.class, "system"));
        list.removeIf(i -> i.getToast() == shown); // the mod's render, once the toast slid out
        assertNull(Toasts1192.find(c, TestToast.class, "system"));
        assertNull(Toasts1192.find(new ToastManager(null), TestToast.class, "system"), "another component's list");
    }

    @Test
    void theInstanceFadesInAndOutOverSixHundredMilliseconds() {
        ToastInstance1192<TestToast> i = new ToastInstance1192<>(new ToastManager(null), new TestToast("t"));
        i.animationTime = 1000L;
        assertEquals(0.0F, i.getVisibility(1000L));
        assertEquals(0.25F, i.getVisibility(1300L), 1e-6);
        assertEquals(1.0F, i.getVisibility(2000L));
        i.visibility = Toast.Visibility.HIDE;
        assertEquals(0.75F, i.getVisibility(1300L), 1e-6);
    }
}
