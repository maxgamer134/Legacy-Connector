package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldCapabilities1122;

/** A provider that throws costs neither its own saved data nor that of the others. */
class CapsKept1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Value implements ICapabilityProvider, INBTSerializable<CompoundTag> {
        int value;
        boolean brokenRead;
        boolean brokenWrite;

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            if (brokenWrite) throw new IllegalStateException("cannot write");
            var tag = new CompoundTag();
            tag.putInt("value", value);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            if (brokenRead) throw new IllegalStateException("cannot read");
            value = tag.getInt("value");
        }
    }

    private static CapabilityDispatcher both(Value first, Value second) {
        var list = new java.util.LinkedHashMap<ResourceLocation, ICapabilityProvider>();
        list.put(ResourceLocation.fromNamespaceAndPath("test", "first"), first);
        list.put(ResourceLocation.fromNamespaceAndPath("test", "second"), second);
        return new CapabilityDispatcher(list, java.util.List.of());
    }

    private static CompoundTag saved(int first, int second) {
        var a = new Value();
        var b = new Value();
        a.value = first;
        b.value = second;
        return both(a, b).serializeNBT();
    }

    @Test
    void whatOneCannotReadIsSavedAgain() {
        var first = new Value();
        var second = new Value();
        first.brokenRead = true;
        var caps = both(first, second);
        assertNotNull(caps.mcc$load(saved(5, 6)));
        assertEquals(6, second.value, "the next one still gets its data");
        assertEquals(saved(5, 6), caps.serializeNBT());
        first.value = 9;
        assertEquals(saved(9, 6), caps.serializeNBT(), "what it holds since then counts");
    }

    @Test
    void whatOneCannotWriteStaysAsItWas() {
        var first = new Value();
        var second = new Value();
        var caps = both(first, second);
        var file = saved(5, 6);
        assertNull(caps.mcc$load(file));
        first.brokenWrite = true;
        second.value = 7;
        assertNotNull(caps.mcc$save(file));
        assertEquals(saved(5, 7), file);
    }

    private static CapabilityDispatcher onlyFirst(Value first) {
        var list = new java.util.LinkedHashMap<ResourceLocation, ICapabilityProvider>();
        list.put(ResourceLocation.fromNamespaceAndPath("test", "first"), first);
        return new CapabilityDispatcher(list, java.util.List.of());
    }

    /** The bus stops at the listener that throws: the mods after it have no provider then, though they are installed. */
    @Test
    void afterAListenerThatThrewTheOthersDataStays() {
        var caps = onlyFirst(new Value());
        assertNull(caps.mcc$load(saved(5, 6)));
        assertFalse(caps.serializeNBT().contains("test:second"), "a provider its mod no longer attaches: gone, as in Forge");
        caps = onlyFirst(new Value()).mcc$incomplete(true);
        assertNull(caps.mcc$load(saved(5, 6)));
        assertEquals(saved(5, 6), caps.serializeNBT());
    }

    /** The same through the event, for an entity: a player's data of a mod whose listener threw at one start. */
    @Test
    void anEntityKeepsWhatNobodyAttachedForAfterAFailure() throws Exception {
        try (var events = new org.kylebeep.legacyconnector.GameEvents()) {
            boolean[] broken = {true};
            var kept = new Value();
            events.on(legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent.class, e -> {
                if (broken[0]) throw new IllegalStateException("cannot attach");
                e.addCapability(ResourceLocation.fromNamespaceAndPath("test", "first"), kept);
            });
            var file = new CompoundTag();
            file.putInt("value", 5);
            var caps = new CompoundTag();
            caps.put("test:first", file);
            var entity = entity(new CompoundTag());
            CapsSave1201.restore(entity, caps);
            var persistent = entity.getPersistentData();
            assertTrue(org.kylebeep.legacyconnector.core.AbsentModData.any(persistent));
            broken[0] = false;
            CapsSave1201.restore(entity(persistent), new CompoundTag());
            assertEquals(5, kept.value);
        }
    }

    private static net.minecraft.world.entity.Entity entity(CompoundTag persistent) throws Exception {
        var entity = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.Marker.class);
        org.kylebeep.legacyconnector.Allocated.set(entity, net.minecraft.world.entity.Entity.class, "persistentData", persistent);
        return entity;
    }

    /** 1.12.2's Forge used the same file name in every dimension; the first save of 1.20.1's mods would have replaced it. */
    @Test
    void theFileOf1122sForgeIsPutAsideFirst(@TempDir Path dir) throws Exception {
        var root = new CompoundTag();
        root.put("data", saved(5, 6));
        NbtIo.writeCompressed(root, dir.resolve("capabilities.dat"));
        var storage = new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY);
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        CapsSave1201.attachSaved((net.minecraft.server.level.ServerLevel) ((sun.misc.Unsafe) field.get(null)).allocateInstance(net.minecraft.server.level.ServerLevel.class), storage);
        storage.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        assertTrue(NbtIo.readCompressed(dir.resolve("capabilities.dat"), NbtAccounter.unlimitedHeap()).contains("DataVersion"), "the new file is written");
        var kept = NbtIo.readCompressed(dir.resolve(WorldCapabilities1122.FILE + ".dat"), NbtAccounter.unlimitedHeap());
        assertEquals(saved(5, 6), kept.getCompound("data"));
        assertFalse(Files.exists(dir.resolve(WorldCapabilities1122.FILE + ".dat.part")));
    }
}
