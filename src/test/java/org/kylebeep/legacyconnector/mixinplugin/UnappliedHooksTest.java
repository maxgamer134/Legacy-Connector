package org.kylebeep.legacyconnector.mixinplugin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A hook Mixin merged without a place for it is counted; one that is called, one of a native mod and one already told are not. */
class UnappliedHooksTest {
    private static void merged(ClassNode c, String name, String mixin) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, name, "()V", null, null);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
        a.values = new ArrayList<>(List.of("mixin", mixin, "priority", 1000));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        c.methods.add(m);
    }

    private static ClassNode bow() {
        ClassNode c = new ClassNode();
        c.name = "net/minecraft/world/item/BowItem";
        merged(c, "redirect$zza000$examplemod$faster$mcc1201call", "examplemod.mixin.BowMixin");
        merged(c, "handler$zza001$examplemod$used", "examplemod.mixin.BowMixin");
        merged(c, "handler$zzb000$nativemod$never", "nativemod.mixin.BowMixin");
        MethodNode use = new MethodNode(Opcodes.ACC_PUBLIC, "use", "()V", null, null);
        use.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.name, "handler$zza001$examplemod$used", "()V", false));
        use.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(use);
        return c;
    }

    @Test
    void aMergedHandlerNothingCallsIsLost() {
        List<String[]> lost = UnappliedHooks.lost(bow(), Map.of("examplemod.mixin.BowMixin", "examplemod.mixins.json"));
        assertEquals(1, lost.size());
        assertArrayEquals(new String[] {"examplemod.mixins.json", "examplemod.mixin.BowMixin", "net/minecraft/world/item/BowItem", "examplemod$faster$mcc1201call",
                "redirect$zza000$examplemod$faster$mcc1201call"}, lost.get(0));
        assertEquals("examplemod$faster", UnappliedHooks.plain(lost.get(0)[3]));
    }

    /** A handler the run time asks at the modern game's place is no loss, though the layer's old class never calls it; another one of the same mixin is. */
    @Test
    void oneTheRunTimeAsksIsNotLost() {
        List<String> rows = List.of("net/minecraft/client/renderer/EntityRenderer.func_78474_d(F)V#replace:canRain()Z\texamplemod/mixin/RainMixin\tmod$noRain\t()Z\t184",
                "net/minecraft/client/renderer/RenderGlobal.func_174976_a(FI)V#replace:sunset()[F\texamplemod/mixin/RainMixin\tat$noSunset\t()[F\t184");
        assertEquals(true, UnappliedHooks.carried(hook("examplemod.mixin.RainMixin", "examplemod$mod$noRain"), rows));
        assertEquals(true, UnappliedHooks.carried(hook("examplemod.mixin.RainMixin", "examplemod$noSunset$mcc1122call"), rows));
        assertEquals(false, UnappliedHooks.carried(hook("examplemod.mixin.RainMixin", "examplemod$mod$noSnow"), rows));
        assertEquals(false, UnappliedHooks.carried(hook("examplemod.mixin.OtherMixin", "examplemod$mod$noRain"), rows));
        assertEquals(false, UnappliedHooks.carried(hook("examplemod.mixin.RainMixin", "examplemod$mod$noRain"), List.of()));
    }

    private static String[] hook(String mixin, String handler) {
        return new String[] {"examplemod.mixins.json", mixin, "layer/EntityRenderer", handler, "redirect$zza000$" + handler};
    }

    @Test
    void oneAlreadyToldIsNotCountedTwice() {
        int before = UnappliedHooks.LOST.size();
        String told = "net/minecraft/world/item/BowItem.redirect$zza000$examplemod$faster$mcc1201call";
        UnappliedHooks.TOLD.add(told);
        try {
            UnappliedHooks.look(bow(), Map.of("examplemod.mixin.BowMixin", "examplemod.mixins.json"));
            assertEquals(before, UnappliedHooks.LOST.size());
        } finally {
            UnappliedHooks.TOLD.remove(told);
        }
        UnappliedHooks.look(bow(), Map.of("examplemod.mixin.BowMixin", "examplemod.mixins.json"));
        assertEquals(before + 1, UnappliedHooks.LOST.size());
        UnappliedHooks.LOST.removeIf(h -> h[1].equals("examplemod.mixin.BowMixin"));
    }
}
