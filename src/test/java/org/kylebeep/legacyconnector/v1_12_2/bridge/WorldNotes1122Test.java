package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.WorldAccessContainer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler;
import legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** A coremod's compound in level.dat ({@code WorldAccessContainer}) is asked for at each save and handed back when the world is opened. */
class WorldNotes1122Test {
    private static class Container extends DummyModContainer implements WorldAccessContainer {
        final List<Integer> read = new ArrayList<>();
        int count;
        boolean broken;
        String world, folder;

        Container() {
            super(new ModMetadata());
            getMetadata().modId = "wncoremod";
        }

        @Override
        public NBTTagCompound getDataForWriting(SaveHandler handler, WorldInfo info) {
            if (broken) throw new IllegalStateException("test");
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("count", count);
            return tag;
        }

        @Override
        public void readData(SaveHandler handler, WorldInfo info, Map<String, NBTBase> properties, NBTTagCompound tag) {
            read.add(tag.getInteger("count"));
            world = info.getWorldName();
            folder = handler.getWorldDirectory().getName();
            properties.put("wncoremod", tag);
        }
    }

    private static WorldNotes1122 lane(ModContainer... mods) {
        return new WorldNotes1122(() -> List.of(mods), () -> new WorldNotes1122.Target(null, null));
    }

    private static CompoundTag file(Map<String, CompoundTag> written) {
        CompoundTag root = new CompoundTag(), data = new CompoundTag();
        data.putString("LevelName", "Old world");
        root.put("Data", data);
        written.forEach(root::put);
        return root;
    }

    @Test
    void whatItWroteIsHandedBack() {
        Container before = new Container(), after = new Container();
        before.count = 42;
        var plain = new DummyModContainer(new ModMetadata());
        CompoundTag root = file(lane(plain, before).write());
        assertEquals(42, root.getCompound("wncoremod").getInt("count"), "beside Data, under the mod id, as Forge");
        var lane = lane(plain, after);
        lane.read(root, Path.of("saves", "one"));
        assertEquals(List.of(42), after.read);
        assertEquals("Old world", after.world);
        assertEquals("one", after.folder);
        assertEquals(42, ((NBTTagCompound) WorldInfo.mcc$properties.get("wncoremod")).getInteger("count"));
        lane.clear();
        assertNull(WorldInfo.mcc$properties);
    }

    @Test
    void itsLastDataStaysWhenItCannotWrite() {
        Container mod = new Container();
        mod.count = 42;
        var lane = lane(mod);
        lane.read(file(lane.write()), Path.of("saves", "one"));
        mod.broken = true;
        assertEquals(42, lane.write().get("wncoremod").getInt("count"));
        lane.clear();
        assertTrue(lane.write().isEmpty(), "not into the next world");
    }

    @Test
    void theProviderIsAskedAndOneThatFailsStopsNobody() {
        int[] asked = {0};
        WorldSaves1122.tell(new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface() {
            @Override
            public void onWorldSave() {
                asked[0]++;
                throw new IllegalStateException("test");
            }
        });
        WorldSaves1122.tell(null);
        assertEquals(1, asked[0]);
    }

    /** A mod that keeps worlds of its own writes their level.dat itself and asks for the coremods' part (ForgeEssentials' multiworlds). */
    @Test
    void anotherWorldsLevelDataHoldsItToo() {
        Container mod = new Container();
        mod.count = 7;
        NBTTagCompound tag = new NBTTagCompound();
        WorldNotes1122.save(List.of(new DummyModContainer(new ModMetadata()), mod), null, null, tag);
        assertEquals(7, tag.getCompoundTag("wncoremod").getInteger("count"));
    }
}
