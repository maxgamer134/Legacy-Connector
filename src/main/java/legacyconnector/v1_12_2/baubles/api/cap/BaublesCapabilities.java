package legacyconnector.v1_12_2.baubles.api.cap;

import legacyconnector.v1_12_2.baubles.api.BaubleType;
import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityInject;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;

/**
 * Baubles' capabilities: a player's Baubles slots ({@code player.getCapability(CAPABILITY_BAUBLES, null)}, answered by the player from
 * Curios) and an item's bauble behaviour.
 */
public class BaublesCapabilities {
    @CapabilityInject(IBaublesItemHandler.class)
    public static Capability<IBaublesItemHandler> CAPABILITY_BAUBLES = null;

    @CapabilityInject(IBauble.class)
    public static Capability<IBauble> CAPABILITY_ITEM_BAUBLE = null;

    static {
        CapabilityManager.INSTANCE.register(IBaublesItemHandler.class, new CapabilityBaubles<>(), () -> null);
        CapabilityManager.INSTANCE.register(IBauble.class, new CapabilityItemBaubleStorage(), () -> new BaubleItem(BaubleType.TRINKET));
        // the shim is not scanned for @CapabilityInject (mods' own injected fields are filled by the manager)
        CAPABILITY_BAUBLES = CapabilityManager.INSTANCE.mcc$capability(IBaublesItemHandler.class);
        CAPABILITY_ITEM_BAUBLE = CapabilityManager.INSTANCE.mcc$capability(IBauble.class);
    }

    /** Ensures the capabilities exist (the static initialiser registers them). */
    public static void mcc$init() {
    }

    /** The bauble a stack is, or null: what Baubles found for it with {@link #CAPABILITY_ITEM_BAUBLE}. */
    public static IBauble mcc$bauble(ItemStack stack) {
        if (stack == null || stack.isEmpty() || CAPABILITY_ITEM_BAUBLE == null) return null;
        IBauble bauble = stack.getCapability(CAPABILITY_ITEM_BAUBLE, null);
        // the providers of the stack could not be made
        return bauble == null && stack.getItem() instanceof IBauble own ? own : bauble;
    }

    /**
     * Baubles gave the stacks of every item that is an {@link IBauble} the item as their bauble, last of all and only when nobody else had given
     * them one.
     *
     * @param own the item's own provider, or null
     * @param attached what mods attached to the stack
     * @return {@code attached}, with the bauble where it is missing
     */
    public static java.util.Map<ResourceLocation, ICapabilityProvider> mcc$withBauble(IBauble item, ICapabilityProvider own,
            java.util.Map<ResourceLocation, ICapabilityProvider> attached) {
        if (CAPABILITY_ITEM_BAUBLE == null || own != null && own.hasCapability(CAPABILITY_ITEM_BAUBLE, null)) return attached;
        for (var provider : attached.values()) if (provider.hasCapability(CAPABILITY_ITEM_BAUBLE, null)) return attached;
        var all = new java.util.LinkedHashMap<>(attached);
        all.put(ITEM_KEY, new ItemBauble(item));
        return all;
    }

    private static final ResourceLocation ITEM_KEY = new ResourceLocation("baubles", "bauble_cap");

    private record ItemBauble(IBauble item) implements ICapabilityProvider {
        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return capability == CAPABILITY_ITEM_BAUBLE;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return capability == CAPABILITY_ITEM_BAUBLE ? (T) item : null;
        }
    }

    public static class CapabilityBaubles<T extends IBaublesItemHandler> implements Capability.IStorage<IBaublesItemHandler> {
        @Override
        public NBTBase writeNBT(Capability<IBaublesItemHandler> capability, IBaublesItemHandler instance, EnumFacing side) {
            return null;
        }

        @Override
        public void readNBT(Capability<IBaublesItemHandler> capability, IBaublesItemHandler instance, EnumFacing side, NBTBase nbt) {
        }
    }

    public static class CapabilityItemBaubleStorage implements Capability.IStorage<IBauble> {
        @Override
        public NBTBase writeNBT(Capability<IBauble> capability, IBauble instance, EnumFacing side) {
            return null;
        }

        @Override
        public void readNBT(Capability<IBauble> capability, IBauble instance, EnumFacing side, NBTBase nbt) {
        }
    }
}
