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

    /** The line in the log names the method and the kind of point, read from the mixin as its author wrote it. */
    @Test
    void theLogNamesTheMethodAndTheKindOfPoint() {
        ClassNode mixin = new ClassNode();
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "examplemod$faster", "()V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/level/Level;getBlock(III)V"));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        a.values = new ArrayList<>(List.of("method", List.of("Lexample/Bow;use(I)V", "draw"), "at", at));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        mixin.methods.add(m);
        assertArrayEquals(new String[] {"use, draw", "@Redirect at INVOKE getBlock", ""}, UnappliedHooks.point(mixin, "examplemod$faster"));
        a.values.addAll(List.of("expect", 2));
        assertEquals("", UnappliedHooks.point(mixin, "examplemod$faster")[2], "what the author counts on is not optional");
        a.values.addAll(List.of("require", 0));
        assertEquals("optional", UnappliedHooks.point(mixin, "examplemod$faster")[2]);
    }

    @Test
    void aMergedHandlerNothingCallsIsLost() {
        List<String[]> lost = UnappliedHooks.lost(bow(), Map.of("examplemod.mixin.BowMixin", "examplemod.mixins.json"));
        assertEquals(1, lost.size());
        assertArrayEquals(new String[] {"examplemod.mixins.json", "examplemod.mixin.BowMixin", "net/minecraft/world/item/BowItem", "examplemod$faster$mcc1201call",
                "redirect$zza000$examplemod$faster$mcc1201call"}, lost.get(0));
        assertEquals("examplemod$faster", UnappliedHooks.plain(lost.get(0)[3]));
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
