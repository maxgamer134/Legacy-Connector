package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.GameCalls;
import testmod1710.Landed1710;
import testmod1710.Portals1710;

/** A mod's entity and the portals of the game: its own {@code travelToDimension} decides. */
class PortalTravel1710Test {
    private BlocksLevel nether;
    private int looked;
    /** What the game asks for the place behind the portal, which builds one there when there is none. */
    private final Supplier<DimensionTransition> destination = () -> {
        looked++;
        return null;
    };

    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void levels() throws Exception {
        nether = BlocksLevel.of(Map.of()).withServer();
        Allocated.set(nether, Level.class, "dimension", Level.NETHER);
        Allocated.set(nether.getServer(), MinecraftServer.class, "levels", new HashMap<>(Map.of(Level.NETHER, nether, Level.OVERWORLD, BlocksLevel.of(Map.of()))));
    }

    private <T extends Entity> T in(Class<T> type) throws ReflectiveOperationException {
        return HostedMob1710.in(type, nether);
    }

    @Test
    void oneThatRefusesStays() throws Exception {
        var mob = in(Landed1710.Stubborn.class);
        assertTrue(PortalTravel1710.asked(Blocks.NETHER_PORTAL, nether, mob.mcc$entity, destination), "its class was asked");
        assertEquals(List.of(0), mob.asked);
        assertEquals(0, looked, "no portal was looked for, or built");
        mob.mcc$entity.setPortalCooldown(300);
        assertTrue(PortalTravel1710.asked(Blocks.END_PORTAL, nether, mob.mcc$entity, destination));
        assertEquals(List.of(0, 1), mob.asked);
        assertEquals(0, mob.mcc$entity.getPortalCooldown(), "the portal of the End asked in every tick");
    }

    @Test
    void oneThatHandsItOnGoesTheGamesWay() throws Exception {
        var mob = in(Landed1710.Stubborn.class);
        mob.goes = true;
        assertTrue(PortalTravel1710.asked(Blocks.NETHER_PORTAL, nether, mob.mcc$entity, destination));
        assertEquals(List.of(0), mob.asked);
        assertEquals(1, looked);
    }

    @Test
    void theOthersAreNotAsked() throws Exception {
        assertFalse(PortalTravel1710.asked(Blocks.NETHER_PORTAL, nether, in(Portals1710.Walker.class).mcc$entity, destination), "the game's own method");
        var mob = in(Landed1710.Stubborn.class);
        assertFalse(PortalTravel1710.asked(Blocks.END_GATEWAY, nether, mob.mcc$entity, destination));
        Allocated.set(nether.getServer(), MinecraftServer.class, "levels", new HashMap<>(Map.of(Level.NETHER, nether)));
        assertFalse(PortalTravel1710.asked(Blocks.NETHER_PORTAL, nether, mob.mcc$entity, destination), "nowhere to go");
        assertEquals(List.of(), mob.asked);
    }

    /** What the mixin counts on. */
    @Test
    void theGameStillAsksThePortalThere() throws Exception {
        assertEquals(1, GameCalls.in("net/minecraft/world/entity/Entity", "handlePortal", "net/minecraft/world/entity/PortalProcessor", "getPortalDestination"));
        try (var in = PortalTravel1710Test.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("\"EntityAskedToTravel1710Mixin\""));
        }
    }
}
