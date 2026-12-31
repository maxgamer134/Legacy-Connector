package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Vanilla sound names of 1.8's sounds.json (1.7.10's plus the mobs 1.8 added) reach a sound event the game has. */
class SoundNames1710Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The names Beta 1.7.3 to 1.3 used for mobs (EntityCow.getHurtSound: "mob.cowhurt"), and a few others of that time. */
    @Test void namesBefore14AreEventsOfTheGame() {
        TreeSet<String> missing = new TreeSet<>();
        for (String name : List.of("mob.chicken", "mob.chickenhurt", "mob.cow", "mob.cowhurt", "mob.creeper", "mob.creeperdeath", "mob.pig", "mob.pigdeath",
                "mob.sheep", "mob.skeleton", "mob.skeletonhurt", "mob.slime", "mob.slimeattack", "mob.spider", "mob.spiderdeath", "mob.zombie",
                "mob.zombiehurt", "mob.zombiedeath", "mob.ghast.moan", "mob.ghast.scream", "mob.ghast.death", "mob.ghast.affectionate scream",
                "mob.wolf.bark", "mob.wolf.growl", "mob.wolf.howl", "mob.wolf.hurt", "mob.wolf.death", "mob.wolf.panting", "mob.wolf.shake", "mob.wolf.whine",
                "mob.zombiepig.zpig", "random.hurt", "random.drr", "random.splash", "random.door_open", "ambient.cave.cave")) {
            var event = SoundBridge.sound(name);
            if (event == null || !BuiltInRegistries.SOUND_EVENT.containsKey(event.getLocation())) missing.add(name);
        }
        assertEquals(List.of(), List.copyOf(missing));
    }

    /** The strings of 1.2.5's to 1.5.2's own code. */
    @Test void villagersOf125To152() {
        assertEquals("entity.villager.ambient", SoundBridge.sound("mob.villager.default").getLocation().getPath());
        assertEquals("entity.villager.hurt", SoundBridge.sound("mob.villager.defaulthurt").getLocation().getPath());
        assertEquals("entity.villager.death", SoundBridge.sound("mob.villager.defaultdeath").getLocation().getPath());
        assertEquals("entity.player.hurt", SoundBridge.sound("damage.hurtflesh").getLocation().getPath());
    }

    /** A mob whose step sound is "none" plays nothing; the server's sound call once got no event and ended the mob's tick. */
    @Test void noSoundPlaysNothing() {
        for (String name : new String[] {"none", "", null}) {
            assertNull(SoundBridge.sound(name));
            SoundBridge.play(null, null, 0, 0, 0, name, 1, 1); // returns before it asks for the level
        }
    }

    @Test void everyVanillaNameIsAnEventOfTheGame() throws Exception {
        TreeSet<String> missing = new TreeSet<>();
        try (var in = SoundNames1710Test.class.getResourceAsStream("/legacyconnector/sounds-189.tsv")) {
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String name = line.split("\t")[0];
                if (name.startsWith("mob.guardian") || name.startsWith("mob.rabbit")) continue; // new in 1.8
                var event = SoundBridge.sound(name);
                if (event == null || !BuiltInRegistries.SOUND_EVENT.containsKey(event.getLocation())) missing.add(name);
            }
        }
        assertEquals(List.of(), List.copyOf(missing));
    }
}
