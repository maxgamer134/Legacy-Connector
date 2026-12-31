package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnimationItemOverrideList1122Test {
    @Test
    void theWorldGivenThenTheEntitysThenTheClients() {
        assertEquals("given", AnimationItemOverrideList.mcc$first("given", () -> "entity", () -> "client"));
        assertEquals("entity", AnimationItemOverrideList.mcc$first(null, () -> "entity", () -> "client"));
        assertEquals("client", AnimationItemOverrideList.mcc$first(null, () -> null, () -> "client"));
    }
}
