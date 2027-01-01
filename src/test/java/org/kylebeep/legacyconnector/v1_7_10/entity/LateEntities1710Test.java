package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.7.10 entity registered after the game closed its registries is not saved as something else. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.HostTypesForTests.class)
class LateEntities1710Test {
    static class Thing extends Entity {
        public Thing(World world) { super(world); }
        @Override public void entityInit() {}
        @Override public void readEntityFromNBT(NBTTagCompound tag) {}
        @Override public void writeEntityToNBT(NBTTagCompound tag) {}
    }
    static class InTime extends Thing { public InTime(World world) { super(world); } }
    static class Closing extends Thing { public Closing(World world) { super(world); } }
    static class Closed extends Thing { public Closed(World world) { super(world); } }

    private MappedRegistry<EntityType<?>> types;
    private Map<EntityType<?>, net.minecraft.core.Holder.Reference<EntityType<?>>> pending;
    private BlocksLevel level;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void open() throws ReflectiveOperationException {
        GameForTests.living();
        types = (MappedRegistry<EntityType<?>>) (MappedRegistry<?>) BuiltInRegistries.ENTITY_TYPE;
        pending = types.unregisteredIntrusiveHolders;
        types.unfreeze();
        LegacyHosts.registerFallbacks();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
    }

    @AfterEach
    void reopen() {
        types.unregisteredIntrusiveHolders = pending;
        types.unfreeze();
    }

    private static void register(Class<? extends Entity> cls, String name) {
        LegacyHosts.register(cls, name, "lateentities1710", "LateEntities." + name, 64, 3, true);
    }

    /** What the world gets for an entity the mod makes and spawns: its saved tag, or null when it is not saved. */
    private CompoundTag saved(Entity made) {
        var host = (net.minecraft.world.entity.Entity) LegacyHosts.adopt(made, World.mcc$wrap(level));
        assertNotNull(host, "it can be spawned");
        var tag = new CompoundTag();
        return host.saveAsPassenger(tag) ? tag : null;
    }

    @Test
    void oneRegisteredInTimeIsSavedUnderItsName() {
        register(InTime.class, "in_time");
        assertEquals("lateentities1710:in_time", saved(new InTime(null)).getString("id"));
    }

    /**
     * As in the game, where a hosted mod may still build a type when the registry is closed (MappedRegistryIntrusiveHolderMixin, which no unit test
     * applies): the type is made and then refused. Here the registry closes in the moment the type is built.
     */
    @Test
    void aRefusedOneComesBackAsNothingElse() {
        types.unregisteredIntrusiveHolders = new IdentityHashMap<>(pending) {
            @Override
            public net.minecraft.core.Holder.Reference<EntityType<?>> computeIfAbsent(EntityType<?> key,
                    Function<? super EntityType<?>, ? extends net.minecraft.core.Holder.Reference<EntityType<?>>> make) {
                var made = super.computeIfAbsent(key, make);
                types.frozen = true;
                return made;
            }
        };
        try {
            register(Closing.class, "closing");
        } catch (IllegalStateException refused) {
            // what the mod is told is not asked here
        }
        assertTrue(types.frozen, "the type was built and the registry closed");
        var tag = saved(new Closing(null));
        assertNull(tag, () -> "saved as " + tag.getString("id") + ", read back as " + EntityType.create(tag, level).map(e -> e.getClass().getSimpleName()).orElse("nothing"));
    }

    /** The mod that registers it goes on, and its entity can be spawned, on the type that is never saved. */
    @Test
    void aLateOneIsSpawnedButNotSaved() {
        types.frozen = true;
        register(Closed.class, "closed");
        assertNull(LegacyHosts.info(Closed.class));
        var made = new Closed(null);
        assertTrue(LegacyHosts.isFallback(((net.minecraft.world.entity.Entity) LegacyHosts.adopt(made, World.mcc$wrap(level))).getType()));
        assertNull(saved(made));
        assertFalse(types.containsKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lateentities1710", "closed")));
    }
}
