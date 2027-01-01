package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The values an entity joins with are in the first packet; up to 1.19.2 they were not sent again in the first tick. */
class FirstEntityData1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static boolean sentAgain(String version) throws ReflectiveOperationException {
        ArmorStand entity = new ArmorStand(EntityType.ARMOR_STAND, BlocksLevel.of(Map.of()));
        entity.setNoBasePlate(true);
        FirstEntityData1201.taken(entity, version);
        return entity.getEntityData().isDirty();
    }

    @Test
    void theFirstPacketSettlesTheValues() throws ReflectiveOperationException {
        for (String version : new String[] {"1.13.2", "1.14.4", "1.16.5", "1.18.2", "1.19.2"}) assertEquals(false, sentAgain(version), version);
        for (String version : new String[] {"1.20.1", "", "1.12.2"}) assertEquals(true, sentAgain(version), version);
    }

    @Test
    void whatChangesLaterIsSent() throws ReflectiveOperationException {
        ArmorStand entity = new ArmorStand(EntityType.ARMOR_STAND, BlocksLevel.of(Map.of()));
        entity.setNoBasePlate(true);
        FirstEntityData1201.taken(entity, "1.16.5");
        entity.setShowArms(true);
        assertEquals(1, entity.getEntityData().packDirty().size());
    }
}
