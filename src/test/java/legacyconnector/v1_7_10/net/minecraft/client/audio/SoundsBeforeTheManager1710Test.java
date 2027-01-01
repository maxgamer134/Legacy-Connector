package legacyconnector.v1_7_10.net.minecraft.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod adds to the sounds while it loads (Balkon's Weapon Mod, in postInit): 1.7.10 had its sounds by then, today's game has no sound manager yet. */
class SoundsBeforeTheManager1710Test {
    private Minecraft game;
    private Object before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static java.lang.reflect.Field instance() throws ReflectiveOperationException {
        var field = Minecraft.class.getDeclaredField("instance");
        field.setAccessible(true);
        return field;
    }

    /** The game as the mods find it: there, without its sound manager. */
    @BeforeEach
    void aGameThatIsStarting() throws ReflectiveOperationException {
        before = instance().get(null);
        game = Allocated.of(Minecraft.class);
        instance().set(null, game);
    }

    @AfterEach
    void noGame() throws ReflectiveOperationException {
        instance().set(null, before);
    }

    /** The mods are loaded, and the game has made its sound manager with this event of one sound. */
    private void gameHas(String event, String file) throws ReflectiveOperationException {
        var id = net.minecraft.resources.ResourceLocation.parse(event);
        var events = new WeighedSoundEvents(id, null);
        events.addSound(new net.minecraft.client.resources.sounds.Sound(net.minecraft.resources.ResourceLocation.parse(file), ConstantFloat.of(1), ConstantFloat.of(1), 1,
                net.minecraft.client.resources.sounds.Sound.Type.FILE, false, false, 16));
        var manager = Allocated.of(net.minecraft.client.sounds.SoundManager.class);
        Allocated.set(manager, net.minecraft.client.sounds.SoundManager.class, "registry", new HashMap<>(Map.of(id, events)));
        Allocated.set(game, Minecraft.class, "soundManager", manager);
    }

    @Test
    void anEventAddedToWhileTheModsLoadKeepsTheGamesSounds() throws Exception {
        var handler = new SoundHandler(null, null);
        var add = SoundHandler.class.getDeclaredMethod("loadSoundResource", ResourceLocation.class, SoundList.class);
        add.setAccessible(true);
        var entry = new SoundList.SoundEntry();
        entry.setSoundEntryName("mob.cow.say");
        entry.setSoundEntryType(SoundList.SoundEntry.Type.SOUND_EVENT);
        var list = new SoundList();
        list.setSoundCategory(SoundCategory.PLAYERS);
        list.getSoundList().add(entry);
        var pig = new ResourceLocation("mob.pig.say");
        add.invoke(handler, pig, list);
        var event = handler.getSound(pig);
        assertEquals(SoundCategory.PLAYERS, event.getSoundCategory());
        assertEquals(0, event.func_148721_a());
        assertEquals(SoundHandler.missing_sound, event.func_148720_g());

        gameHas("minecraft:entity.pig.ambient", "minecraft:mob/pig/say1");
        assertEquals(1, event.func_148721_a());
        assertEquals("sounds/mob/pig/say1.ogg", event.func_148720_g().getSoundPoolEntryLocation().getResourcePath());
        gameHas("minecraft:entity.cow.ambient", "minecraft:mob/cow/say1");
        assertEquals("sounds/mob/cow/say1.ogg", event.func_148720_g().getSoundPoolEntryLocation().getResourcePath());
    }
}
