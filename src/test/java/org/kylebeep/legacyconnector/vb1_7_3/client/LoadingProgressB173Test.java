package org.kylebeep.legacyconnector.vb1_7_3.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Minecraft.a(fd, String, gs) of b1.7.3 calls mk.a(message) and mk.d("") at every change of the world; leaving one has the message "". */
class LoadingProgressB173Test {
    /** Keeps a tip until title and stage are both empty, as Trivia's renderer does (it compares by identity). */
    public static class Tips {
        String title = "", stage = "", tip = "";
        int made;

        public void progressStart(String text) {
            title(text);
        }

        public void progressStartNoAbort(String text) {
            title(text);
        }

        private void title(String text) {
            title = text;
            if (stage == "" && title == "") tip = "";
            if (title != "" && tip == "") tip = "tip " + ++made;
        }

        public void progressStage(String text) {
            stage = text;
            if (stage == "" && title == "") tip = "";
        }
    }

    @Test
    void theNextWorldGetsANewTip() {
        var renderer = new Tips();
        renderer.progressStartNoAbort("Loading level");
        renderer.progressStage("Building terrain");
        renderer.progressStartNoAbort("Loading level");
        assertEquals("tip 1", renderer.tip, "the same loading");
        LoadingProgressB173.worldLeft(renderer);
        assertEquals("", renderer.tip);
        renderer.progressStartNoAbort("Loading level");
        assertEquals("tip 2", renderer.tip);
    }

    @Test
    void aRendererWithoutTheMethodsIsNoError() {
        assertDoesNotThrow(() -> LoadingProgressB173.worldLeft(new Object()));
    }
}
