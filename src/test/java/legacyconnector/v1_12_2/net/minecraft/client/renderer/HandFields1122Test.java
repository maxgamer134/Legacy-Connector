package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's four hand heights (0 lowered, 1 up) are the modern first-person renderer's. */
class HandFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ItemInHandRenderer hand(RunningGame game) throws ReflectiveOperationException {
        var renderer = Allocated.of(net.minecraft.client.renderer.GameRenderer.class);
        ItemInHandRenderer hand = Allocated.of(ItemInHandRenderer.class);
        Allocated.set(renderer, net.minecraft.client.renderer.GameRenderer.class, "itemInHandRenderer", hand);
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameRenderer", renderer);
        return hand;
    }

    private static Field height(String name) throws ReflectiveOperationException {
        Field field = ItemInHandRenderer.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test
    void theMainHandsHeight() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ItemInHandRenderer hand = hand(game);
            height("mainHandHeight").setFloat(hand, 0.25F);
            assertEquals(0.25F, ItemRenderer.mcc$get$equippedProgressMainHand(null));
            ItemRenderer.mcc$set$equippedProgressMainHand(null, 0.75F);
            assertEquals(0.75F, height("mainHandHeight").getFloat(hand));
        }
    }

    @Test
    void theOffHandsHeight() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ItemInHandRenderer hand = hand(game);
            height("offHandHeight").setFloat(hand, 0.25F);
            assertEquals(0.25F, ItemRenderer.mcc$get$equippedProgressOffHand(null));
            ItemRenderer.mcc$set$equippedProgressOffHand(null, 0.75F);
            assertEquals(0.75F, height("offHandHeight").getFloat(hand));
        }
    }

    @Test
    void theMainHandsHeightOfTheTickBefore() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ItemInHandRenderer hand = hand(game);
            height("oMainHandHeight").setFloat(hand, 0.25F);
            assertEquals(0.25F, ItemRenderer.mcc$get$prevEquippedProgressMainHand(null));
            ItemRenderer.mcc$set$prevEquippedProgressMainHand(null, 0.75F);
            assertEquals(0.75F, height("oMainHandHeight").getFloat(hand));
        }
    }

    @Test
    void theOffHandsHeightOfTheTickBefore() throws Exception {
        try (RunningGame game = new RunningGame()) {
            ItemInHandRenderer hand = hand(game);
            height("oOffHandHeight").setFloat(hand, 0.25F);
            assertEquals(0.25F, ItemRenderer.mcc$get$prevEquippedProgressOffHand(null));
            ItemRenderer.mcc$set$prevEquippedProgressOffHand(null, 0.75F);
            assertEquals(0.75F, height("oOffHandHeight").getFloat(hand));
        }
    }
}
