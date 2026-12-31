package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LootingLevelEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;

/** 1.12.2's looting level of a kill, asked for the loot of the game's own mobs. */
class LootingAsk1122Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.living();
    }

    public static class Lucky {
        int asked;

        @SubscribeEvent
        public void onLooting(LootingLevelEvent event) {
            asked++;
            event.setLootingLevel(event.getLootingLevel() + 3);
        }
    }

    @Test
    void aHandlerRaisesTheLevelOfAMobOfTheGame() throws Exception {
        var cow = EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData());
        var fall = new DamageSource(Holder.direct(new DamageType("generic", 0)));
        var cause = new DamageSource(Holder.direct(new DamageType("mob", 0)), EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData()));
        Lucky lucky = new Lucky();
        MinecraftForge.EVENT_BUS.register(lucky);
        try {
            assertEquals(4, ForgeEvents1122.lootingLevel(cow, cause, 1));
            assertEquals(0, ForgeEvents1122.lootingLevel(cow, fall, 0), "nobody killed it");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(lucky);
        }
        assertEquals(1, lucky.asked);
        assertEquals(1, ForgeEvents1122.lootingLevel(cow, cause, 1));
    }

    private static boolean names(Class<?> c) throws Exception {
        try (var in = c.getResourceAsStream(c.getName().substring(c.getName().lastIndexOf('.') + 1) + ".class")) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains(Looting1122.EVENT.replace('.', '/'));
        }
    }

    @Test
    void onlyTheListenerNamesTheEventOlderBuildsLack() throws Exception {
        assertFalse(names(Looting1122.class));
        assertFalse(names(ForgeEvents1122.class));
        assertTrue(names(Looting1122.Listener.class));
    }
}
