package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Which stored copy a repeated draw uses, and when it goes back to being written out. */
class KeptDrawTest {
    private final List<String> made = new ArrayList<>(), released = new ArrayList<>();
    private boolean can = true;
    private final KeptDraw.Copies<String, String> copies = new KeptDraw.Copies<>() {
        @Override
        public boolean matches(String copy, String state) {
            return copy.equals(state);
        }

        @Override
        public String make(String state) {
            made.add(state);
            return can ? state : null;
        }

        @Override
        public void release(String copy) {
            released.add(copy);
        }
    };
    private final KeptDraw.Store<String, String> store = new KeptDraw.Store<>(copies);

    /** A mesh one block wide at x. */
    private static KeptDraw.Layers mesh(float x) {
        KeptDraw.Layers mesh = new KeptDraw.Layers();
        mesh.box(new float[] {x, 0, 0, x + 1, 1, 1});
        return mesh;
    }

    private static boolean plain(KeptDraw.Layers mesh, long frame, boolean writesDepth, int pose) {
        return mesh.pass(frame, false, writesDepth, () -> pose);
    }

    private static void cannot(KeptDraw.Layers mesh, long frame, boolean writesDepth, int pose) {
        assertFalse(mesh.pass(frame, true, writesDepth, () -> pose));
    }

    @Test
    void aMeshWithAPassThatCannotBeKeptIsWrittenOutAsAWhole() {
        KeptDraw.Layers mesh = mesh(0);
        assertFalse(plain(mesh, 10, true, 1));
        cannot(mesh, 10, false, 1);
        assertTrue(plain(mesh, 11, true, 1));
        cannot(mesh, 11, false, 1);
        assertTrue(plain(mesh, 11 + KeptDraw.Layers.REMEMBERED_FRAMES, true, 1));
        assertFalse(plain(mesh, 12 + KeptDraw.Layers.REMEMBERED_FRAMES, true, 1), "the pass is gone: copies again");
    }

    @Test
    void theFirstPassMayBeTheOneThatCannotBeKept() {
        KeptDraw.Layers mesh = mesh(0);
        cannot(mesh, 500, true, 2);
        assertTrue(plain(mesh, 500, false, 2));
        KeptDraw.Layers solid = mesh(0), glow = mesh(0);
        cannot(solid, 501, true, 3);
        assertTrue(plain(glow, 501, false, 3), "from two lists");
    }

    @Test
    void thePassMayComeFromAnotherMeshUnderTheSamePose() {
        KeptDraw.Layers mesh = mesh(0), elsewhere = mesh(0), glint = mesh(0);
        cannot(glint, 1000, false, 7);
        plain(mesh, 1001, true, 7);
        assertFalse(plain(elsewhere, 1001, true, 8));
        cannot(glint, 1001, false, 7);
        assertTrue(plain(mesh, 1002, true, 7));
        assertFalse(plain(elsewhere, 1002, true, 8), "drawn at another place");
        KeptDraw.Layers later = mesh(0);
        assertFalse(plain(later, 1003, true, 7));
        cannot(glint, 1004, false, 7);
        assertFalse(plain(later, 1005, true, 9), "the pose of an earlier frame says nothing");
    }

    @Test
    void anOverlayWithoutDepthGoesWithTheMeshUnderIt() {
        KeptDraw.Layers mesh = mesh(0), overlay = mesh(0), glint = mesh(0);
        for (int frame = 1500; frame < 1502; frame++) {
            plain(mesh, frame, true, 5);
            plain(overlay, frame, false, 5);
            cannot(glint, frame, false, 5);
        }
        assertTrue(plain(mesh, 1502, true, 5));
        assertTrue(plain(overlay, 1502, false, 5));
    }

