package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.function.BiConsumer;

/** The end of a bake as 1.12.2 had it: a coremod's change of the baked models, then ModelBakeEvent, in one piece on the game's thread. */
final class BakePost1122 {
    private BakePost1122() {}

    /** {@code gameThread} runs a named piece of work there and waits for it. What fails is reported; the event comes after a failed change too. */
    static void post(BiConsumer<String, Runnable> gameThread, Runnable change, Runnable event) {
        try {
            gameThread.accept("ModelBakeEvent", () -> {
                try {
                    change.run();
                } catch (RuntimeException | LinkageError e) {
                    RenderErrors1122.report("a coremod's change of the baked models", e);
                }
                event.run();
            });
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("posting ModelBakeEvent", e);
        }
    }
}
