package legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.living.LivingSpawnEvent$SpecialSpawn;
import legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.player.BonemealEvent;
import legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.player.FillBucketEvent;
import legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.player.UseHoeEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 4 (Minecraft 1.3): a handler that did the work itself calls {@code setHandeled()} (BuildCraft 3.2 fills its oil bucket so). */
class Handled132Test {
    @Test
    void whatAHandlerDidIsTheResultOfTheEvent() throws Exception {
        GameForTests.boot();
        var bucket = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.FillBucketEvent(null, null, null, null);
        assertFalse(FillBucketEvent.isHandeled(bucket));
        FillBucketEvent.setHandeled(bucket);
        assertTrue(FillBucketEvent.isHandeled(bucket));
        assertEquals(Event.Result.ALLOW, bucket.getResult());
        assertFalse(bucket.isCanceled());

        var hoe = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.UseHoeEvent(null, null, null, 1, 2, 3);
        assertFalse(UseHoeEvent.isHandeled(hoe));
        UseHoeEvent.setHandeled(hoe);
        assertTrue(UseHoeEvent.isHandeled(hoe));
        assertEquals(Event.Result.ALLOW, hoe.getResult());

        var meal = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent(null, null, null, 1, 2, 3);
        assertFalse(BonemealEvent.isHandeled(meal));
        BonemealEvent.setHandeled(meal);
        assertTrue(BonemealEvent.isHandeled(meal));
        assertEquals(Event.Result.ALLOW, meal.getResult());

        var pickup = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent(null, null);
        assertFalse(EntityItemPickupEvent.isHandled(pickup));
        EntityItemPickupEvent.setHandled(pickup);
        assertTrue(EntityItemPickupEvent.isHandled(pickup));
        assertEquals(Event.Result.ALLOW, pickup.getResult());
    }

    @Test
    void aMobAHandlerSetUpIsLeftAlone() throws Exception {
        GameForTests.boot();
        var spawn = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.SpecialSpawn(null, null, 0, 0, 0);
        assertFalse(LivingSpawnEvent$SpecialSpawn.isHandeled(spawn));
        LivingSpawnEvent$SpecialSpawn.setHandeled(spawn);
        assertTrue(LivingSpawnEvent$SpecialSpawn.isHandeled(spawn));
        assertTrue(spawn.isCanceled());
    }
}
