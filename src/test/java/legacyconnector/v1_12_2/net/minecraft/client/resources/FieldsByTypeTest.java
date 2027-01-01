package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 1.12 mods find fields of these classes by type and give up when two fields match (IC2's ReflectionUtil.getField, used for its texture
 * profiles): each type they look for must stay unique among the declared fields, as in 1.12.
 */
class FieldsByTypeTest {
    private static long declared(Class<?> owner, Class<?> type) {
        return Arrays.stream(owner.getDeclaredFields()).filter(f -> type.isAssignableFrom(f.getType())).count();
    }

    @Test
    void resourceManagerHasOneMapAndOneList() {
        assertEquals(1, declared(SimpleReloadableResourceManager.class, Map.class));
        assertEquals(1, declared(SimpleReloadableResourceManager.class, List.class));
    }

    @Test
    void fallbackManagerHasOneList() {
        assertEquals(1, declared(FallbackResourceManager.class, List.class));
    }

    @Test
    void clientHandlerHasOneList() {
        assertEquals(1, declared(legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.class, List.class));
    }

    @Test
    void localeHasOneMap() {
        // IC2's Localization.getLocaleMap takes the one Map field of Locale (the translation table)
        assertEquals(1, declared(Locale.class, Map.class));
    }

    @Test
    void soundManagerHasLoadedAsItsOneBoolean() throws ReflectiveOperationException {
        // IC2's AudioManagerClient finds SoundManager.loaded as the one boolean field and reads it before playing
        var sound = legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager.class;
        assertEquals(1, Arrays.stream(sound.getDeclaredFields()).filter(f -> f.getType() == boolean.class).count());
        assertEquals(boolean.class, sound.getDeclaredField("loaded").getType());
    }

    @Test
    void soundHandlerHasItsManagerAsTheOneOfThatType() throws ReflectiveOperationException {
        var handler = legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler.class;
        var manager = legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager.class;
        assertEquals(1, Arrays.stream(handler.getDeclaredFields()).filter(f -> f.getType() == manager).count());
        assertEquals(manager, handler.getDeclaredField("sndManager").getType());
    }
}
