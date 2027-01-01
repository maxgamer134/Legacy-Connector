package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A hit on a mod's mob asks the mod to wear the mob's armour (damageArmor), once and by the whole hit. */
class OwnArmour1710Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    void theModsMobWearsItsArmour() throws Exception {
        var mob = new testmod1710.Plated1710();
        var host = new LegacyMobHost((EntityType) EntityType.PIG, BlocksLevel.of(Map.of()), mob);
        host.getDamageAfterArmorAbsorb(new DamageSource(Holder.direct(new DamageType("test", 0.0F))), 20.0F);
        assertEquals(List.of(20.0F), mob.worn);
    }
}
