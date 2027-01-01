package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.Explosion;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ExplosionEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Blast1122;

/** 1.12.2's explosion handed itself to the events, the blocks, the entities and the damage: a mod's own class is asked there. */
class OwnExplosion1122Test {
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
        world = WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
    }

    private static net.minecraft.core.BlockPos at(int x) {
        return new net.minecraft.core.BlockPos(x, 0, 0);
    }

    @Test
    void itIsTheModsObjectEverywhere() {
        var own = new Blast1122(world, 4);
        assertSame(own, Explosion.mcc$of(world, null, own.mcc$modern()));
    }

    @Test
    void anExplosionOfTheGameHasOneObject() {
        var modern = new net.minecraft.world.level.Explosion(level, null, 0, 0, 0, 3, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var first = Explosion.mcc$of(world, null, modern);
        assertSame(first, Explosion.mcc$of(world, null, modern));
        assertEquals(3, first.mcc$size());
    }

    @Test
    void whoItSaysPlacedItDoesTheDamage() throws Exception {
        var own = new Blast1122(world, 4);
        own.by = (EntityLivingBase) EntityBridge1122.wrap(AServerPlayer.of(level, GameType.SURVIVAL));
        assertNotNull(own.by);
        assertSame(own.by.mcc$modern(), own.mcc$modern().damageSource.getEntity());
    }

    @Test
    void aHandlerTakesOutAndPutsIn() throws Exception {
        var own = new Blast1122(world, 4);
        var modern = own.mcc$modern();
        modern.getToBlow().addAll(List.of(at(1), at(2)));
        var near = AServerPlayer.of(level, GameType.SURVIVAL);
        var far = AServerPlayer.of(level, GameType.SURVIVAL);
        List<net.minecraft.world.entity.Entity> hit = new ArrayList<>(List.of(near));
        var listener = new Listener(event -> {
            assertSame(own, event.getExplosion());
            assertEquals(2, event.getAffectedBlocks().size());
            event.getAffectedBlocks().remove(new BlockPos(1, 0, 0));
            event.getAffectedBlocks().add(new BlockPos(9, 0, 0));
            List<Entity> entities = event.getAffectedEntities();
            entities.clear();
            entities.add(EntityBridge1122.wrap(far));
        });
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            WorldEvents1122.detonate(world, own, hit);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(at(2), at(9)), modern.getToBlow());
        assertEquals(1, hit.size());
        assertSame(far, hit.get(0));
    }

    @Test
    void thePushedPlayersAreInTheObjectOfTheEvent() throws Exception {
        var modern = new net.minecraft.world.level.Explosion(level, null, 0, 0, 0, 3, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        var kept = Explosion.mcc$of(world, null, modern);
        assertEquals(0, kept.getPlayerKnockbackMap().size());
        modern.getHitPlayers().put(AServerPlayer.of(level, GameType.SURVIVAL), new net.minecraft.world.phys.Vec3(1, 2, 3));
        assertEquals(1, kept.getPlayerKnockbackMap().size());
    }
}
