package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.LoadOrder1710;

/** 1.7.10 saved and read a mob's extended properties before its own data, on one tag that held the old game's keys, and asked what it rides last. */
class LoadOrder1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static CompoundTag save(Entity mob) {
        var tag = new CompoundTag();
        tag.putShort("Air", (short) 300); // the part Entity.saveWithoutId writes
        HostedMob1710.host(mob).addAdditionalSaveData(tag);
        return tag;
    }

    private static LoadOrder1710.Golem load(CompoundTag tag, boolean steer) throws ReflectiveOperationException {
        var mob = HostedMob1710.of(LoadOrder1710.Golem.class);
        mob.steer = steer;
        HostedMob1710.host(mob).readAdditionalSaveData(tag);
        return mob;
    }

    @Test
    void theMountHasTheLastWordInTheSave() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(LoadOrder1710.Golem.class);
        mob.setHealth(7);
        var tag = save(mob);
        assertEquals(List.of("save properties", "save entity", "mount"), mob.log);
        assertEquals(-7F, tag.getFloat("HealF"));
        assertEquals(1, tag.getByte("Kind"));
        assertFalse(tag.contains("Riding"));
        assertNull(Entity.mcc$get$ridingEntity(mob));
        // and what the properties read is what they wrote, not what the layer would add
        assertEquals(-7F, load(tag, true).health);
    }

    @Test
    void whatAPropertyPutsIntoTheTagReachesTheMob() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(LoadOrder1710.Golem.class);
        var back = load(save(mob), true);
        // the layer asks the property which keys are its own by a save that goes nowhere; then the mod's own tag answers, first with its other number
        assertEquals(List.of("load properties", "save properties", "load entity 9 1"), back.log);
        assertNull(Entity.mcc$get$ridingEntity(back), "nothing is left of that save");
    }

    @Test
    void aPropertyFindsTheOldKeysAndTheMobKeepsItsHealth() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(LoadOrder1710.Golem.class);
        mob.steer = false;
        mob.setHealth(7);
        var tag = save(mob);
        assertFalse(tag.contains("HealF"), "only added for the reader");
        var before = tag.copy();
        var back = load(tag, false);
        assertEquals(7F, back.health);
        assertTrue(back.attributes);
        assertEquals(7F, back.getHealth());
        assertEquals(before, tag, "the save itself is left alone");
    }
}