    @Test
    void whatLiesOverAMeshIsWrittenOutWithItWhereThereIsNoGlint() {
        KeptDraw.Layers mesh = mesh(0), overlay = mesh(0), glint = mesh(0);
        int last = 6010;
        for (int frame = 6000; frame <= last; frame++) {
            plain(mesh, frame, true, 21);
            cannot(glint, frame, false, 21);
            boolean out = plain(mesh, frame, true, 22);
            assertEquals(out, plain(overlay, frame, false, 22), "frame " + frame);
            if (frame > 6001) assertTrue(out);
        }
        for (int frame = last + 1; frame < last + 300; frame++) {
            boolean out = frame <= last + KeptDraw.Layers.REMEMBERED_FRAMES;
            assertEquals(out, plain(mesh, frame, true, 22), "the marks must not keep each other alive");
            assertEquals(out, plain(overlay, frame, false, 22));
        }
    }

    @Test
    void meshesThatLieApartUnderOnePoseKeepTheirCopies() {
        KeptDraw.Layers near = mesh(0), far = mesh(5), glint = mesh(0.5F);
        for (int frame = 3000; frame < 3003; frame++) {
            boolean out = plain(near, frame, true, 6);
            if (frame > 3001) assertTrue(out, "seen in the first frame, found with the pose in the second");
            assertFalse(plain(far, frame, true, 6));
            cannot(glint, frame, false, 6);
        }
    }

    @Test
    void aMeshWhoseBoxIsNotKnownMayLieOverAnyOther() {
        KeptDraw.Layers mesh = mesh(5), unknown = new KeptDraw.Layers(), glint = mesh(0);
        unknown.box(null);
        for (int frame = 3500; frame < 3503; frame++) {
            boolean out = plain(unknown, frame, true, 16);
            if (frame > 3501) assertTrue(out);
            assertEquals(out, plain(mesh, frame, false, 16));
            cannot(glint, frame, false, 16);
        }
    }

    @Test
    void aGlintDoesNotGoOnFromBlockToBlock() {
        KeptDraw.Layers[] row = new KeptDraw.Layers[30];
        for (int i = 0; i < row.length; i++) row[i] = mesh(i);
        KeptDraw.Layers glint = mesh(0);
        for (int frame = 4500; frame < 4560; frame++) {
            for (int i = 0; i < row.length; i++) {
                boolean out = plain(row[i], frame, true, 18);
                if (i > 0) assertFalse(out, "block " + i);
            }
            cannot(glint, frame, false, 18);
        }
    }

    @Test
    void aFlatGlintOnAFaceIsFound() {
        KeptDraw.Layers block = mesh(0), glint = new KeptDraw.Layers();
        glint.box(new float[] {1, 0, 0, 1, 1, 1});
        cannot(glint, 4700, false, 19);
        assertTrue(plain(block, 4700, true, 19));
    }

    @Test
    void aBufferFilledAnewHasTheBoxOfItsNewCorners() {
        cannot(mesh(0), KeptDraw.frame(), false, 23);
        KeptDraw kept = new KeptDraw();
        kept.take(corners(0));
        kept.release();
        KeptDraw.Layers moved = kept.take(corners(50));
        cannot(mesh(50), KeptDraw.frame(), false, 24);
        assertTrue(plain(moved, KeptDraw.frame(), true, 24));
    }

    private static LegacyVertices.Snapshot corners(double x) {
        return new LegacyVertices.Snapshot(7, java.util.List.of(new double[] {x, 0, 0}, new double[] {x + 1, 0, 0}, new double[] {x + 1, 1, 1}, new double[] {x, 1, 1}), 0, 0, 1, true);
    }

    @Test
    void manySuchPassesAreStillFoundByTheirBox() {
        KeptDraw.Layers[] glints = new KeptDraw.Layers[100];
        for (int i = 0; i < glints.length; i++) cannot(glints[i] = mesh(i * 3), 4000, false, 4);
        assertTrue(plain(mesh(99 * 3), 4000, true, 4));
        assertTrue(plain(mesh(0), 4000, true, 4));
        assertFalse(plain(mesh(-9), 4000, true, 4));
    }

