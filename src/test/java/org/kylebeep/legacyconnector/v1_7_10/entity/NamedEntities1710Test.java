package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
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
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;

/** 1.7.10 saved every entity whose class had a name in {@code EntityList}, whoever put it there and whenever. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.HostTypesForTests.class)
class NamedEntities1710Test {
    static class Thing extends Entity {
        public Thing(World world) { super(world); }
        @Override public void entityInit() {}
        @Override public void readEntityFromNBT(NBTTagCompound tag) {}
        @Override public void writeEntityToNBT(NBTTagCompound tag) {}
    }
    static class Mapped extends Thing { public Mapped(World world) { super(world); } }
    static class Put extends Thing { public Put(World world) { super(world); } }
    static class Nameless extends Thing { public Nameless(World world) { super(world); } }
    static class After extends Thing { public After(World world) { super(world); } }

    private static final Class<?>[] ALL = {Mapped.class, Put.class, After.class};

    private MappedRegistry<EntityType<?>> types;
    private BlocksLevel level;
    private LegacyModRecord mod;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void open() throws ReflectiveOperationException {
        GameForTests.living();
        types = (MappedRegistry<EntityType<?>>) (MappedRegistry<?>) BuiltInRegistries.ENTITY_TYPE;
        types.unfreeze();
        LegacyHosts.registerFallbacks();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        assertNull(org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active(), "no mod is at work");
        var meta = new JsonObject();
        meta.addProperty("modernId", "namedentities");
        mod = new LegacyModRecord("1.7.10", "NamedEntities", NamedEntities1710Test.class.getName(), null, null, meta);
        mod.mainClass = NamedEntities1710Test.class;
        mods().add(0, mod); // the first whose jar has the class
    }

    @AfterEach
    void takeBack() throws ReflectiveOperationException {
        types.unfreeze();
        mods().remove(mod);
        for (Class<?> cls : ALL) {
            EntityList.classToStringMapping.remove(cls);
            EntityList.stringToClassMapping.values().remove(cls);
            EntityList.IDtoClassMapping.values().remove(cls);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<LegacyModRecord> mods() throws ReflectiveOperationException {
        var field = LegacyMods.class.getDeclaredField("MODS");
        field.setAccessible(true);
        return (List<LegacyModRecord>) field.get(null);
    }

    /** What the world gets for an entity the mod makes and spawns: its saved tag, or null when it is not saved. */
    private CompoundTag saved(Entity made) {
        var host = (net.minecraft.world.entity.Entity) LegacyHosts.adopt(made, World.mcc$wrap(level));
        assertNotNull(host, "it can be spawned");
        var tag = new CompoundTag();
        return host.saveAsPassenger(tag) ? tag : null;
    }

    /** A call from outside the mod's events (a thread of its own, another mod's event): the name is the mod's whose jar has the class. */
    @Test
    void oneMappedWithNoModAtWorkIsSaved() {
        EntityList.addMapping(Mapped.class, "named_mapped", 7101);
        LegacyHosts.registerMapped();
        var tag = saved(new Mapped(null));
        assertNotNull(tag, "it is saved");
        assertEquals("namedentities:named_mapped", tag.getString("id"));
    }

    @Test
    void oneWrittenIntoTheMapIsSaved() {
        EntityList.classToStringMapping.put(Put.class, "named_put");
        LegacyHosts.registerMapped();
        var tag = saved(new Put(null));
        assertNotNull(tag, "it is saved");
        assertEquals("namedentities:named_put", tag.getString("id"));
        assertNull(saved(new Nameless(null)), "1.7.10 did not save a class without a name");
    }

    /** Mapped when the game takes no more types: spawned, not saved, and said once. */
    @Test
    void oneMappedAfterLoadingIsReported() throws ReflectiveOperationException {
        types.frozen = true;
        EntityList.addMapping(After.class, "named_after", 7102);
        assertNull(saved(new After(null)));
        var field = LegacyRegistrar.class.getDeclaredField("LATE_ENTITIES");
        field.setAccessible(true);
        assertTrue(((Set<?>) field.get(null)).contains(After.class), "the log and the report name it");
    }
}
