package legacyconnector.v1_12_2.net.minecraftforge.fml.common.event;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122;

/** Inter-mod messages between legacy mods, delivered at the IMC phase (after init, before postInit). */
public class FMLInterModComms {
    private static final Map<String, List<IMCMessage>> QUEUE = new ConcurrentHashMap<>();

    public static boolean sendMessage(String modId, String key, NBTTagCompound value) {
        return enqueue(modId, new IMCMessage(key, value));
    }

    public static boolean sendMessage(String modId, String key, ItemStack value) {
        return enqueue(modId, new IMCMessage(key, value));
    }

    public static boolean sendMessage(String modId, String key, String value) {
        return enqueue(modId, new IMCMessage(key, value));
    }

    public static boolean sendMessage(String modId, String key, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation value) {
        return enqueue(modId, new IMCMessage(key, value));
    }

    public static void sendRuntimeMessage(Object sourceMod, String modId, String key, String value) {
        enqueueMessage(sourceMod, modId, new IMCMessage(key, value));
    }

    public static void sendRuntimeMessage(Object sourceMod, String modId, String key, ItemStack value) {
        enqueueMessage(sourceMod, modId, new IMCMessage(key, value));
    }

    public static void sendRuntimeMessage(Object sourceMod, String modId, String key, NBTTagCompound value) {
        enqueueMessage(sourceMod, modId, new IMCMessage(key, value));
    }

    public static void sendRuntimeMessage(Object sourceMod, String modId, String key, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation value) {
        enqueueMessage(sourceMod, modId, new IMCMessage(key, value));
    }

    public static boolean sendFunctionMessage(String modId, String key, String functionClassName) {
        return enqueue(modId, new IMCMessage(key, functionClassName, true));
    }

    private static boolean enqueue(String modId, IMCMessage message) {
        var active = LegacyModContainer1122.active();
        return enqueue(modId, message, active == null ? "unknown" : active.getModId());
    }

    /*
     * FML's own internals, under FML's names and signatures: mod APIs (the MineFactory Reloaded API copy that many mods bundle, among others)
     * reach them by reflection to send a message whose value is any object, not only a String, tag or stack.
     */

    /** FML: {@code private static boolean enqueueStartupMessage(String modTarget, IMCMessage message)}. */
    private static boolean enqueueStartupMessage(String modTarget, IMCMessage message) {
        return enqueue(modTarget, message);
    }

    /** FML: {@code private static void enqueueMessage(Object sourceMod, String modTarget, IMCMessage message)}; the source is a container, a mod instance or a mod id. */
    private static void enqueueMessage(Object sourceMod, String modTarget, IMCMessage message) {
        enqueue(modTarget, message, senderOf(sourceMod));
    }

    private static String senderOf(Object sourceMod) {
        if (sourceMod instanceof ModContainer c) return c.getModId();
        if (sourceMod instanceof String id) return id;
        try {
            var found = legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().findContainerFor(sourceMod);
            if (found != null) return found.getModId();
        } catch (RuntimeException ex) {
            // the active mod below
        }
        var active = LegacyModContainer1122.active();
        return active == null ? "unknown" : active.getModId();
    }

    private static boolean enqueue(String modId, IMCMessage message, String sender) {
        if (modId == null || message == null) return false;
        // a mod of another legacy version (or a 1.20.1 mod) reads its own version's queue
        if (org.kylebeep.legacyconnector.core.crossversion.CrossImc.elsewhere(modId, "1.12.2"))
            return org.kylebeep.legacyconnector.core.crossversion.CrossImc.forward("1.12.2", modId, message.key, message.value, sender);
        if (!Loader.isModLoaded(modId)) return false;
        message.sender = sender;
        QUEUE.computeIfAbsent(modId.toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>()).add(message);
        return true;
    }

    public static com.google.common.collect.ImmutableList<IMCMessage> fetchRuntimeMessages(Object forMod) {
        String id = null;
        for (var record : org.kylebeep.legacyconnector.core.LegacyMods.all()) if (record.instance == forMod) id = record.legacyId;
        if (id == null) return com.google.common.collect.ImmutableList.of();
        List<IMCMessage> list = QUEUE.remove(id.toLowerCase(java.util.Locale.ROOT));
        return list == null ? com.google.common.collect.ImmutableList.of() : com.google.common.collect.ImmutableList.copyOf(list);
    }

