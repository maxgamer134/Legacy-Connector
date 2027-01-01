package org.kylebeep.legacyconnector.compat.curios;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/**
 * Baubles -> Curios bridge. Legacy items implementing {@link IBauble} become curios for the slot matching their
 * bauble type, players get the slots Baubles had (amulet, two rings, belt) and those mods asked Baubles Expanded for
 * ({@link BaubleSlotLayout}), and {@code BaublesApi.getBaubles} is a view over those Curios slots. Callers must check {@code ModList.isLoaded("curios")} before touching this class:
 * loading it links against the Curios API.
 */
public final class CuriosBaubles {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Curios");
    /** Slots Curios has itself and gives nobody by default, besides {@link BaubleSlotLayout#BASE}. */
    private static final Set<String> CURIOS_OWN = Set.of("back", "bracelet", "hands");

    /** Server side: whom Curios' calls still have to reach. */
    private static final WornTold TOLD = new WornTold();

    private CuriosBaubles() {}

    /** After legacy postInit: every IBauble item (all metadata variants) becomes a curio. */
    public static void registerItems() {
        int n = 0;
        for (Item legacy : ItemBridge.modItems()) {
            if (!(legacy instanceof IBauble bauble)) continue;
            for (net.minecraft.world.item.Item modern : legacy.mcc$variants.values()) {
                CuriosApi.registerCurio(modern, new BaubleCurio(bauble));
                n++;
            }
        }
        if (n > 0) LOG.info("Registered {} legacy bauble item(s) with Curios", n);
    }

    /** Slot definitions and slot tags for the generated data pack. */
    public static void data(Map<String, Supplier<byte[]>> out) {
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (Item legacy : ItemBridge.modItems()) {
            if (!(legacy instanceof IBauble bauble)) continue;
            for (var e : legacy.mcc$variants.entrySet()) {
                Set<String> slots;
                try {
                    slots = BaubleSlotLayout.now().slotsOf(bauble, new ItemStack(legacy, 1, e.getKey()));
                } catch (RuntimeException ex) {
                    continue;
                }
                for (String slot : slots) tags.computeIfAbsent(slot, k -> new LinkedHashSet<>()).add(BuiltInRegistries.ITEM.getKey(e.getValue()).toString());
            }
        }
        if (tags.isEmpty()) return;
        for (var e : tags.entrySet()) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            tag.add("values", values);
            put(out, "data/curios/tags/item/" + e.getKey() + ".json", tag);
        }
        Set<String> ids = new LinkedHashSet<>(BaubleSlotLayout.BASE);
        BaubleSlotLayout.now().sizes().forEach((id, size) -> {
            // Curios gives its own slots one place; Baubles had two ring slots, and mods ask for more and for kinds of their own
            boolean known = !ids.add(id) || CURIOS_OWN.contains(id);
            if (known && size == 1) return;
            SlotFiles.put(out, id, size, !known);
        });
        JsonObject entities = new JsonObject();
        JsonArray ents = new JsonArray();
        ents.add("player");
        entities.add("entities", ents);
        JsonArray slots = new JsonArray();
        ids.forEach(slots::add);
        entities.add("slots", slots);
        put(out, "data/legacyconnector/curios/entities/legacy_baubles.json", entities);
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    /** The player's slots themselves: reading gives the worn stack, writing calls no bauble ({@code InventoryBaubles} does that, as in Baubles). */
    public static IInventory inventory(EntityPlayer player) {
        return new BaublesInventory(player);
    }

    /** Puts a stack into the Curios slot that stands for Baubles slot {@code slot}, if the player has it and it is empty. */
    public static boolean wear(LivingEntity player, int slot, net.minecraft.world.item.ItemStack stack) {
        BaubleSlotLayout layout = BaubleSlotLayout.now();
        if (slot < 0 || slot >= layout.size()) return false;
        int index = layout.index(slot);
        var handler = CuriosApi.getCuriosInventory(player).flatMap(h -> h.getStacksHandler(layout.id(slot))).orElse(null);
        if (handler == null || index >= handler.getStacks().getSlots() || !handler.getStacks().getStackInSlot(index).isEmpty()) return false;
        handler.getStacks().setStackInSlot(index, stack);
        return true;
    }

