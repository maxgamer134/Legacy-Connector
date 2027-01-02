package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger;

/** Marks that note the first run, and what the comparison calls a gap, a suspect and not tried. */
class GapsTest {
    @BeforeEach
    void clear() {
        Gaps.reset();
        Reach.reset();
    }

    private static void hook(String owner, String name, String desc, String kind, String detail) {
        Gaps.addLine(owner + "\t" + name + "\t" + desc + "\t" + kind + "\t" + detail + "\tm");
    }

    @Test
    void aMarkNotesTheFirstRunAndThenDoesNothing() throws Throwable {
        MethodType none = MethodType.methodType(void.class);
        var site = Reach.bootstrap(MethodHandles.lookup(), "reached", none, "a/B#c()V");
        assertTrue(!Reach.reached("a/B#c()V"));
        site.dynamicInvoker().invokeExact();
        assertTrue(Reach.reached("a/B#c()V"));
        Reach.reset();
        site.dynamicInvoker().invokeExact();
        assertTrue(!Reach.reached("a/B#c()V"), "linked to nothing after the first run");
    }

    @Test
    void onlyWhatHadItsOccasionIsAGap() {
        hook("m/Block", "useItemOn", "()V", "override", "x");
        hook("m/Block", "setPlacedBy", "()V", "override", "x");
        hook("m/Block", "attack", "()V", "override", "x");
        hook("m/Parent", "useItemOn", "(I)V", "override", "x");
        Gaps.trigger(Trigger.BLOCK_USE_ITEM, List.of("m/Block", "m/Parent"), "m:block", 5);
        Gaps.trigger(Trigger.BLOCK_PLACE, List.of("m/Block"), "m:block", 1);
        Gaps.Result r = Gaps.compare(Set.<String>of()::contains);
        assertEquals(2, r.findings().size(), () -> r.findings().toString());
        assertEquals(Gaps.Tier.SURE, r.findings().get(0).tier());
        assertEquals("m.Block.useItemOn", r.findings().get(0).hook().shown());
        assertEquals(5, r.findings().get(0).count());
        assertEquals(Gaps.Tier.SUSPECT, r.findings().get(1).tier());
        // the parent's method may rightly stay unrun, and nothing hit the block
        assertEquals(List.of("m.Block.attack", "m.Parent.useItemOn"), r.notTried().stream().map(Gaps.Hook::shown).sorted().toList());
    }

    @Test
    void whatRanIsNoGapAndAPostedEventNeverMoreThanASuspect() {
        hook("m/E", "tick", "()V", "override", "x");
        hook("m/Handlers", "onIt", "(Lx/Ev;)V", "listener", "x/Ev");
        Gaps.trigger(Trigger.ENTITY_EXISTS, List.of("m/E"), "m:e", 3);
        Gaps.posted("x/Ev");
        Gaps.Result r = Gaps.compare(Set.of("m/E#tick()V")::contains);
        assertEquals(1, r.findings().size());
        assertEquals(Gaps.Tier.SUSPECT, r.findings().get(0).tier());
        assertTrue(Gaps.report(r, null).stream().anyMatch(l -> l.contains("the listener of Ev never ran")));
    }

    @Test
    void aLifecycleHandlerThatNeverRanIsReportedAndSoIsAPacketThatArrivedInVain() {
        String event = "legacyconnector/v1_12_2/net/minecraftforge/fml/common/event/FMLInterModComms$IMCEvent";
        hook("m/Main", "imc", "(L" + event + ";)V", "listener", event);
        hook("m/Handler", "onMessage", "()V", "override", "x");
        Gaps.lifecycle();
        Gaps.trigger(Trigger.PACKET, List.of("m/Handler"), "Msg", 1);
        Gaps.Result r = Gaps.compare(Set.<String>of()::contains);
        assertEquals(List.of(Gaps.Tier.SURE, Gaps.Tier.SUSPECT), r.findings().stream().map(Gaps.Finding::tier).sorted().toList(), () -> r.findings().toString());
        assertTrue(r.notTried().isEmpty());
    }

    @Test
    void aStaleMethodIsSureOnceItsOccasionCame() {
        hook("m/I", "useOn", "(I)V", "stale", "x");
        assertTrue(Gaps.report(Gaps.compare(k -> false), null).stream().anyMatch(l -> l.contains("m.I.useOn: nothing of 1.21.1")));
        Gaps.trigger(Trigger.ITEM_USE_ON, List.of("m/I"), "m:i", 1);
        assertEquals(Gaps.Tier.SURE, Gaps.compare(k -> false).findings().get(0).tier());
    }

    @Test
    void aTickerNextToOneThatRanIsTheOtherSides() {
        hook("m/Tile", "lambda$static$0", "()V", "callback", "x/BlockEntityTicker");
        hook("m/Tile", "lambda$static$1", "()V", "callback", "x/BlockEntityTicker");
        Gaps.trigger(Trigger.BLOCK_ENTITY_EXISTS, List.of("m/Tile"), "m:tile", 1);
        assertEquals(2, Gaps.compare(k -> false).findings().size());
        assertEquals(0, Gaps.compare(Set.of("m/Tile#lambda$static$0()V")::contains).findings().size());
    }

    /** A class named {@code m.Tool} whose methods name a type nobody has, as a client class is on a dedicated server. */
    private static Class<?> missingTypes(boolean readable) {
        var writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT, "m/Tool", null,
                "java/lang/Object", null);
        int access = org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        writer.visitMethod(access, "draw", "(Lmissing/PoseStack;)V", null, null);
        writer.visitMethod(access, "onBlockStartBreak", "()Lmissing/Answer;", null, null);
        byte[] bytes = writer.toByteArray();
        return new ClassLoader(GapsTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("m.Tool", bytes, 0, bytes.length);
            }

            @Override
            public java.io.InputStream getResourceAsStream(String name) {
                if (!readable) throw new IllegalStateException("Attempted to load class " + name + " for invalid dist");
                return name.equals("m/Tool.class") ? new java.io.ByteArrayInputStream(bytes) : super.getResourceAsStream(name);
            }
        }.define();
    }

    @Test
    void aClassThatNamesAMissingTypeIsReadFromItsBytes() {
        Class<?> tool = missingTypes(true);
        org.junit.jupiter.api.Assertions.assertThrows(NoClassDefFoundError.class, tool::getDeclaredMethods);
        hook("m/Tool", "mineBlock", "()V", "override", "x");
        Gaps.trigger(Trigger.ITEM_MINE, tool, "m:tool");
        assertTrue(Gaps.compare(Set.<String>of()::contains).findings().isEmpty(), "it breaks blocks itself: no occasion");
    }

    @Test
    void aClassThatCannotBeReadNeverThrows() {
        hook("m/Tool", "mineBlock", "()V", "override", "x");
        Gaps.trigger(Trigger.ITEM_MINE, missingTypes(false), "m:tool");
        assertEquals(1, Gaps.compare(Set.<String>of()::contains).findings().size());
    }
}
