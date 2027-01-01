package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** The travel of the shims: the teleporter places the traveller once it is there, and not at all when the move was refused. */
class LegacyTravelTest {
    private static final class Being {
        final boolean player;
        String level;
        int x;

        Being(boolean player, String level) {
            this.player = player;
            this.level = level;
        }
    }

    private final Being player = new Being(true, "home");
    private final List<Integer> sent = new ArrayList<>();
    private boolean refuse;
    private int moves;

    /** As the game: a player moves itself and a refusal is not told, another entity is copied and a refusal is null. */
    private Being move(Being e, String to) {
        if (refuse) return e.player ? e : null;
        if (e.level.equals(to)) return e;
        moves++;
        Being there = e.player ? e : new Being(false, to);
        e.level = e.player ? to : "removed";
        return there;
    }

    private Being go(Being e, String to, Consumer<Being> teleporter) {
        return LegacyTravel.go(to, b -> b.level, () -> move(e, to), teleporter, b -> sent.add(b.x));
    }

    @Test
    void theMovementFactorScalesTheArrival() {
        var at = new net.minecraft.world.phys.Vec3(800, 64, -80);
        assertEquals(new net.minecraft.world.phys.Vec3(100, 64, -10), LegacyTravel.scaled(at, 1.0D / 8.0D));
        assertEquals(new net.minecraft.world.phys.Vec3(29999872, 64, -640), LegacyTravel.scaled(new net.minecraft.world.phys.Vec3(2.9e7, 64, -80), 8.0D));
        assertSame(at, LegacyTravel.scaled(at, 1.0D));
        for (double broken : new double[] {0, -8, Double.NaN, Double.POSITIVE_INFINITY}) assertSame(at, LegacyTravel.scaled(at, broken), "a provider that answers " + broken);
    }

    /** 1.12.2: 16 blocks inside the target world's border, also without a scale. */
    @Test
    void theArrivalStaysInsideTheBorder() {
        var border = new net.minecraft.world.level.border.WorldBorder();
        border.setCenter(100, 0);
        border.setSize(200);
        var in = new net.minecraft.world.phys.Vec3(50, 64, -80);
        assertSame(in, LegacyTravel.inside(border, in));
        assertEquals(new net.minecraft.world.phys.Vec3(184, 64, -84), LegacyTravel.inside(border, new net.minecraft.world.phys.Vec3(800, 64, -640)));
        border.setSize(10);
        assertEquals(new net.minecraft.world.phys.Vec3(111, 64, 11), LegacyTravel.inside(border, in));
    }

    /** Entity.changeDimension(dim, teleporter) and 1.7.10's travelToDimension kept the coordinates while the player list's transfer scaled them. */
    @Test
    void everyRouteAsksForTheSameArrival() throws java.io.IOException {
        assertTrue(calls("org/kylebeep/legacyconnector/v1_12_2/bridge/EntityBridge1122", "changeDimension",
                "legacyconnector/v1_12_2/net/minecraft/server/management/PlayerList", "mcc$arrival"));
        // 1.7.10: with the target world's teleporter by the player list's transfers, without one by the bridge itself
        String bridge = "org/kylebeep/legacyconnector/v1_7_10/bridge/EntityBridge", list = "legacyconnector/v1_7_10/net/minecraft/server/management/ServerConfigurationManager";
        assertTrue(calls(list, "transferEntityToWorld", list, "mcc$transfer"));
        for (String transfer : List.of("transferPlayerToDimension", "mcc$transfer")) {
            assertTrue(calls(bridge, "travelToDimension", list, transfer), transfer);
            assertTrue(calls(list, transfer, list, "mcc$arrival"), transfer);
        }
        assertTrue(calls(bridge, "travelToDimension", bridge, "moveToDimension"));
        assertTrue(calls(bridge, "moveToDimension", list, "mcc$arrival"));
    }