    /** A message a mod of another legacy version sent to {@code modId} (see CrossImc): a String, a modern CompoundTag or a modern ItemStack. */
    public static void mcc$receive(String modId, String key, Object value, String sender) {
        Object v = value;
        if (value instanceof net.minecraft.nbt.CompoundTag tag) v = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag);
        else if (value instanceof net.minecraft.world.item.ItemStack stack) v = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
        if (v == null) return;
        IMCMessage message = new IMCMessage(key, v);
        message.sender = sender;
        QUEUE.computeIfAbsent(modId.toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>()).add(message);
    }

    public static List<IMCMessage> mcc$drain(String legacyId) {
        List<IMCMessage> list = QUEUE.remove(legacyId.toLowerCase(java.util.Locale.ROOT));
        return list == null ? new ArrayList<>() : list;
    }

    public static class IMCEvent extends FMLEvent {
        private ModContainer activeContainer;
        private com.google.common.collect.ImmutableList<IMCMessage> currentList;

        public IMCEvent() {
        }

        public IMCEvent(List<IMCMessage> messages) {
            this.currentList = com.google.common.collect.ImmutableList.copyOf(messages);
        }

        /**
         * Forge called this before it handed the event to a mod; the layer makes one event for each mod with the mod's messages instead. A mod may call
         * it with another container: from then on the event holds (and takes away) the messages for that one.
         */
        public void applyModContainer(ModContainer activeContainer) {
            this.activeContainer = activeContainer;
            this.currentList = null;
            var waiting = QUEUE.get(activeContainer.getModId().toLowerCase(java.util.Locale.ROOT));
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLLog.log.trace("Attempting to deliver {} IMC messages to mod {}",
                    waiting == null ? 0 : waiting.size(), activeContainer.getModId());
        }

        public com.google.common.collect.ImmutableList<IMCMessage> getMessages() {
            if (currentList == null) currentList = com.google.common.collect.ImmutableList.copyOf(mcc$drain(activeContainer.getModId()));
            return currentList;
        }
    }

    public static final class IMCMessage {
        public final String key;
        private final Object value;
        private final boolean function;
        private String sender;

        IMCMessage(String key, Object value) {
            this(key, value, false);
        }

        IMCMessage(String key, Object value, boolean function) {
            this.key = key;
            this.value = value;
            this.function = function;
        }

        /** FML: {@code private void setSender(ModContainer)}. */
        private void setSender(ModContainer activeModContainer) {
            this.sender = activeModContainer == null ? null : activeModContainer.getModId();
        }

        public String getSender() {
            return sender;
        }

        public String getStringValue() {
            return (String) value;
        }

        public NBTTagCompound getNBTValue() {
            return (NBTTagCompound) value;
        }

        public ItemStack getItemStackValue() {
            return (ItemStack) value;
        }

        public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getResourceLocationValue() {
            return (legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation) value;
        }

        public boolean isResourceLocationMessage() {
            return value instanceof legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
        }

        public boolean isFunctionMessage() {
            return value instanceof java.util.function.Function<?, ?>; // as Forge: false for a function message, whose value is a name
        }

        /** The function whose class a {@link #sendFunctionMessage function message} names, made here on the receiving side; empty for any other message. */
        @SuppressWarnings("unchecked")
        public <T, V> java.util.Optional<java.util.function.Function<T, V>> getFunctionValue(Class<T> inType, Class<V> outType) {
            if (!function) return java.util.Optional.empty();
            try {
                Class<?> c = Class.forName((String) value, true, Thread.currentThread().getContextClassLoader()).asSubclass(java.util.function.Function.class);
                var ctor = Declared.constructor(c);
                ctor.setAccessible(true);
                return java.util.Optional.of((java.util.function.Function<T, V>) ctor.newInstance());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLLog.log.info("The function of the message {} from {} could not be made: {}", key, sender, value, e);
                return java.util.Optional.empty();
            }
        }

        public Class<?> getMessageType() {
            return value.getClass();
        }

        public boolean isStringMessage() {
            return value instanceof String;
        }

        public boolean isNBTMessage() {
            return value instanceof NBTTagCompound;
        }

        public boolean isItemStackMessage() {
            return value instanceof ItemStack;
        }
    }
}
