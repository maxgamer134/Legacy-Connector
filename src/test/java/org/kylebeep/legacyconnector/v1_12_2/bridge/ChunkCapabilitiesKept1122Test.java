package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a chunk's provider could not read is saved with the chunk again, not the little the provider holds instead. */
class ChunkCapabilitiesKept1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Aura implements ICapabilitySerializable<NBTTagCompound> {
        int value;

        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return false;
        }

        @Override
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return null;
        }

        @Override
        public NBTTagCompound serializeNBT() {
            var tag = new NBTTagCompound();
            tag.setInteger("value", value);
            return tag;
        }

        @Override
        public void deserializeNBT(NBTTagCompound tag) {
            throw new IllegalStateException("cannot read this");
        }
    }

    public static final class Attacher {
        Aura aura;

        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<Chunk> event) {
            event.addCapability(new ResourceLocation("legacytest", "aura"), aura = new Aura());
        }
    }

    private static CompoundTag aura(int value) {
        var own = new CompoundTag();
        own.putInt("value", value);
        var all = new CompoundTag();
        all.put("legacytest:aura", own);
        return all;
    }

    private static CompoundTag saved(int value) {
        var attachments = new CompoundTag();
        attachments.put("legacyconnector:forge_chunk_capabilities_1122", aura(value));
        attachments.putInt("other:mod", 5);
        var root = new CompoundTag();
        root.put("neoforge:attachments", attachments);
        root.put("Level", new CompoundTag());
        return root;
    }

    /** {@code AnvilChunkLoader} kept a chunk's capabilities in {@code Level/ForgeCaps}, where a listener of the chunk's data events finds them. */
    @Test
    void theDataEventsShowThemWhereForgeHadThem() {
        var root = saved(40);
        ChunkCapabilities1122.during(root, () -> {
            var caps = root.getCompound("Level").getCompound("ForgeCaps");
            assertEquals(aura(40), caps);
            caps.getCompound("legacytest:aura").putInt("value", 41);
        });
        assertEquals(saved(41), root, "what the listener changed is saved, and nothing else is there");
        ChunkCapabilities1122.during(root, () -> root.getCompound("Level").remove("ForgeCaps"));
        assertEquals(5, root.getCompound("neoforge:attachments").getInt("other:mod"));
        assertEquals(1, root.getCompound("neoforge:attachments").size(), "taken out by the listener");
    }

    @Test
    void nothingIsLostWhereTheyCannotBeShown() {
        var root = saved(40);
        root.remove("Level");
        var before = root.copy();
        ChunkCapabilities1122.during(root, () -> {});
        assertEquals(before, root);
        var none = new CompoundTag();
        none.put("Level", new CompoundTag());
        ChunkCapabilities1122.during(none, () -> assertEquals(new CompoundTag(), none.getCompound("Level")));
        assertEquals(1, none.size());
    }

    @Test
    void theOldDataStaysUntilItHoldsSomethingNew() {
        var attacher = new Attacher();
        MinecraftForge.EVENT_BUS.register(attacher);
        try {
            var data = new ChunkCapabilities1122.Data();
            data.saved = aura(40);
            data.attach(new Chunk(null, 3, 4));
            assertEquals(aura(40), data.save());
            assertEquals(aura(40), data.save());
            attacher.aura.value = 2;
            assertEquals(aura(2), data.save());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(attacher);
        }
    }
}
