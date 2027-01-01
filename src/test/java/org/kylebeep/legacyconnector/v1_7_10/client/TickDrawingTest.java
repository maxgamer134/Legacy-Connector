package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Where the drawing of a legacy tick event arrives: the calls made around the event, in order. */
class TickDrawingTest {
    private final List<String> calls = new ArrayList<>();
    private boolean thread = true, active, covered;

    private final TickDrawing ticks = new TickDrawing(new TickDrawing.Place() {
        @Override
        public boolean renderThread() {
            return thread;
        }

        @Override
        public boolean active() {
            return active;
        }

        @Override
        public boolean covered() {
            return covered;
        }

        @Override
        public void beginOwn() {
            calls.add("begin own");
            ticks.own(); // beginning looks at the matrices, which ask for a context
            active = true;
        }

        @Override
        public Runnable beginScreen() {
            calls.add("begin screen");
            active = true;
            return () -> calls.add("restore");
        }

        @Override
        public void flush() {
            calls.add("flush");
        }

        @Override
        public void end() {
            calls.add("end");
            active = false;
        }
    });

    private Runnable says(String what) {
        return () -> calls.add(what);
    }

    private final Runnable fillsItsOwn = () -> {
        ticks.own();
        calls.add("draw");
    };

    @Test
    void theStartOfAFrameHasAContextForAFramebufferOfTheMods() {
        ticks.post(fillsItsOwn);
        assertEquals(List.of("begin own", "draw", "flush", "end"), calls);
    }

    /** A detector's screen: the projection is set first and the framebuffer bound after it. Both ask for the place, and it begins once. */
    @Test
    void theFirstCallThatNeedsAPlaceBeginsIt() {
        ticks.post(() -> {
            calls.add("before");
            ticks.own();
            calls.add("projection");
            ticks.own();
            calls.add("draw");
        });
        assertEquals(List.of("before", "begin own", "projection", "draw", "flush", "end"), calls);
    }

    /** glPushMatrix, glOrtho, glTranslatef and the others look for their matrix in one place. */
    @Test
    void aMatrixCallAsksForThePlace() throws Exception {
        var context = type("/org/kylebeep/legacyconnector/v1_7_10/client/RenderContext.class");
        var pose = context.methods.stream().filter(m -> m.name.equals("pose") && m.desc.startsWith("(L")).findFirst().orElseThrow();
        long asks = java.util.stream.StreamSupport.stream(pose.instructions.spliterator(), false)
                .filter(i -> i instanceof MethodInsnNode call && call.owner.endsWith("/TickDrawing") && call.name.equals("begins")).count();
        assertEquals(1, asks);
        for (String name : List.of("push", "translate", "beginProjection")) {
            boolean looks = false;
            for (MethodNode method : context.methods) {
                if (!method.name.equals(name)) continue;
                for (var insn : method.instructions) looks |= insn instanceof MethodInsnNode call && call.name.equals("pose") && call.desc.equals(pose.desc);
            }
            assertTrue(looks, name);
        }
    }

    /** What the start drew into the game's picture was cleared by the world's drawing. */
    @Test
    void aStartThatBindsNoneBeginsNothing() {
        ticks.post(says("draw"));
        assertEquals(List.of("draw"), calls);
    }

    @Test
    void twoFramebuffersShareOneContext() {
        ticks.post(() -> {
            fillsItsOwn.run();
            fillsItsOwn.run();
        });
        assertEquals(List.of("begin own", "draw", "draw", "flush", "end"), calls);
    }

    @Test
    void theEndOfAFrameWithoutAHudIsDrawnIntoThePicture() {
        ticks.postAfterFrame(says("draw"));
        assertEquals(List.of("begin screen", "draw", "flush", "end", "restore"), calls);
    }

    @Test
    void aFramebufferOfTheModsAtTheEndUsesTheScreensContext() {
        ticks.postAfterFrame(fillsItsOwn);
        assertEquals(List.of("begin screen", "draw", "flush", "end", "restore"), calls);
    }

    @Test
    void theEndInsideAnotherContextBeginsNone() {
        active = true;
        ticks.postAfterFrame(says("draw"));
        assertEquals(List.of("draw"), calls);
    }

    @Test
    void nothingAppearsOverTheLoadingPicture() {
        covered = true;
        ticks.postAfterFrame(says("draw"));
        assertEquals(List.of("draw"), calls);
        calls.clear();
        ticks.postAfterFrame(fillsItsOwn);
        assertEquals(List.of("begin own", "draw", "flush", "end"), calls);
    }

