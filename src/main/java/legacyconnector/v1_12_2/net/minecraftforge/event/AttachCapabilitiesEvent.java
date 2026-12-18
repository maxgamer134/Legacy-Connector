package legacyconnector.v1_12_2.net.minecraftforge.event;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.GenericEvent;

public class AttachCapabilitiesEvent<T> extends GenericEvent<T> {
    private final T object;
    private final Map<ResourceLocation, ICapabilityProvider> caps = new LinkedHashMap<>();

    public AttachCapabilitiesEvent(Class<T> type, T object) {
        super(type);
        this.object = object;
    }

    public T getObject() {
        return object;
    }

    public void addCapability(ResourceLocation key, ICapabilityProvider cap) {
        if (caps.containsKey(key)) throw new IllegalStateException("Duplicate Capability Key: " + key + " " + cap);
        caps.put(key, cap);
    }

    public Map<ResourceLocation, ICapabilityProvider> getCapabilities() {
        return Collections.unmodifiableMap(caps);
    }

    // 1.11.2's per-type subclasses (deprecated there, gone in 1.12). The layer posts these, so listeners of either form see the event.

    public static class Entity extends AttachCapabilitiesEvent<legacyconnector.v1_12_2.net.minecraft.entity.Entity> {
        public Entity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
            super(legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, entity);
        }

        public legacyconnector.v1_12_2.net.minecraft.entity.Entity getEntity() {
            return getObject();
        }
    }

    public static class Item extends AttachCapabilitiesEvent<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> {
        public Item(legacyconnector.v1_12_2.net.minecraft.item.Item item, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            super(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, stack);
        }

        public legacyconnector.v1_12_2.net.minecraft.item.Item getItem() {
            return getObject().getItem();
        }

        public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getItemStack() {
            return getObject();
        }
    }

    public static class TileEntity extends AttachCapabilitiesEvent<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> {
        public TileEntity(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te) {
            super(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.class, te);
        }

        public legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity getTileEntity() {
            return getObject();
        }
    }

    public static class World extends AttachCapabilitiesEvent<legacyconnector.v1_12_2.net.minecraft.world.World> {
        public World(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(legacyconnector.v1_12_2.net.minecraft.world.World.class, world);
        }

        public legacyconnector.v1_12_2.net.minecraft.world.World getWorld() {
            return getObject();
        }
    }
}
