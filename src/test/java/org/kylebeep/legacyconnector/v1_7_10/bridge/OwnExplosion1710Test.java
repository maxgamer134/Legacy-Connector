package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition;
import legacyconnector.v1_7_10.net.minecraft.world.Explosion;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.ExplosionEvent;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Blast1710;

/** 1.7.10's explosion handed itself to the events, the entities and the damage: a mod's own class is asked there. */
class OwnExplosion1710Test {
    public static final class Listener {
        private final Consumer<ExplosionEvent.Detonate> does;

        Listener(Consumer<ExplosionEvent.Detonate> does) {
            this.does = does;
        }

        @SubscribeEvent
        public void onDetonate(ExplosionEvent.Detonate event) {
            does.accept(event);
        }
    }

    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @BeforeEach
    void enter() throws Exception {
        level = BlocksLevel.of(Map.of()).withServer().withDamage().withWorldData();
        world = World.mcc$wrap(level);
    }

    private static net.minecraft.core.BlockPos at(int x) {
        return new net.minecraft.core.BlockPos(x, 0, 0);
    }

    @Test
    void itIsTheModsObjectEverywhere() {
        var own = new Blast1710(world, 4);
        assertSame(own, EventBridge1710.legacyExplosion(world, own.mcc$modern(List.of())));
        var modern = new net.minecraft.world.level.Explosion(level, null, 0, 0, 0, 3, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        assertSame(EventBridge1710.legacyExplosion(world, modern), EventBridge1710.legacyExplosion(world, modern));
    }

    @Test
    void whoItSaysPlacedItDoesTheDamage() throws Exception {
        var own = new Blast1710(world, 4);
        own.by = (EntityLivingBase) EntityBridge.wrap(AServerPlayer.of(level, GameType.SURVIVAL));
        assertNotNull(own.by);
        assertSame(own.by.mcc$entity(), own.mcc$modern(List.of()).damageSource.getEntity());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aHandlerTakesOutAndPutsIn() throws Exception {
        var own = new Blast1710(world, 4);
        var modern = own.mcc$modern(List.of(at(1), at(2)));
        var near = AServerPlayer.of(level, GameType.SURVIVAL);
        var far = AServerPlayer.of(level, GameType.SURVIVAL);
        List<net.minecraft.world.entity.Entity> hit = new ArrayList<>(List.of(near));
        var listener = new Listener(event -> {
            assertSame(own, event.explosion);
            assertEquals(2, event.explosion.affectedBlockPositions.size());
            event.explosion.affectedBlockPositions.remove(new ChunkPosition(1, 0, 0));
            event.explosion.affectedBlockPositions.add(new ChunkPosition(9, 0, 0));
            event.getAffectedEntities().clear();
            event.getAffectedEntities().add(EntityBridge.wrap(far));
        });
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            EventBridge1710.detonate(world, own, modern.getToBlow(), hit);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(at(2), at(9)), modern.getToBlow());
        assertEquals(1, hit.size());
        assertSame(far, hit.get(0));
    }
}
