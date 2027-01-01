package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

/**
 * A mod's block entity or entity with a method that names a client class, on a dedicated server: the questions asked of its class when the world loads do
 * not load that class, which the server refuses and ended for.
 */
class ServerLookups1165Test {
    static {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** The class a server refuses. */
    public static class ClientOnly {}

    public static class Ticking extends BlockEntity implements TickableBlockEntity1165 {
        public Ticking(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }

        public void draw(ClientOnly stack) {}

        @Override
        public void tick() {}
    }

    /** Its 1.16 body was the game's class's. */
    public abstract static class Leaving extends BlockEntity implements TickableBlockEntity1165 {
        protected Leaving(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }

        public void draw(ClientOnly stack) {}
    }

    public static class Saving extends Marker {
        public Saving(EntityType<?> type, Level level) {
            super(type, level);
        }

        public void draw(ClientOnly stack) {}

        @Override
        public boolean save(CompoundTag tag) {
            return false;
        }
    }

    public static class Plain extends Marker {
        public Plain(EntityType<?> type, Level level) {
            super(type, level);
        }

        public void draw(ClientOnly stack) {}
    }

    /** The class as a server's class loader gives it. */
    private static Class<?> onServer(Class<?> type) throws Exception {
        return new ClassLoader(type.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(ClientOnly.class.getName())) throw new RuntimeException("Attempted to load class " + name + " for invalid dist DEDICATED_SERVER");
                if (!name.equals(type.getName())) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> done = findLoadedClass(name);
                    if (done != null) return done;
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        byte[] bytes = in.readAllBytes();
                        return defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
            }
        }.loadClass(type.getName());
    }

    @Test
    void aBlockEntityIsAskedForItsTickAlone() throws Exception {
        Class<?> ticking = onServer(Ticking.class);
        assertThrows(RuntimeException.class, () -> ticking.getMethod("tick"), "the class the server refuses");
        assertTrue(BlockEntity1165.ownTick(ticking));
        assertTrue(BlockEntity1165.ownTick(Ticking.class));
        assertFalse(BlockEntity1165.ownTick(onServer(Leaving.class)), "only the interface's");
        assertFalse(BlockEntity1165.ownTick(Leaving.class));
        assertFalse(BlockEntity1165.ownTick(BlockEntity.class));
    }

    @Test
    void anEntityIsAskedForItsSaveAlone() throws Exception {
        assertTrue(UnsavedEntities1165.ownSave(onServer(Saving.class)));
        assertTrue(UnsavedEntities1165.ownSave(Saving.class));
        assertFalse(UnsavedEntities1165.ownSave(onServer(Plain.class)));
        assertFalse(UnsavedEntities1165.ownSave(Plain.class));
    }
}
