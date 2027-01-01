package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An entity registered with a short range is sent only that far: the modern type counts it in chunks. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.HostTypesForTests.class)
class ShortRange1122Test {
    static class Near extends Entity {
        public Near(World world) { super(world); }
        @Override public void entityInit() {}
        @Override public void readEntityFromNBT(NBTTagCompound tag) {}
        @Override public void writeEntityToNBT(NBTTagCompound tag) {}
    }
    static class Far extends Near { public Far(World world) { super(world); } }

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        if (BuiltInRegistries.ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static int chunks(Class<? extends Entity> type, String name, int range) {
        var entry = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry(type, "shortrange1122:" + name);
        entry.setRegistryName("shortrange1122", name);
        entry.trackingRange = range;
        entry.updateFrequency = 3;
        return Hosts1122.register(entry).type().clientTrackingRange();
    }

    @Test
    void theRangeIsTheMods() {
        assertEquals(5, chunks(Far.class, "far", 80));
        assertEquals(1, chunks(Near.class, "near", 16));
    }
}
