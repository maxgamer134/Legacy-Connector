package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;

/** The head roll a legacy flying pose wrote onto the player's model is gone when vanilla poses the model again (#103). */
class PoseLeftoversTest {
    @Test
    void onlyThePartsALegacyPoseWroteStartFromTheirBuiltInPoseAgain() {
        ModelPart head = new ModelPart(List.of(), Map.of()), body = new ModelPart(List.of(), Map.of());
        head.zRot = 0.5F;
        head.x = 2.0F;
        body.zRot = 0.25F; // another mod's: not ours to reset
        PoseLeftovers.wrote(head);
        PoseLeftovers.takeBack(head, body, null);
        assertEquals(0.0F, head.zRot);
        assertEquals(0.0F, head.x);
        assertEquals(0.25F, body.zRot);
        head.zRot = 0.1F;
        PoseLeftovers.takeBack(head);
        assertEquals(0.1F, head.zRot, "taken back once: what is written later by others stays");
    }
}
