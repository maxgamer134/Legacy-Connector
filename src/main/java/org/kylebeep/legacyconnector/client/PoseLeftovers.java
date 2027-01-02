package org.kylebeep.legacyconnector.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;

/**
 * Takes back what a legacy pose left on a modern model part. The modern player model is one object drawn for every frame (and every player), and vanilla
 * sets only some of a part's fields each time it poses it: the head's roll, its sideways place and the body's roll are never written again. A legacy
 * pose copied onto those parts (a flying animation that rolls the head) therefore stayed after the pose ended. The legacy pose names the parts it
 * writes, and before vanilla next poses the model they get their built-in pose back. Legacy armor copies the wearer's modern pose, so it follows.
 * Render thread only.
 */
public final class PoseLeftovers {
    private static final Set<ModelPart> WRITTEN = Collections.newSetFromMap(new WeakHashMap<>());

    private PoseLeftovers() {}

    /** A legacy pose wrote this part's place or angles. */
    public static void wrote(ModelPart part) {
        WRITTEN.add(part);
    }

    /** Before vanilla poses these parts: the ones a legacy pose wrote start from their built-in pose again. */
    public static void takeBack(ModelPart... parts) {
        if (WRITTEN.isEmpty()) return;
        for (ModelPart part : parts) {
            if (part != null && WRITTEN.remove(part)) part.resetPose();
        }
    }
}
