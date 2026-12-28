package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.AdvancementToast;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import org.junit.jupiter.api.Test;

/**
 * 1.12 vanilla toasts are shown as the modern toasts they are, unless a mod's subclass draws them itself; a mod's own toast stack
 * ({@code mc.toastGui = new MyGuiToast()}) runs 1.12.2's queue and takes the game's toasts in place of the modern stack.
 */
class LegacyToasts1122Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A mod's toast that keeps the vanilla drawing. */
    static class PlainHint extends SystemToast {
        PlainHint() {
            super(Type.TUTORIAL_HINT, null, null);
        }
    }

    /** A mod's toast with its own drawing. */
    static class OwnDrawing extends SystemToast {
        OwnDrawing() {
            super(Type.TUTORIAL_HINT, null, null);
        }

        @Override
        public Visibility draw(GuiToast toastGui, long delta) {
            return Visibility.HIDE;
        }
    }

    @Test
    void vanillaToastsAreModern() {
        assertTrue(LegacyToasts1122.drawnByLayer(SystemToast.class));
        assertTrue(LegacyToasts1122.drawnByLayer(AdvancementToast.class));
        assertTrue(LegacyToasts1122.drawnByLayer(PlainHint.class));
    }

    @Test
    void ownDrawingStaysTheMods() {
        assertFalse(LegacyToasts1122.drawnByLayer(OwnDrawing.class));
    }

    @Test
    void systemToastIsOneModernToastFoundByKind() {
        var legacy = new PlainHint();
        var modern = LegacyToasts1122.modernOf(legacy);
        assertSame(legacy.mcc$modern(), modern);
        assertSame(SystemToast.mcc$modernClass(), modern.getClass());
        assertEquals(SystemToast.Type.TUTORIAL_HINT, ((net.minecraft.client.gui.components.toasts.Toast) modern).getToken());
        assertSame(legacy, SystemToast.mcc$owner(modern));
    }

    /** A mod's own stack (Toast Control's kind). */
    static class OwnStack extends GuiToast {
        OwnStack() {
            super(null);
        }
    }

    @Test
    void aModsOwnStackQueuesFindsAndClears() {
        var stack = new OwnStack();
        var toast = new OwnDrawing();
        stack.add(toast);
        assertEquals(1, stack.toastsQueue.size());
        assertSame(toast, stack.getToast(OwnDrawing.class, SystemToast.Type.TUTORIAL_HINT));
        assertNull(stack.getToast(OwnDrawing.class, SystemToast.Type.NARRATOR_TOGGLE));
        stack.clear();
        assertTrue(stack.toastsQueue.isEmpty());
        assertNull(stack.getToast(OwnDrawing.class, SystemToast.Type.TUTORIAL_HINT));
    }

    @Test
    void aBlockingQueueKeepsToastsOut() {
        var stack = new OwnStack();
        stack.toastsQueue = new java.util.ArrayDeque<>() {
            @Override
            public boolean add(legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast t) {
                return !(t instanceof SystemToast) && super.add(t);
            }
        };
        stack.add(new PlainHint());
        assertTrue(stack.toastsQueue.isEmpty());
    }

    @Test
    void anInstalledStackTakesTheGamesToasts() {
        var stack = new OwnStack();
        try {
            GuiToast.mcc$install(stack);
            assertSame(stack, GuiToast.mcc$current());
            var toast = new OwnDrawing();
            GuiToast.mcc$INSTANCE.add(toast);
            assertSame(toast, stack.toastsQueue.peekFirst());
            stack.clear();
            // a modern toast the game adds joins the stack as its 1.12.2 class, and the game's lookups find it there
            var hint = new PlainHint();
            var modern = (net.minecraft.client.gui.components.toasts.Toast) hint.mcc$modern();
            assertTrue(LegacyToasts1122.addToInstalled(modern));
            assertSame(hint, stack.toastsQueue.peekLast());
            assertSame(modern, LegacyToasts1122.findInInstalled(stack, modern.getClass(), SystemToast.Type.TUTORIAL_HINT));
        } finally {
            GuiToast.mcc$install(null);
        }
        assertSame(GuiToast.mcc$INSTANCE, GuiToast.mcc$current());
        assertFalse(LegacyToasts1122.addToInstalled(null));
    }

    /** A mod's stack around the one it replaced, every call handed back to that (Aether's): the calls went round until the stack overflowed. */
    static class Wrapper extends GuiToast {
        final GuiToast original;

        Wrapper(GuiToast original) {
            super(null);
            this.original = original;
        }

        @Override
        public void add(legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast t) {
            original.add(t);
        }

        @Override
        public <T extends legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.IToast> T getToast(Class<? extends T> cls, Object type) {
            return original.getToast(cls, type);
        }

        @Override
        public void clear() {
            original.clear();
        }
    }

    @Test
    void aStackAroundTheGamesOwnOneUsesItsSlots() {
        var stack = new Wrapper(GuiToast.mcc$current());
        try {
            GuiToast.mcc$install(stack);
            var hint = new PlainHint();
            var modern = (net.minecraft.client.gui.components.toasts.Toast) hint.mcc$modern();
            assertTrue(LegacyToasts1122.addToInstalled(modern));
            assertEquals(1, GuiToast.mcc$INSTANCE.toastsQueue.size(), "queued once");
            assertSame(hint, GuiToast.mcc$INSTANCE.toastsQueue.peekFirst());
            assertSame(modern, LegacyToasts1122.findInInstalled(stack, modern.getClass(), SystemToast.Type.TUTORIAL_HINT));
            stack.clear();
            assertTrue(GuiToast.mcc$INSTANCE.toastsQueue.isEmpty());
        } finally {
            GuiToast.mcc$install(null);
            GuiToast.mcc$INSTANCE.toastsQueue.clear();
        }
    }

    /** A mod's stack reads the toast's advancement by reflection to give its own ones another frame (Aether's): it was null, and the player was disconnected. */
    @Test
    void anAdvancementToastOfTheGameNamesItsAdvancement() throws Exception {
        var advancement = net.minecraft.advancements.Advancement.Builder.advancement().build(net.minecraft.resources.Identifier.parse("somemod:first_steps"));
        var toast = LegacyToasts1122.legacyOf(new net.minecraft.client.gui.components.toasts.AdvancementToast(advancement));
        var field = AdvancementToast.class.getDeclaredField("advancement");
        field.setAccessible(true);
        assertEquals("somemod:first_steps", ((legacyconnector.v1_12_2.net.minecraft.advancements.Advancement) field.get(toast)).getId().toString());
    }

    /** A modern toast larger than 1.12.2's 160x32 slot is scaled into it, against the right edge; one that fits is drawn as it is. */
    @Test void largeModernToastsFitTheSlot() {
        assertArrayEquals(new float[] {1.0F, 0.0F, 0.0F}, LegacyToasts1122.fitInSlot(160, 32), 0.0001F);
        assertArrayEquals(new float[] {1.0F, 0.0F, 0.0F}, LegacyToasts1122.fitInSlot(120, 20), 0.0001F);
        // a wide system toast: width decides, right edge kept, centred in the height
        assertArrayEquals(new float[] {0.8F, 0.0F, 3.2F}, LegacyToasts1122.fitInSlot(200, 32), 0.0001F);
        // a two-slot (multi-line) toast: height decides, so it does not cover the next slot
        assertArrayEquals(new float[] {0.5F, 80.0F, 0.0F}, LegacyToasts1122.fitInSlot(160, 64), 0.0001F);
    }

    /** 1.12.2's TutorialToast built by a mod is the modern tutorial toast with the icon of the same name, shown as that toast. */
    @Test void aModsTutorialToastIsTheModernOne() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var toast = new legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.TutorialToast(
                legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.TutorialToast.Icons.TREE,
                new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("Punch a tree"), null, true);
        assertTrue(toast.mcc$wrapped() instanceof net.minecraft.client.gui.components.toasts.TutorialToast);
        assertSame(toast.mcc$wrapped(), LegacyToasts1122.modernOf(toast));
        assertSame(net.minecraft.client.gui.components.toasts.TutorialToast.Icons.TREE, LegacyToasts1122.tutorialIcon("TREE"));
        toast.setProgress(0.5F);
        toast.hide();
    }

    /**
     * 1.12.2's tutorial steps are the modern ones by name, and a mod's own step put in the tutorial's private field (VoxelMap's welcome
     * step, by reflection) becomes the tutorial's step: the input reaches it; a vanilla step leaves the modern tutorial alone.
     */
    @Test void aModsTutorialStepIsTheTutorialsStep() throws ReflectiveOperationException {
        var legacy = legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps.values();
        var modern = net.minecraft.client.tutorial.TutorialSteps.values();
        assertEquals(modern.length, legacy.length);
        for (int i = 0; i < legacy.length; i++) assertEquals(modern[i].getName(), legacy[i].getName());
        assertSame(legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps.NONE,
                legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps.getTutorial("no such step"));

        var tutorial = new legacyconnector.v1_12_2.net.minecraft.client.tutorial.Tutorial(null);
        var field = legacyconnector.v1_12_2.net.minecraft.client.tutorial.Tutorial.class.getDeclaredField("tutorialStep");
        field.setAccessible(true);
        field.set(tutorial, legacyconnector.v1_12_2.net.minecraft.client.tutorial.TutorialSteps.MOVEMENT.create(tutorial));
        assertNull(tutorial.mcc$modStep());

        int[] seen = new int[2];
        var own = new legacyconnector.v1_12_2.net.minecraft.client.tutorial.ITutorialStep() {
            @Override
            public void handleMouse(legacyconnector.v1_12_2.net.minecraft.util.MouseHelper mouse) {
                seen[0] = mouse.deltaX;
            }

            @Override
            public void onHitBlock(legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient world,
                    legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
                    float stage) {
                seen[1] = pos.getY();
            }
        };
        field.set(tutorial, own);
        assertSame(own, tutorial.mcc$modStep());
        var mouse = new legacyconnector.v1_12_2.net.minecraft.util.MouseHelper();
        mouse.deltaX = 7;
        tutorial.handleMouse(mouse);
        tutorial.onHitBlock(null, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 64, 2), null, 0.5F);
        assertArrayEquals(new int[] {7, 64}, seen);
    }
}
