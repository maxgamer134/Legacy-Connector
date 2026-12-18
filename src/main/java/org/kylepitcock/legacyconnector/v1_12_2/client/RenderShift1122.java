package org.kylepitcock.legacyconnector.v1_12_2.client;

/**
 * Whether RenderWorldLastEvent is being posted on the render thread, and whether a mod's handlers draw it moved down by the dimension floor.
 * Kept apart from {@link ClientEvents1122} so the event bus (and tests) can ask without loading a class that names client types.
 */
public final class RenderShift1122 {
    public static volatile boolean worldLast;

    /**
     * Mods whose world-last drawing uses positions their own shifted deep-layer generation pass recorded (legacy y, floor at 0). The
     * layer cannot tell those from world positions (both are plain numbers), and almost every mod draws world positions there (entities,
     * tile entities, particles, the camera), so none by default; a compatibility patch may name one
     * (mod-specific: {@code compat/mods/customoregen}).
     */
    public static volatile java.util.function.Predicate<String> generationSpaceDrawing =
            org.kylepitcock.legacyconnector.compat.mods.customoregen.GenerationSpaceDrawing::drawsGenerationCoordinates;

    private RenderShift1122() {}

    /** Whether a handler of {@code modId} draws world-last moved down by the dimension floor ({@code shiftedGenerator}: it has a shifted pass). */
    public static boolean shiftsWorldLast(String modId, boolean shiftedGenerator) {
        return shiftedGenerator && modId != null && generationSpaceDrawing.test(modId);
    }
}
