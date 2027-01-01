package legacyconnector.v1_12_2.net.minecraft.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod adds to the sounds while it loads: 1.12.2 had its sounds by then, today's game has no sound manager yet. */
class SoundsBeforeTheManager1122Test {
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
        var handler = new SoundHandler();
        var pig = new ResourceLocation("entity.pig.ambient");
        assertNull(handler.getAccessor(pig));
        handler.loadSoundResource(pig, new SoundList(java.util.List.of(new Sound("entity.cow.ambient", 1, 1, 1, Sound.Type.SOUND_EVENT, false)), false, null));
        var event = handler.soundRegistry.getObject(pig);
        assertEquals(0, event.getWeight());

        gameHas("minecraft:entity.pig.ambient", "minecraft:mob/pig/say1");
        assertEquals(1, event.getWeight());
        assertEquals("mob/pig/say1", event.cloneEntry().getSoundLocation().getPath());
    }

    /** A list that replaces the event leaves nothing of the game's in it, whenever it comes. */
    @Test
    void aReplacedEventHasOnlyItsOwn() throws Exception {
        var handler = new SoundHandler();
        var pig = new ResourceLocation("entity.pig.ambient");
        handler.loadSoundResource(pig, new SoundList(java.util.List.of(new Sound("entity.cow.ambient", 1, 1, 1, Sound.Type.SOUND_EVENT, false)), true, null));
        gameHas("minecraft:entity.pig.ambient", "minecraft:mob/pig/say1");
        assertEquals(0, handler.soundRegistry.getObject(pig).getWeight());
    }
}
