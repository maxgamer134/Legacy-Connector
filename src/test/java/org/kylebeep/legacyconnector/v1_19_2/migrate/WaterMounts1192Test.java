package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.vehicle.boat.Boat;
import org.junit.jupiter.api.Test;

/** The old rule is for living mounts of the mods whose game had it. */
class WaterMounts1192Test {
    @Test
    void versionsWithTheOldRule() {
        for (String v : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19", "1.19.2")) assertTrue(WaterMounts1192.oldRule(v), v);
        for (String v : List.of("", "1.12.2", "1.7.10", "1.19.4", "1.20.1", "1.21.1", "b1.7.3")) assertFalse(WaterMounts1192.oldRule(v), v);
    }

    @Test
    void livingMountsOnly() {
        assertTrue(WaterMounts1192.living(Horse.class));
        assertTrue(WaterMounts1192.living(Pig.class));
        assertFalse(WaterMounts1192.living(SkeletonHorse.class));
        assertFalse(WaterMounts1192.living(Boat.class));
    }
}
