package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Animals1710;

/** A mob of the natural spawner is announced to 1.7.10 mods before it is set up (industrialcraft gives zombies its gear there), and nothing else is. */
class SpecialSpawns1710Test {
    /** A mod's handler. */
    public static final class Handler {
        final List<LivingSpawnEvent.SpecialSpawn> heard = new ArrayList<>();
        boolean cancel;

        @SubscribeEvent
        public void on(LivingSpawnEvent.SpecialSpawn event) {
            heard.add(event);
            if (cancel) event.setCanceled(true);
        }
    }

    private final Handler handler = new Handler();

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
    }

    @AfterEach
    void unregister() {
        MinecraftForge.EVENT_BUS.unregister(handler);
    }

    private static FinalizeSpawnEvent spawn(HostedMob1710 mob, MobSpawnType type) throws ReflectiveOperationException {
        var event = new FinalizeSpawnEvent(mob, BlocksLevel.of(Map.of()), 1.5, 64, -2.5, null, type, null, null);
        SpecialSpawns1710.announce(event);
        return event;
    }

    @Test
    void aNaturalSpawnIsAnnounced() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.register(handler);
        var mob = HostedMob1710.of(Animals1710.Squid.class);
        assertFalse(spawn(HostedMob1710.host(mob), MobSpawnType.NATURAL).isCanceled());
        assertEquals(1, handler.heard.size());
        var heard = handler.heard.get(0);
        assertSame(mob, heard.entityLiving);
        assertEquals(1.5F, heard.x);
        assertEquals(64F, heard.y);
        assertEquals(-2.5F, heard.z);
    }

    @Test
    void aCancelledOneIsNotSetUp() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.register(handler);
        handler.cancel = true;
        assertTrue(spawn(HostedMob1710.host(HostedMob1710.of(Animals1710.Squid.class)), MobSpawnType.NATURAL).isCanceled());
    }

    @Test
    void aSummonedOrBredMobIsNot() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.register(handler);
        var mob = HostedMob1710.host(HostedMob1710.of(Animals1710.Squid.class));
        for (var type : List.of(MobSpawnType.COMMAND, MobSpawnType.BREEDING, MobSpawnType.STRUCTURE, MobSpawnType.SPAWNER, MobSpawnType.CHUNK_GENERATION)) spawn(mob, type);
        assertEquals(List.of(), handler.heard);
    }
}