    private static EntityLivingBase legacy(LivingEntity entity) {
        return EntityBridge.wrap(entity) instanceof EntityLivingBase l ? l : null;
    }

    /** What {@link #TOLD} calls a Curios slot. */
    private static String key(String id, int index) {
        return id + ':' + index;
    }

    record BaubleCurio(IBauble bauble) implements ICurioItem {
        @Override
        public void curioTick(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            if (e == null) return;
            bauble.onWornTick(ItemStack.mcc$wrap(stack), e);
            // a mod may have written into the slot array without calling anything
            if (e instanceof EntityPlayer player) legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler.mcc$writeBack(player);
        }

        @Override
        public void onEquip(SlotContext ctx, net.minecraft.world.item.ItemStack prev, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            if (e != null && TOLD.putOn(ctx.entity(), key(ctx.identifier(), ctx.index()), stack)) bauble.onEquipped(ItemStack.mcc$wrap(stack), e);
        }

        @Override
        public void onUnequip(SlotContext ctx, net.minecraft.world.item.ItemStack next, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            var worn = e == null ? null : TOLD.takenOff(ctx.entity(), key(ctx.identifier(), ctx.index()), next, stack);
            if (worn != null) bauble.onUnequipped(ItemStack.mcc$wrap(worn), e);
        }

        @Override
        public boolean canEquip(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
            ItemStack legacyStack = ItemStack.mcc$wrap(stack);
            EntityLivingBase e = legacy(ctx.entity());
            return BaubleSlotLayout.now().slotsOf(bauble, legacyStack).contains(ctx.identifier()) && (e == null || bauble.canEquip(legacyStack, e));
        }

        @Override
        public boolean canUnequip(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            return e == null || bauble.canUnequip(ItemStack.mcc$wrap(stack), e);
        }
    }

    /** Baubles' player inventory as a view over the Curios slots. */
    private static final class BaublesInventory implements IInventory {
        /** Weak: this is kept for the player ({@code PlayerHandler}). */
        private final java.lang.ref.WeakReference<EntityPlayer> player;
        /** Players come after the mods have started: it does not change any more. */
        private final BaubleSlotLayout layout = BaubleSlotLayout.now();

        BaublesInventory(EntityPlayer player) {
            this.player = new java.lang.ref.WeakReference<>(player);
        }

        private LivingEntity wearer() {
            EntityPlayer p = player.get();
            return p != null && p.mcc$entity() instanceof LivingEntity living ? living : null;
        }

        private Optional<ICurioStacksHandler> handler(int slot) {
            LivingEntity living = slot < 0 || slot >= layout.size() ? null : wearer();
            if (living == null) return Optional.empty();
            return CuriosApi.getCuriosInventory(living).flatMap(h -> h.getStacksHandler(layout.id(slot)))
                    .filter(h -> layout.index(slot) < h.getSlots());
        }

        @Override
        public int getSizeInventory() {
            return layout.size();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return handler(slot).map(h -> ItemStack.mcc$wrap(h.getStacks().getStackInSlot(layout.index(slot)))).orElse(null);
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack held = getStackInSlot(slot);
            if (held == null) return null;
            if (ItemStack.mcc$get$stackSize(held) > amount) return held.splitStack(amount);
            setInventorySlotContents(slot, null);
            return held;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack held = getStackInSlot(slot);
            if (held != null) setInventorySlotContents(slot, null);
            return held;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            handler(slot).ifPresent(h -> {
                int index = layout.index(slot);
                h.getStacks().setStackInSlot(index, ItemStack.mcc$toModern(stack));
                TOLD.settle(wearer(), key(layout.id(slot), index), h.getStacks().getStackInSlot(index));
            });
        }

        @Override
        public String getInventoryName() {
            return "Baubles";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }

        @Override
        public void markDirty() {
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer p) {
            return true;
        }

        @Override
        public void openInventory() {
        }

        @Override
        public void closeInventory() {
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return slot >= 0 && slot < layout.size() && stack != null && stack.getItem() instanceof IBauble b && layout.slotsOf(b, stack).contains(layout.id(slot));
        }
    }
}