    @Test
    void aFailingHandlerLeavesNothingOpen() {
        assertThrows(IllegalStateException.class, () -> ticks.postAfterFrame(() -> {
            throw new IllegalStateException();
        }));
        assertEquals(List.of("begin screen", "flush", "end", "restore"), calls);
        calls.clear();
        assertThrows(IllegalStateException.class, () -> ticks.post(() -> {
            ticks.own();
            throw new IllegalStateException();
        }));
        assertEquals(List.of("begin own", "flush", "end"), calls);
        calls.clear();
        ticks.post(fillsItsOwn);
        assertEquals(List.of("begin own", "draw", "flush", "end"), calls);
    }

    /** A scope: the mod binds its framebuffer, has the world drawn into it and draws over it. */
    @Test
    void aWorldDrawnFromATickIsOutsideItsContext() {
        ticks.post(() -> {
            ticks.own();
            calls.add("draw");
            assertTrue(ticks.aside(() -> {
                calls.add("world, open: " + active);
                return true;
            }));
            calls.add("draw");
        });
        assertEquals(List.of("begin own", "draw", "flush", "end", "world, open: false", "begin own", "draw", "flush", "end"), calls);
    }

    /** One drawn from the HUD's event keeps that event's context. */
    @Test
    void aWorldDrawnFromAnotherContextLeavesItOpen() {
        active = true;
        assertTrue(ticks.aside(() -> calls.add("world")));
        assertEquals(List.of("world"), calls);
        assertTrue(active);
    }

    @Test
    void anotherThreadOnlyRunsTheEvent() {
        thread = false;
        ticks.post(fillsItsOwn);
        ticks.postAfterFrame(fillsItsOwn);
        assertEquals(List.of("draw", "draw"), calls);
    }

    // ------------------------------------------------------------------ the posts

    @Test
    void bothPostsOf1710GoThroughIt() throws Exception {
        var bridge = type("/org/kylebeep/legacyconnector/v1_7_10/bridge/EventBridge1710.class");
        assertEquals(List.of("START", "during"), posts(bridge, named(bridge, "renderTickStart")));
        assertEquals(List.of("END", "afterFrame"), posts(bridge, named(bridge, "renderTickEndNoGui")));
    }

    /** 1.12.2 ended every frame: an open screen whose last event did not come (another one was opened meanwhile) keeps no frame from ending. */
    @Test
    void bothPostsOf1122GoThroughIt() throws Exception {
        var client = type("/org/kylebeep/legacyconnector/v1_12_2/bridge/EventBridge1122$Client.class");
        List<List<String>> found = new ArrayList<>();
        for (MethodNode method : client.methods) {
            if (!method.desc.contains("RenderFrameEvent") || method.instructions.size() == 0) continue;
            var posts = posts(client, method);
            if (posts.isEmpty()) continue; // the event's second lambda, which the first one names
            if (!posts.contains("during") && !posts.contains("afterFrame")) continue;
            found.add(posts);
            for (var insn : method.instructions) assertTrue(!(insn instanceof FieldInsnNode field && field.name.equals("screen")), "asks for the open screen");
        }
        found.sort(java.util.Comparator.comparing(Object::toString));
        assertEquals(List.of(List.of("END", "afterFrame"), List.of("START", "during")), found);
    }

    /** The phase the event is made with and the way it is posted. */
    private static List<String> posts(ClassNode type, MethodNode method) {
        List<String> out = new ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof InvokeDynamicInsnNode made) {
                for (Object arg : made.bsmArgs) {
                    if (arg instanceof org.objectweb.asm.Handle handle && handle.getOwner().equals(type.name)) {
                        for (var inner : named(type, handle.getName()).instructions) {
                            if (inner instanceof FieldInsnNode field && field.owner.endsWith("TickEvent$Phase")) out.add(field.name);
                        }
                    }
                }
            }
            if (insn instanceof FieldInsnNode field && field.owner.endsWith("TickEvent$Phase")) out.add(field.name + " without a place");
            if (insn instanceof MethodInsnNode call && call.owner.endsWith("/TickDrawing")) out.add(call.name);
        }
        return out;
    }

    private static MethodNode named(ClassNode type, String name) {
        return type.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    private static ClassNode type(String file) throws Exception {
        var type = new ClassNode();
        try (var in = TickDrawingTest.class.getResourceAsStream(file)) {
            new ClassReader(in).accept(type, 0);
        }
        return type;
    }
}
