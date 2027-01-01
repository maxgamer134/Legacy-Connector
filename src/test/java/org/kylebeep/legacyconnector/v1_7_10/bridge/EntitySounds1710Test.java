package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10, {@code World.playSoundAtEntity}: the event names the entity and the old sound; the name is all that is read back. */
class EntitySounds1710Test {
    public static class Ears {
        final List<String> heard = new ArrayList<>();
        String instead;
        boolean refuse;

        @SubscribeEvent
        public void hear(PlaySoundAtEntityEvent event) {
            heard.add((event.entity == null ? "nobody" : event.entity.getClass().getSimpleName()) + " " + event.name + " " + event.volume);
            event.newVolume = 9.0F;
            if (instead != null) event.name = instead;
            if (refuse) event.setCanceled(true);
        }
    }

    private final Ears ears = new Ears();

    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @BeforeEach
    void listen() {
        MinecraftForge.EVENT_BUS.register(ears);
    }

    @AfterEach
    void stop() {
        MinecraftForge.EVENT_BUS.unregister(ears);
    }

    private static PlayLevelSoundEvent.AtPosition played(SoundEvent sound) {
        return new PlayLevelSoundEvent.AtPosition(null, Vec3.ZERO, Holder.direct(sound), SoundSource.NEUTRAL, 0.5F, 1.0F);
    }

    private static final class ACow extends net.minecraft.world.entity.animal.Cow implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        ACow(net.minecraft.world.level.Level level) {
            super(EntityType.COW, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static Entity cow() throws ReflectiveOperationException {
        return new ACow(BlocksLevel.of(Map.of()).withWorldData());
    }

    @Test
    void aMobsSoundIsHeardWithTheMobAndTheOldName() throws ReflectiveOperationException {
        var sound = played(SoundEvents.COW_AMBIENT);
        EntitySounds1710.LANE.ask(cow(), null, sound);
        assertEquals(List.of("EntityCow mob.cow.say 0.5"), ears.heard);
        assertFalse(sound.isCanceled());
        assertEquals(SoundEvents.COW_AMBIENT, sound.getSound().value());
        assertEquals(0.5F, sound.getNewVolume(), "1.7.10 never read the new volume");
    }

    @Test
    void anotherNameAndARefusalReachTheGame() throws ReflectiveOperationException {
        ears.instead = "mob.pig.say";
        var sound = played(SoundEvents.COW_AMBIENT);
        EntitySounds1710.LANE.ask(cow(), null, sound);
        assertEquals(SoundEvents.PIG_AMBIENT, sound.getSound().value());
        ears.refuse = true;
        EntitySounds1710.LANE.ask(cow(), null, sound);
        assertTrue(sound.isCanceled());
    }

    public static class OlderEars {
        final List<String> heard = new ArrayList<>();
        String instead;

        @SubscribeEvent
        public void hear(PlaySoundAtEntityEvent event) {
            heard.add(event.name);
            if (instead != null) event.name = instead;
        }
    }

    @Test
    void eachModHearsTheNamesOfItsOwnGame() throws ReflectiveOperationException {
        assertTrue(EntitySounds1710.before17("1.6.4") && EntitySounds1710.before17("1.4.7") && EntitySounds1710.before17("1.5.2"));
        assertFalse(EntitySounds1710.before17("1.7.10") || EntitySounds1710.before17("1.7.2") || EntitySounds1710.before17("") || EntitySounds1710.before17("1.12.2"));
        var older = new OlderEars();
        var rule = EntitySounds1710.before17;
        MinecraftForge.EVENT_BUS.register(older);
        try {
            EntitySounds1710.before17 = c -> c == OlderEars.class;
            var fuse = played(SoundEvents.CREEPER_PRIMED);
            EntitySounds1710.LANE.ask(cow(), null, fuse);
            assertEquals(List.of("random.fuse"), older.heard);
            assertEquals(List.of("EntityCow creeper.primed 0.5"), ears.heard);
            assertEquals(SoundEvents.CREEPER_PRIMED, fuse.getSound().value(), "nobody changed it");
            older.instead = "mob.pig.say";
            EntitySounds1710.LANE.ask(cow(), null, fuse);
            assertEquals("EntityCow mob.pig.say 0.5", ears.heard.get(1));
            assertEquals(SoundEvents.PIG_AMBIENT, fuse.getSound().value());
        } finally {
            EntitySounds1710.before17 = rule;
            MinecraftForge.EVENT_BUS.unregister(older);
        }
    }

    @Test
    void aSoundOfNoEntityWasNoEventIn1710() {
        EntitySounds1710.LANE.ask(null, null, played(SoundEvents.STONE_PLACE));
        assertEquals(List.of(), ears.heard);
    }

    @Test
    void aModsOwnCallKeepsItsName() {
        assertEquals("testmod:Roar", EntitySounds1710.asked(null, "testmod:Roar", 1.0F, 1.0F));
        assertEquals(List.of("nobody testmod:Roar 1.0"), ears.heard);
        ears.refuse = true;
        assertNull(EntitySounds1710.asked(null, "testmod:Roar", 1.0F, 1.0F));
    }
}
