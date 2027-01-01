package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** 1.7.10 had a boat's bow at its side: its yaw is today's less 90, for a mod's renderer and for the boat of the game drawn in its place. */
class BoatYaw1710Test {
    private static BlocksLevel level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.entities();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
    }

    /** What a mod's own boat renderer is told is what it reads of the boat itself, a mod's boat or a player's. */
    @Test
    void aModsRendererIsGivenTheOldYaw() {
        var made = new EntityBoat(World.mcc$wrap(level), 0.5D, 64.0D, 0.5D);
        Entity.mcc$set$rotationYaw(made, 30.0F);
        Entity.mcc$set$prevRotationYaw(made, 10.0F);
        assertEquals(30.0F, LegacyEntityRenderer.oldYaw(made, made.mcc$entity, 1.0F));
        assertEquals(20.0F, LegacyEntityRenderer.oldYaw(made, made.mcc$entity, 0.5F));
        var players = EntityType.BOAT.create(level);
        players.setYRot(120.0F);
        players.yRotO = 120.0F;
        var seen = EntityBridge.wrap(players);
        assertEquals(30.0F, Entity.mcc$get$rotationYaw(seen));
        assertEquals(30.0F, LegacyEntityRenderer.oldYaw(seen, players, 0.25F));
        var cart = EntityType.CHEST_MINECART.create(level);
        cart.setYRot(70.0F);
        cart.yRotO = 70.0F;
        assertEquals(70.0F, LegacyEntityRenderer.oldYaw(EntityBridge.wrap(cart), cart, 1.0F), "only boats differ");
    }

    /** One made without a world, to be drawn in a window. */
    @Test
    void theBoatDrawnForOneWithoutAWorld() {
        var old = new EntityBoat((World) null);
        Entity.mcc$set$rotationYaw(old, 30.0F);
        Entity.mcc$set$prevRotationYaw(old, 10.0F);
        var drawn = EntityType.BOAT.create(level);
        DrawOnly1710.place(old, drawn);
        assertEquals(120.0F, drawn.getYRot());
        assertEquals(100.0F, drawn.yRotO);
    }
}
