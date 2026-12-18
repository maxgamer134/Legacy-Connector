package org.kylepitcock.legacyconnector.compat.mods.customoregen;

/**
 * Mod-specific (CustomOreGen, 1.12.2, #295): its debug wireframes are built from the positions its generators wrote during the shifted
 * deep-layer pass (legacy y, the floor at 0), so its {@code RenderWorldLastEvent} drawing is moved down by the dimension floor to line up
 * with the veins. The generic layer moves no mod ({@code RenderShift1122.shiftsWorldLast}). Remove this class and its use as
 * {@code RenderShift1122.generationSpaceDrawing} to drop the exception.
 */
public final class GenerationSpaceDrawing {
    private GenerationSpaceDrawing() {}

    /** Whether the mod's world-last drawing uses coordinates of the shifted generation pass (CustomOreGen's mod id is "CustomOreGen"). */
    public static boolean drawsGenerationCoordinates(String modId) {
        return "customoregen".equalsIgnoreCase(modId);
    }
}
