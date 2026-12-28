package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.util.TriState;
import org.junit.jupiter.api.Test;

class BlockClickOnceTest {
    @Test
    void theOffHandTurnGetsTheMainHandsAnswer() {
        Object client = new String("player"), server = new String("player");
        var denied = new BlockClickOnce.Answer("1,2,3", false, TriState.FALSE, TriState.DEFAULT);
        BlockClickOnce.mainHand(client, denied);
        assertEquals(denied, BlockClickOnce.offHand(client, "1,2,3"));
        assertNull(BlockClickOnce.offHand(client, "1,2,4"));
        assertNull(BlockClickOnce.offHand(client, null));
        assertNull(BlockClickOnce.offHand(server, "1,2,3"));
    }
}
