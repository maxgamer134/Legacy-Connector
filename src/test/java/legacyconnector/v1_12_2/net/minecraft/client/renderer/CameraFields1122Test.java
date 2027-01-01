package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's EntityRenderer fields: the render distance in blocks and the entity under the crosshair. */
class CameraFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    /** 1.12: farPlaneDistance = the client's own render distance setting times 16, also on a server that sends fewer chunks. */
    @Test
    void theGamesFarPlaneIsSixteenBlocksPerChunkOfRenderDistance() throws Exception {
        var field = EntityRenderer.class.getDeclaredField("instance");
        field.setAccessible(true);
        Object before = field.get(null);
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        field.set(null, renderer);
        try (RunningGame game = new RunningGame()) {
            var distance = Allocated.of(net.minecraft.client.OptionInstance.class);
            Allocated.set(distance, net.minecraft.client.OptionInstance.class, "value", 12);
            Allocated.set(game.minecraft.options, net.minecraft.client.Options.class, "renderDistance", distance);
            assertEquals(192.0F, EntityRenderer.mcc$get$farPlaneDistance(renderer));
            game.minecraft.options.setServerRenderDistance(4);
            assertEquals(192.0F, EntityRenderer.mcc$get$farPlaneDistance(renderer));
        } finally {
            field.set(null, before);
        }
    }

    @Test
    void thePointedEntityIsTheOneUnderTheCrosshair() throws Exception {
        try (RunningGame game = new RunningGame()) {
            EntityRenderer renderer = Allocated.of(EntityRenderer.class);
            assertNull(EntityRenderer.mcc$get$pointedEntity(renderer));
            EntityItem item = Allocated.of(EntityItem.class);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "crosshairPickEntity", Allocated.standingFor(item, BlockPos.ZERO));
            assertSame(item, EntityRenderer.mcc$get$pointedEntity(renderer));
        }
    }
}
