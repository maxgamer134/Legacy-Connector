package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import testmod1122.FoodOnStickMount1122;

/** A mod that writes the entity a player looks through as a field (a security camera) moves nobody; the method does, as in 1.12.2. */
class CameraField1122Test {
    /** A player that counts how often the game was told to change its view, which also moves it. */
    static class Watched extends ServerPlayer {
        int told;

        Watched() {
            super(null, null, null, null);
        }

        @Override
        public void setCamera(net.minecraft.world.entity.Entity to) {
            told++;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theFieldAlone() throws Exception {
        var player = Allocated.of(Watched.class);
        var view = Allocated.of(EntityPlayerMP.class);
        Allocated.set(view, Entity.class, "mcc$entity", player);
        var zombie = Allocated.of(Zombie.class);
        var camera = Allocated.of(FoodOnStickMount1122.class);
        Allocated.set(camera, Entity.class, "mcc$entity", zombie);
        assertSame(player, player.getCamera());

        EntityPlayerMP.mcc$set$spectatingEntity(view, camera);
        assertSame(zombie, player.getCamera());
        EntityPlayerMP.mcc$set$spectatingEntity(view, view);
        assertSame(player, player.getCamera());
        EntityPlayerMP.mcc$set$spectatingEntity(view, null);
        assertSame(player, player.getCamera());
        assertEquals(0, player.told);

        view.setSpectatingEntity(camera);
        assertEquals(1, player.told);
    }

    /** What the hooks of such a player hold on to in the modern game: each tick's move to the camera, and who is shown to whom. */
    @Test
    void theGameHasThePlaces() throws Exception {
        assertEquals(1, calls("net/minecraft/server/level/ServerPlayer", "tick", "absMoveTo"));
        assertEquals(1, calls("net/minecraft/server/level/ChunkMap$TrackedEntity", "updatePlayer", "broadcastToPlayer"));
    }

    private static int calls(String type, String method, String called) throws Exception {
        var n = new ClassNode();
        try (var bytes = ServerPlayer.class.getClassLoader().getResourceAsStream(type + ".class")) {
            new ClassReader(bytes).accept(n, 0);
        }
        int found = 0;
        for (var m : n.methods) {
            if (!m.name.equals(method)) continue;
            for (var i : m.instructions) if (i instanceof MethodInsnNode c && c.name.equals(called)) found++;
        }
        return found;
    }
}
