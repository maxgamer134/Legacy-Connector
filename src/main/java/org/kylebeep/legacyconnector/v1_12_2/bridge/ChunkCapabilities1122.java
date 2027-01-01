package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.LoggerFactory;

/** Forge providers belong to the native chunk. Legacy chunk views are short lived. */
public final class ChunkCapabilities1122 {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "legacyconnector");
    private static final java.util.function.Supplier<AttachmentType<Data>> DATA = TYPES.register("forge_chunk_capabilities_1122",
            // promotion of a proto chunk keeps the same providers (1.12 kept the generated Chunk object, live state included)
            () -> AttachmentType.builder(Data::new).serialize(new Serializer()).copyHandler((data, holder, registries) -> data).build());
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private ChunkCapabilities1122() {}

    public static void register(IEventBus bus) {
        ChunkBiomes1122.register(TYPES);
        TYPES.register(bus);
    }

    public static boolean listened() {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(AttachCapabilitiesEvent.class);
    }

    public static Data attach(Chunk view) {
        if (!listened()) return null;
        var chunk = view.mcc$access();
        // a chunk a 1.12 generator builds from a primer gathered its capabilities in the constructor (a generator may fill its chunk data there)
        var data = chunk != null ? chunk.getData(DATA) : view.mcc$primerCapabilities(true);
        if (data == null) return null;
        data.attach(view);
        return data;
    }

    /** The native chunk a generated primer chunk filled takes over the capabilities the generator saw (and wrote) on it. */
    public static void adopt(Chunk generated, net.minecraft.world.level.chunk.ChunkAccess target) {
        if (generated == null || target == null) return;
        var data = generated.mcc$primerCapabilities(false);
        if (data != null && data.providers != null) target.setData(DATA, data);
    }

    /** The client wrapper is transient and owned by the native chunk, avoiding a global retention cycle. */
    public static Chunk clientView(net.minecraft.world.level.chunk.ChunkAccess chunk, java.util.function.Supplier<Chunk> factory) {
        return chunk.getData(DATA).clientView(factory);
    }

    private static final String FORGE = "ForgeCaps";

    /**
     * Runs the listeners of a chunk's loading or saving event with the capabilities where Forge had them, {@code Level/ForgeCaps}. It is the saved compound
     * itself, so what a listener changes in it is saved (and one it puts there is, too).
     */
    static void during(CompoundTag root, Runnable listeners) {
        String attachments = net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY, name = "legacyconnector:forge_chunk_capabilities_1122";
        if (!(root.get("Level") instanceof CompoundTag level)) { // nowhere to show them: they stay as they are
            listeners.run();
            return;
        }
        CompoundTag all = root.getCompound(attachments);
        boolean had = all.get(name) instanceof CompoundTag;
        if (had) level.put(FORGE, all.getCompound(name));
        try {
            listeners.run();
        } finally {
            level = root.getCompound("Level");
            if (level.get(FORGE) instanceof CompoundTag now && !now.isEmpty()) {
                all.put(name, now);
                root.put(attachments, all);
            } else if (had) all.remove(name);
            level.remove(FORGE);
        }
    }

    private static void failed(String operation, ResourceLocation key, Throwable problem) {
        if (REPORTED.add(operation + key))
            LoggerFactory.getLogger("LegacyConnector/ChunkCapabilities").warn("1.12.2 chunk provider {} failed to {}", key, operation, problem);
    }

    public static final class Data {
        public Data() {}

        CompoundTag saved = new CompoundTag();
        private final org.kylebeep.legacyconnector.core.UnreadData unread = new org.kylebeep.legacyconnector.core.UnreadData();
        private Map<ResourceLocation, ICapabilityProvider> providers;
        private Chunk clientView; // not serialized

        private synchronized Chunk clientView(java.util.function.Supplier<Chunk> factory) {
            if (clientView == null) clientView = factory.get();
            return clientView;
        }

        synchronized void attach(Chunk view) {
            if (providers != null) return;
            providers = Map.of(); // A listener may look up its own chunk while attaching.
            var event = new AttachCapabilitiesEvent<>(Chunk.class, view);
            MinecraftForge.EVENT_BUS.post(event);
            providers = event.getCapabilities();
            for (var entry : providers.entrySet()) {
                var tag = saved.get(entry.getKey().toString());
                if (tag == null || !(entry.getValue() instanceof INBTSerializable<?> serializable)) continue;
                var ex = unread.read(entry.getKey(), tag, () -> restore(serializable, NBTBase.mcc$wrap(tag.copy(), null)), () -> written(serializable));
                if (ex != null) failed("read", entry.getKey(), ex);
            }
        }

        private static net.minecraft.nbt.Tag written(INBTSerializable<?> provider) {
            var value = provider.serializeNBT();
            return value == null ? null : value.mcc$modern();
        }

        @SuppressWarnings("unchecked")
        private static void restore(INBTSerializable<?> provider, NBTBase tag) {
            ((INBTSerializable<NBTBase>) provider).deserializeNBT(tag);
        }

        public <T> T get(Capability<T> capability, EnumFacing side) {
            for (var entry : providers.entrySet()) {
                try {
                    T value = entry.getValue().getCapability(capability, side);
                    if (value != null) return value;
                } catch (RuntimeException | LinkageError ex) {
                    failed("query", entry.getKey(), ex);
                }
            }
            return null;
        }

        public boolean has(Capability<?> capability, EnumFacing side) {
            for (var entry : providers.entrySet()) {
                try {
                    if (entry.getValue().hasCapability(capability, side)) return true;
                } catch (RuntimeException | LinkageError ex) {
                    failed("query", entry.getKey(), ex);
                }
            }
            return false;
        }

        synchronized CompoundTag save() {
            var tag = saved.copy();
            if (providers != null) for (var entry : providers.entrySet()) {
                if (!(entry.getValue() instanceof INBTSerializable<?> serializable)) continue;
                try {
                    var value = unread.write(entry.getKey(), () -> written(serializable));
                    if (value != null) tag.put(entry.getKey().toString(), value.copy());
                } catch (RuntimeException | LinkageError ex) {
                    failed("write", entry.getKey(), ex);
                }
            }
            saved = tag;
            return tag.isEmpty() ? null : tag;
        }
    }

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, Data> {
        @Override public Data read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
            Data data = new Data();
            data.saved = tag.copy();
            return data;
        }

        @Override public CompoundTag write(Data data, HolderLookup.Provider registries) {
            return data.save();
        }
    }
}
