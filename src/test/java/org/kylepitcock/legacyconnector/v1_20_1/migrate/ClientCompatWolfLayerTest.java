package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/** WolfModel.createBodyLayer() of 1.20.1 answers the wolf layer 1.21.1 builds from createMeshDefinition. */
class ClientCompatWolfLayerTest {
    @Test
    void theWolfLayerHasTheWolfsParts() {
        var root = ClientCompat.wolfBodyLayer().bakeRoot();
        for (String part : new String[] {"head", "body", "upper_body", "right_hind_leg", "left_front_leg", "tail"}) assertNotNull(root.getChild(part), part);
    }
}
