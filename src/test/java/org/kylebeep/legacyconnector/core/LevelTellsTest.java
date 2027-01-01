package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener;
import legacyconnector.v1_7_10.net.minecraft.world.IWorldAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** What the game plays and shows is told to the world listeners of both versions, once, and nothing it was told not to play. */
class LevelTellsTest {
    private final List<String> heard = new ArrayList<>(), heard1710 = new ArrayList<>();
    private BlocksLevel level;
    private legacyconnector.v1_12_2.net.minecraft.world.World world;
    private legacyconnector.v1_7_10.net.minecraft.world.World world1710;

    @BeforeEach
    void listeners() throws Exception {
        GameForTests.boot();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        world = WorldBridge1122.wrap(level);
        world.addEventListener((IWorldEventListener) proxy(IWorldEventListener.class, heard));
        world1710 = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        world1710.addWorldAccess((IWorldAccess) proxy(IWorldAccess.class, heard1710));
    }

    private static Object proxy(Class<?> type, List<String> into) {
        return Proxy.newProxyInstance(LevelTellsTest.class.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> {
            switch (m.getName()) {
                case "equals": return p == a[0];
                case "hashCode": return System.identityHashCode(p);
                case "toString": return "listener";
                default:
            }
            StringBuilder line = new StringBuilder(m.getName());
            for (Object o : a) line.append(' ').append(o instanceof legacyconnector.v1_12_2.net.minecraft.util.SoundEvent s ? s.mcc$event().getLocation().getPath() : o);
            into.add(line.toString());
            return null;
        });
    }

    private PlayLevelSoundEvent.AtPosition event() {
        return new PlayLevelSoundEvent.AtPosition(level, new Vec3(1, 2, 3), BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.COW_AMBIENT), SoundSource.NEUTRAL, 0.5F, 1.5F);
    }

    @Test
    void aSoundOfTheGame() {
        LevelTells.place(level, null, 1, 2, 3, event());
        assertEquals(List.of("playSoundToAllNearExcept null entity.cow.ambient NEUTRAL 1.0 2.0 3.0 0.5 1.5"), heard);
        assertEquals(List.of("playSound mob.cow.say 1.0 2.0 3.0 0.5 1.5"), heard1710);
    }

    /** NetHandlerPlayClient.handleSoundEffect of 1.7.10: WorldClient.playSound, which tells no IWorldAccess. */
    @Test
    void aSoundTheServerSentIsNotToldTo1710Again() {
        LevelTells.sent(() -> {
            boolean sent = LevelTells.takeSent();
            assertTrue(sent);
            // what a mod plays while it is asked about the sound is its own
            assertFalse(LevelTells.takeSent());
            LevelTells.place(level, null, 1, 2, 3, event(), sent);
        });
        assertEquals(List.of(), heard1710);
        LevelTells.sent(() -> {}); // one that never came to a level
        assertFalse(LevelTells.takeSent());
        LevelTells.place(level, null, 1, 2, 3, event());
        assertEquals(1, heard1710.size(), heard1710.toString());
    }

    @Test
    void notOneThatWasRefused() {
        var refused = event();
        refused.setCanceled(true);
        assertTrue(LevelTells.playing(null, () -> LevelTells.place(level, null, 1, 2, 3, refused))); // so the world does not tell of it either
        assertTrue(heard.isEmpty());
        assertTrue(heard1710.isEmpty());
        assertFalse(LevelTells.playing(null, () -> {}));
    }

    @Test
    void theNameTheModGaveItsSound() {
        LevelTells.playing("testmod:Moo", () -> LevelTells.place(level, null, 1, 2, 3, event()));
        assertEquals(List.of("playSound testmod:Moo 1.0 2.0 3.0 0.5 1.5"), heard1710);
    }

    @Test
    void aReplacedSoundIsToldByItsOwnName() {
        var lane = (EntitySounds.Lane) (from, except, sound) -> sound.setSound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PIG_AMBIENT));
        EntitySounds.add(lane);
        try {
            LevelTells.playing("testmod:Moo", () -> LevelTells.place(level, null, 1, 2, 3, event()));
        } finally {
            EntitySounds.remove(lane);
        }
        assertEquals(List.of("playSound mob.pig.say 1.0 2.0 3.0 0.5 1.5"), heard1710);
        assertEquals(List.of("playSoundToAllNearExcept null entity.pig.ambient NEUTRAL 1.0 2.0 3.0 0.5 1.5"), heard);
    }

    @Test
    void anEffectByItsOldNumber() {
        BlockPos at = new BlockPos(1, 2, 3);
        LevelTells.effect(level, null, 1018, at, 0);
        LevelTells.effect(level, null, 2001, at, net.minecraft.world.level.block.Block.getId(Blocks.STONE.defaultBlockState()));
        LevelTells.effect(level, null, 3009, at, 0); // copper, which neither game had
        LevelTells.effect(level, null, OldLevelEvents.V1122 | 1006, at, 7);
        assertEquals(3, heard.size(), heard.toString());
        assertTrue(heard.get(0).startsWith("playEvent null 1018 "), heard.toString());
        assertTrue(heard.get(1).startsWith("playEvent null 2001 ") && heard.get(1).endsWith(" 1"), heard.toString());
        assertTrue(heard.get(2).startsWith("playEvent null 1006 ") && heard.get(2).endsWith(" 7"), heard.toString());
        assertEquals(List.of("playAuxSFX null 1009 1 2 3 0", "playAuxSFX null 2001 1 2 3 1"), heard1710);
    }

    @Test
    void theWithersSpawnAndTheCracks() {
        BlockPos at = new BlockPos(1, 2, 3);
        LevelTells.broadcast(level, 1023, at, 0);
        LevelTells.effect(level, null, 1023, at, 0); // what the level sends instead without the gamerule
        LevelTells.cracks(level, 5, at, 4);
        assertEquals(2, heard.size(), heard.toString());
        assertTrue(heard.get(0).startsWith("broadcastSound 1023 "), heard.toString());
        assertTrue(heard.get(1).startsWith("sendBlockBreakProgress 5 ") && heard.get(1).endsWith(" 4"), heard.toString());
        assertEquals(List.of("broadcastSound 1013 1 2 3 0", "destroyBlockPartially 5 1 2 3 4"), heard1710);
    }

    @Test
    void aVersionThatToldItsListenersIsNotAskedAgain() {
        LevelTells.told(org.kylebeep.legacyconnector.v1_12_2.entity.LevelTells1122.LISTENERS, () -> LevelTells.effect(level, null, 1018, BlockPos.ZERO, 0));
        assertTrue(heard.isEmpty(), heard.toString());
        assertEquals(1, heard1710.size(), heard1710.toString()); // the other version's listeners hear of it
        LevelTells.effect(level, null, 1018, BlockPos.ZERO, 0);
        assertEquals(1, heard.size(), heard.toString());
    }
}