    @Test
    void aMeshThatWritesNoDepthKeepsItsCopies() {
        KeptDraw.Layers sky = mesh(0);
        for (int frame = 2000; frame < 2010; frame++) {
            assertFalse(plain(sky, frame, false, 3));
            cannot(sky, frame, false, 3);
        }
    }

    @Test
    void aBufferDrawnOnceIsNeverCopied() {
        assertNull(store.get("a"));
        assertEquals(List.of(), made);
    }

    @Test
    void oneCopyForEachStateOfAFrame() {
        for (int frame = 0; frame < 100; frame++) {
            store.get("stencil");
            store.get("colour");
        }
        assertEquals(List.of("colour", "stencil"), made);
        assertEquals("stencil", store.get("stencil"));
        store.release();
        assertEquals(List.of("colour", "stencil"), released);
    }

    @Test
    void aStateThatIsNewEveryTimeEndsTheCopies() {
        for (int i = 0; i < 50; i++) store.get("light " + i);
        assertEquals(KeptDraw.MIN_BAKES, made.size());
        assertEquals(made, released);
    }

    @Test
    void aLongTimeUnderOneStateDoesNotPayForACopyInEveryFrameLater() {
        for (int i = 0; i < 100_000; i++) store.get("night");
        for (int i = 0; i < 5_000; i++) store.get("dusk " + i);
        // up to 60 copies at the start, then six at each of the three to four tries after RETRY_STATE draws
        assertTrue(made.size() <= 90, made.size() + " copies");
    }

    @Test
    void theOldestCopyGoesWhenThereAreTooMany() {
        for (int i = 0; i <= KeptDraw.MAX_COPIES; i++) {
            for (int n = 0; n < 20; n++) store.get("s" + i);
        }
        assertEquals(List.of("s0"), released);
        assertNotNull(store.get("s1"));
    }

    @Test
    void aCopyStillInUseStays() {
        for (int i = 0; i <= KeptDraw.MAX_COPIES; i++) {
            for (int n = 0; n < 20; n++) store.get("s" + i);
            store.get("s0");
        }
        assertEquals(List.of("s1"), released);
    }

    @Test
    void dataThatChangesEveryFrameIsNotCopiedEveryFrame() {
        for (int frame = 0; frame < 100; frame++) {
            store.change();
            for (int n = 0; n < 3; n++) store.get("a");
        }
        assertEquals(KeptDraw.MIN_BAKES, made.size());
        assertEquals(made, released);
    }

    @Test
    void dataDrawnOnceBetweenChangesIsNeverCopied() {
        for (int frame = 0; frame < 100; frame++) {
            store.change();
            assertNull(store.get("a"));
        }
        assertEquals(List.of(), made);
    }

    @Test
    void dataThatStopsChangingIsCopiedAgain() {
        dataThatChangesEveryFrameIsNotCopiedEveryFrame();
        store.change();
        for (int n = 0; n < KeptDraw.RETRY; n++) store.get("a");
        assertNotNull(store.get("a"));
        assertEquals(KeptDraw.MIN_BAKES + 1, made.size());
    }

    @Test
    void whatCannotBeCopiedIsTriedOnce() {
        can = false;
        for (int i = 0; i < 10; i++) assertNull(store.get("a"));
        assertEquals(1, made.size());
    }

    @Test
    void statesThatSettleLaterGetCopies() {
        aStateThatIsNewEveryTimeEndsTheCopies();
        for (int i = 0; i < KeptDraw.RETRY_STATE; i++) store.get("settled");
        assertEquals("settled", store.get("settled"));
        assertEquals(KeptDraw.MIN_BAKES + 1, made.size());
    }

    /** The sky dome of The Betweenlands: one list, a dozen textures and colours in each frame. */
    @Test
    void aListWithManyStatesInAFrameKeepsThemAll() {
        KeptDraw.Store<String, String> list = new KeptDraw.Store<>(copies, KeptDraw.MAX_COPIES);
        for (int frame = 0; frame < 100; frame++) for (int n = 0; n < 12; n++) list.get("texture " + n);
        assertEquals(12, made.size());
        assertEquals(List.of(), released);
    }
}
