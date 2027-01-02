package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A provider is asked once a frame (#941). */
class FrameAnswerTest {
    @Test
    void aFrameAsksOnce() {
        var answer = new FrameAnswer<Integer>();
        var provider = new Object();
        int[] asked = {0};
        for (int i = 0; i < 216; i++) assertEquals(1, answer.get(provider, 0.5F, 100, 1, 2, 3, () -> ++asked[0]));
        assertEquals(2, answer.get(provider, 0.75F, 100, 1, 2, 3, () -> ++asked[0])); // the next frame
        assertEquals(3, answer.get(provider, 0.75F, 100, 1, 2, 4, () -> ++asked[0])); // the camera moved
        assertEquals(4, answer.get(provider, 0.75F, 101, 1, 2, 4, () -> ++asked[0]));
        assertEquals(5, answer.get(new Object(), 0.75F, 101, 1, 2, 4, () -> ++asked[0]));
    }

    @Test
    void aSourceThatThrowsIsAskedAgain() {
        var answer = new FrameAnswer<Integer>();
        var provider = new Object();
        answer.get(provider, 0, 0, 0, 0, 0, () -> 1);
        try {
            answer.get(provider, 1, 0, 0, 0, 0, () -> {
                throw new IllegalStateException();
            });
        } catch (IllegalStateException expected) {
        }
        assertEquals(2, answer.get(provider, 1, 0, 0, 0, 0, () -> 2));
    }
}