    private static boolean calls(String type, String method, String owner, String name) throws java.io.IOException {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = LegacyTravelTest.class.getClassLoader().getResourceAsStream(type + ".class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        for (var m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (var i : m.instructions) {
                if (i instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals(owner) && call.name.equals(name)) return true;
            }
        }
        return false;
    }

    /** The tick that touched the portal ends by putting the player back to the server's last good place, so the place sent has to be that one as well. */
    @Test
    void thePlaceSentIsTheOneTheServerGoesOnFrom() throws java.io.IOException {
        assertEquals(List.of("teleport", "resetPosition"), called("org/kylebeep/legacyconnector/core/LegacyTravel", "tellPlace", "net/minecraft/server/network/ServerGamePacketListenerImpl"));
        for (String[] route : new String[][] {{"org/kylebeep/legacyconnector/v1_12_2/bridge/Travel1122", "syncPosition"},
                {"legacyconnector/v1_7_10/net/minecraft/server/management/ServerConfigurationManager", "mcc$syncPosition"},
                {"org/kylebeep/legacyconnector/v1_13_2/migrate/Teleporters1132", "changeDimension"}, {"org/kylebeep/legacyconnector/vb1_7_3/DimensionsB173", "sync"},
                {"org/kylebeep/legacyconnector/core/LegacyTravel", "onEndPlatform"}}) {
            assertEquals(List.of("tellPlace"), called(route[0], route[1], "org/kylebeep/legacyconnector/core/LegacyTravel").stream().filter("tellPlace"::equals).toList(), route[0]);
            assertEquals(List.of(), called(route[0], route[1], "net/minecraft/server/network/ServerGamePacketListenerImpl"), route[0] + " sends a place past it");
        }
    }

    private static List<String> called(String type, String method, String owner) throws java.io.IOException {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = LegacyTravelTest.class.getClassLoader().getResourceAsStream(type + ".class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        List<String> out = new ArrayList<>();
        for (var m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (var i : m.instructions) if (i instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals(owner)) out.add(call.name);
        }
        return out;
    }

    @Test
    void theTeleporterDecidesWhereThePlayerEnds() {
        assertSame(player, go(player, "nether", b -> b.x = 7));
        assertEquals("nether", player.level);
        assertEquals(List.of(7), sent);
        assertEquals(1, moves);
    }

    @Test
    void aFailedJourneyIsReportedOnceAMinute() {
        assertEquals(true, LegacyTravel.report("a -> nether", 1_000L));
        assertEquals(false, LegacyTravel.report("a -> nether", 1_050L));
        assertEquals(true, LegacyTravel.report("a -> end", 1_050L));
        assertEquals(true, LegacyTravel.report("a -> nether", 61_000L));
    }

    @Test
    void withoutATeleporter() {
        assertSame(player, go(player, "nether", null));
        assertEquals(List.of(), sent);
    }

    @Test
    void aRefusedMoveIsNotPlaced() {
        refuse = true;
        for (Being e : List.of(player, new Being(false, "home"))) {
            assertNull(go(e, "nether", b -> b.x = 7));
            assertEquals("home", e.level);
            assertEquals(0, e.x);
        }
        assertEquals(List.of(), sent);
        assertEquals(0, moves);
    }

    @Test
    void theCopyOfAnotherEntityIsPlaced() {
        Being pig = new Being(false, "home");
        Being there = go(pig, "nether", b -> b.x = 7);
        assertNotSame(pig, there);
        assertEquals(0, pig.x);
        assertEquals(7, there.x);
        assertEquals("removed", pig.level);
        assertEquals(1, moves);
    }

    @Test
    void withinOneLevel() {
        go(player, "home", b -> b.x = 7);
        assertEquals(7, player.x);
        assertEquals(0, moves);
    }

    @Test
    void aTeleporterThatSendsThePlayerOn() {
        go(player, "nether", b -> go(b, "end", c -> c.x = 9));
        assertEquals("end", player.level);
        assertEquals(List.of(9, 9), sent);
        assertEquals(2, moves);
    }

    @Test
    void aTeleporterThatThrows() {
        assertThrows(IllegalStateException.class, () -> go(player, "nether", b -> {
            b.x = 3;
            throw new IllegalStateException();
        }));
        assertEquals("nether", player.level);
        assertEquals(List.of(3), sent);
    }
}
