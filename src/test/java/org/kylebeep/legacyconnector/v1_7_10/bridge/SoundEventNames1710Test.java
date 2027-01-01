package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.client.audio.ISound;
import legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory;
import legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler;
import legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.PlaySoundEvent17;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod of 1.7.10 or older hears of the game's sounds by the names of its own time. */
class SoundEventNames1710Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static String then(String now) {
        return SoundNames1710.of(ResourceLocation.parse(now));
    }

    private static String before(String now) {
        return SoundNames1710.before17(ResourceLocation.parse(now));
    }

    private static Map<String, String> table() throws Exception {
        Map<String, String> table = new TreeMap<>();
        try (var in = SoundEventNames1710Test.class.getResourceAsStream("/legacyconnector/sounds-1710.tsv")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (line.startsWith("#")) continue;
                table.put(line.substring(0, line.indexOf('\t')), line.substring(line.indexOf('\t') + 1));
            }
        }
        return table;
    }

    @Test void theNamesAreThoseOf1710() {
        assertEquals("creeper.primed", then("entity.creeper.primed"));
        assertEquals("mob.creeper.say", then("entity.creeper.hurt"));
        assertEquals("game.player.hurt", then("entity.player.hurt"));
        assertEquals("mob.skeleton.say", then("entity.wither_skeleton.ambient"));
        assertEquals("random.door_open", then("block.wooden_door.open"));
        assertEquals("random.chestopen", then("block.chest.open"));
        assertEquals("dig.glass", then("block.glass.break"));
        assertEquals("step.stone", then("block.glass.place"));
        assertEquals("step.anvil", then("block.anvil.step"));
        assertEquals("step.anvil", then("block.anvil.fall"));
        assertEquals("gui.button.press", then("ui.button.click"));
        assertEquals("ambient.weather.rain", then("weather.rain"));
        assertEquals("records.cat", then("music_disc.cat"));
    }

    @Test void aSoundTheOldGameDidNotHaveAndAModsOwnKeepTheirs() {
        assertEquals("entity.warden.roar", then("entity.warden.roar"));
        assertEquals("entity.creeper.primed", then("testmod:entity.creeper.primed"));
    }

    @Test void before17HurtFuseAndGlassHadOtherNames() {
        assertEquals("random.fuse", before("entity.creeper.primed"));
        assertEquals("random.fuse", before("entity.tnt.primed"));
        assertEquals("random.glass", before("block.glass.break"));
        assertEquals("damage.hit", before("entity.player.hurt"));
        assertEquals("damage.fallbig", before("entity.generic.big_fall"));
        assertEquals("liquid.splash", before("entity.player.splash"));
        assertEquals("liquid.swim", before("entity.hostile.swim"));
        assertEquals("random.click", before("ui.button.click"));
        assertEquals("mob.creeper.say", before("entity.creeper.hurt"));
    }

    @Test void everyRowNamesASoundOfTodaysGame() throws Exception {
        TreeSet<String> gone = new TreeSet<>();
        for (String now : table().keySet()) if (!BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse(now))) gone.add(now);
        assertEquals("[]", gone.toString());
    }

    /** A mod that plays a sound of the game by its old name hears the same name back. */
    @Test void anOldNameComesBackAsItself() throws Exception {
        List<String> changed = new ArrayList<>();
        for (String old : new TreeSet<>(table().values())) {
            var event = SoundBridge.sound(old);
            String back = event == null ? "nothing" : SoundNames1710.of(event.getLocation());
            if (!back.equals(old)) changed.add(old + " -> " + (event == null ? "" : event.getLocation().getPath() + " -> ") + back);
        }
        assertEquals("", String.join("\n", changed));
    }

    @Test void theEventCarriesTheOldNameAndHowTheSoundIsPlayed() {
        SoundInstance sound = new SimpleSoundInstance(ResourceLocation.parse("entity.creeper.primed"), SoundSource.HOSTILE, 1.0F, 0.5F, RandomSource.create(1L), true, 7,
                SoundInstance.Attenuation.NONE, 1.5D, 64.0D, -2.5D, false);
        ISound view = SoundHandler.INSTANCE.mcc$legacy(sound);
        var event = new PlaySoundEvent17((SoundManager) null, view, SoundCategory.mcc$of(sound.getSource()));
        assertEquals("creeper.primed", event.name);
        assertSame(view, event.result);
        assertEquals("minecraft:creeper.primed", view.getPositionedSoundLocation().toString());
        assertEquals(true, view.canRepeat());
        assertEquals(7, view.getRepeatDelay());
        assertEquals(ISound.AttenuationType.NONE, view.getAttenuationType());
        assertEquals(1.5F, view.getXPosF());
        assertEquals(-2.5F, view.getZPosF());
    }
}
