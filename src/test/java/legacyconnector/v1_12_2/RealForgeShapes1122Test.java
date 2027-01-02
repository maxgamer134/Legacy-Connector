package legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Supertypes the 1.12.2 game and Forge gave these classes: a mod that casts to one or overrides a hook relies on them. */
class RealForgeShapes1122Test {
    private static void is(Class<?> type, Class<?> supertype) {
        assertTrue(supertype.isAssignableFrom(type), type.getName() + " is a " + supertype.getName());
    }

    @Test
    void gameClasses() {
        is(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityParrot.class, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityFlying.class);
        is(legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.AnvilChunkLoader.class, legacyconnector.v1_12_2.net.minecraft.world.storage.IThreadedFileIO.class);
        is(legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.class, legacyconnector.v1_12_2.net.minecraft.util.ITickable.class);
    }

    @Test
    void forgeClasses() {
        is(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.GenericEvent.class,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.IGenericEvent.class);
        is(legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderException.class,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.EnhancedRuntimeException.class);
        is(legacyconnector.v1_12_2.net.minecraftforge.fml.client.CustomModLoadingErrorDisplayException.class,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.IFMLHandledException.class);
        is(legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.class,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.WorldAccessContainer.class);
    }

    private static final class Entry extends legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry {
        static int inits;

        Entry() {
            super(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityParrot.class, "shape");
        }

        @Override
        public void init() { // public: the build widens the shim, as the loader widens a mod's override
            inits++;
        }
    }

    @Test
    void anEntityEntrysConstructorAsksItsHook() {
        int before = Entry.inits;
        new Entry();
        assertEquals(before + 1, Entry.inits);
    }
}
