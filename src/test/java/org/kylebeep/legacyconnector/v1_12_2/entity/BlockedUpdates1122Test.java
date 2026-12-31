package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** An entity whose updates a mod has blocked is not updated, whether it is the mod's own or the game's. */
class BlockedUpdates1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Counting extends Entity {
        int updates;

        public Counting(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }

        @Override
        public void entityInit() {}

        @Override
        public void onUpdate() {
            updates++;
        }

        @Override
        public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {}
    }

    @Test
    void aModsOwn() throws ReflectiveOperationException {
        var thing = HostedMob1122.thing(Counting.class, BlocksLevel.of(Map.of()).withWorldData());
        thing.mcc$entity.tick();
        assertEquals(1, thing.updates);
        Entity.mcc$set$updateBlocked(thing, true);
        thing.mcc$entity.tick();
        assertEquals(1, thing.updates);
        Entity.mcc$set$updateBlocked(thing, false);
        thing.mcc$entity.tick();
        assertEquals(2, thing.updates);
    }

    @Test
    void theGames() throws ReflectiveOperationException {
        var bus = net.neoforged.bus.api.BusBuilder.builder().build();
        bus.addListener(BlockedUpdates1122::ticks);
        var cow = new net.minecraft.world.entity.animal.Cow(EntityType.COW, BlocksLevel.of(Map.of()).withWorldData());
        var view = EntityBridge1122.wrap(cow);
        assertFalse(bus.post(new EntityTickEvent.Pre(cow)).isCanceled());
        Entity.mcc$set$updateBlocked(view, true);
        assertTrue(bus.post(new EntityTickEvent.Pre(cow)).isCanceled());
        Entity.mcc$set$updateBlocked(view, false);
        assertFalse(bus.post(new EntityTickEvent.Pre(cow)).isCanceled());
    }
}
