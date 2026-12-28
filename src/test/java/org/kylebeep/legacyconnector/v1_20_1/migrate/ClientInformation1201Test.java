package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.advancements.criterion.FishingHookPredicate;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientInformation1201Test {
    @Test
    void thePacketAnswersEachSettingOfItsInformation() {
        var info = new ClientInformation("de_de", 9, ChatVisiblity.SYSTEM, true, 5, HumanoidArm.LEFT, false, true);
        var packet = ClientInformation1201.packet(info);
        assertSame(info, packet.information());
        assertEquals("de_de", ClientInformation1201.language(packet));
        assertEquals(9, ClientInformation1201.viewDistance(packet));
        assertEquals(ChatVisiblity.SYSTEM, ClientInformation1201.chatVisibility(packet));
        assertTrue(ClientInformation1201.chatColors(packet));
        assertEquals(5, ClientInformation1201.modelCustomisation(packet));
        assertEquals(HumanoidArm.LEFT, ClientInformation1201.mainHand(packet));
        assertFalse(ClientInformation1201.textFilteringEnabled(packet));
        assertTrue(ClientInformation1201.allowsListing(packet));
    }

    @Test
    void aFishingHookPredicateWithoutAnAnswerIsFalse() {
        assertFalse(RemovedCalls1201.inOpenWater(FishingHookPredicate.ANY));
        assertFalse(RemovedCalls1201.inOpenWater(FishingHookPredicate.inOpenWater(false)));
        assertTrue(RemovedCalls1201.inOpenWater(FishingHookPredicate.inOpenWater(true)));
    }
}
