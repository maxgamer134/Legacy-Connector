package org.kylebeep.legacyconnector.compat.curios;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.baubles.api.BaubleType;
import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities;
import legacyconnector.v1_12_2.baubles.api.cap.IBaublesItemHandler;
import legacyconnector.v1_12_2.baubles.common.network.PacketHandler;
import legacyconnector.v1_12_2.baubles.common.network.PacketWorn;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemCapabilities1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/**
 * Baubles 1.12 -> Curios bridge. Items implementing 1.12's {@link IBauble} (or given it as {@code CAPABILITY_ITEM_BAUBLE}) become curios for the slots of their bauble type, players
 * get Baubles' seven slots (necklace, two rings, belt, head, body, charm) as Curios slots, and {@code BaublesApi.getBaublesHandler}
 * is a view over those slots in Baubles' order. Callers check {@code ModList.isLoaded("curios")} first: this class links against
 * the Curios API.
 */
public final class CuriosBaubles1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Curios");
    /** Baubles slot index (0-6) -> Curios slot id and index within it. */
    private static final String[] INV_ID = {"necklace", "ring", "ring", "belt", "head", "body", "charm"};
    private static final int[] INV_INDEX = {0, 0, 1, 0, 0, 0, 0};
    /** The Curios slots Baubles 1.12 had, each once. */
    private static final String[] SLOTS = {"necklace", "ring", "belt", "head", "body", "charm"};

    private static final WaitingBaubles WAITING = new WaitingBaubles();

    private CuriosBaubles1122() {}

    /** Before the mods' preInit, where Baubles registered its handlers: those of its add-ons come after them. */
    public static void beforeMods() {
        MinecraftForge.EVENT_BUS.register(new DeadBaubles1122(p -> p.mcc$entity instanceof LivingEntity living ? WAITING.take(living) : Set.of(),
                legacyconnector.v1_12_2.baubles.api.BaublesApi::getBaublesHandler));
    }

    /** The Curios slot ids a bauble type fits (a trinket fits all). */
    static Set<String> slotsOf(BaubleType type) {
        Set<String> out = new LinkedHashSet<>();
        if (type == null) return out;
        for (int slot : type.getValidSlots()) out.add(INV_ID[slot]);
        return out;
    }

    /** Server side: whom Curios' calls still have to reach. */
    private static final WornTold TOLD = new WornTold();

    /** The bauble behaviour of a stack: its {@code CAPABILITY_ITEM_BAUBLE}, which an {@link IBauble} item, the item's own provider or any mod's handler gives it. */
    static IBauble baubleOf(ItemStack stack) {
        try {
            return BaublesCapabilities.mcc$bauble(stack);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Every kind of item whose fresh stack is a bauble, with its stack: also items of the game and of other mods a handler made one. An item is only
     * asked when something can answer.
     */
    private static void baubles(BiConsumer<net.minecraft.world.item.Item, ItemStack> each) {
        boolean handlers = MinecraftForge.EVENT_BUS.mcc$hasListeners(AttachCapabilitiesEvent.Item.class);
        Set<Item> own = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Item legacy : ItemBridge1122.modItems()) {
            own.add(legacy);
            if (!handlers && !(legacy instanceof IBauble) && !ItemCapabilities1122.declaresCapabilities(legacy.getClass())) continue;
            for (var e : ItemBridge1122.variants(legacy).entrySet()) ask(e.getValue(), legacy, e.getKey(), each);
        }
        if (!handlers) return;
        for (var modern : BuiltInRegistries.ITEM) {
            if (!"minecraft".equals(BuiltInRegistries.ITEM.getKey(modern).getNamespace())) continue;
            ItemStack stack = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(modern));
            if (stack.isEmpty() || own.contains(stack.getItem())) continue;
            if (baubleOf(stack) != null) each.accept(modern, stack);
        }
    }

    private static void ask(net.minecraft.world.item.Item modern, Item legacy, int meta, BiConsumer<net.minecraft.world.item.Item, ItemStack> each) {
        ItemStack stack = new ItemStack(legacy, 1, meta);
        if (baubleOf(stack) != null) each.accept(modern, stack);
    }

    /** After legacy postInit: every bauble item (all subtypes, by interface or capability) becomes a curio. */
    public static void registerItems() {
        int[] n = {0};
        baubles((modern, stack) -> {
            // an item of the game that a mod of today made a curio stays that one's
            if ("minecraft".equals(BuiltInRegistries.ITEM.getKey(modern).getNamespace())
                    && CuriosApi.getCurio(new net.minecraft.world.item.ItemStack(modern)).isPresent()) return;
            CuriosApi.registerCurio(modern, BaubleCurio.INSTANCE);
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) BaubleRender1122.register(modern, stack.getItem());
            n[0]++;
        });
        if (n[0] == 0) return;
        LOG.info("Registered {} 1.12.2 bauble item(s) with Curios", n[0]);
        SavedPlaces.listen(stack -> baubleOf(Stacks1122.view(stack)) != null);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerEvent.PlayerLoggedInEvent e) -> settle(e.getEntity()));
        if (!LegacyMods.isBridged("Baubles", "1.12.2")) return;
        List<DeathDrops.Place> places = new ArrayList<>();
        for (int i = 0; i < INV_ID.length; i++) places.add(new DeathDrops.Place(INV_ID[i], INV_INDEX[i]));
        DeathDrops.listen(WAITING, () -> places, stack -> baubleOf(Stacks1122.view(stack)) != null);
    }

    /** What a player comes in with is on already: Baubles called no {@code onEquipped} for it, Curios "equips" everything it finds then. */
    private static void settle(LivingEntity player) {
        for (int i = 0; i < INV_ID.length; i++) {
            var place = place(player, INV_ID[i], INV_INDEX[i]);
            if (place != null) TOLD.settle(player, key(INV_ID[i], INV_INDEX[i]), place.get());
        }
    }

    /** Curios slot tags for the bauble items, the second ring slot and the player's slots, for the generated data pack. */
    public static void data(Map<String, Supplier<byte[]>> out) {
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        baubles((modern, stack) -> {
            BaubleType type;
            try {
                type = baubleOf(stack).getBaubleType(stack);
            } catch (RuntimeException | LinkageError ex) {
                return;
            }
            for (String slot : slotsOf(type)) {
                tags.computeIfAbsent(slot, k -> new LinkedHashSet<>()).add(BuiltInRegistries.ITEM.getKey(modern).toString());
            }
        });
        if (tags.isEmpty()) return;
        for (var e : tags.entrySet()) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            tag.add("values", values);
            put(out, "data/curios/tags/item/" + e.getKey() + ".json", tag);
        }
        SlotFiles.put(out, "ring", 2, false); // Baubles had two ring slots
        JsonObject entities = new JsonObject();
        JsonArray ents = new JsonArray();
        ents.add("player");
        entities.add("entities", ents);
        JsonArray slots = new JsonArray();
        for (String s : SLOTS) slots.add(s);
        entities.add("slots", slots);
        put(out, "data/legacyconnector/curios/entities/legacy_baubles_1122.json", entities);
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    /** The player's Baubles slots over the Curios slots; {@code BaublesApi} keeps one for each player. */
    public static IBaublesItemHandler handler(EntityPlayer player) {
        var weak = new WeakReference<>(player);
        return new WornBaubles1122(slot -> {
            EntityPlayer p = weak.get();
            return p != null && p.mcc$entity instanceof LivingEntity living ? place(living, INV_ID[slot], INV_INDEX[slot]) : null;
        });
    }

    /** A Curios slot of someone, or null when he has no such slot. */
    private static WornBaubles1122.Place place(LivingEntity living, String id, int index) {
        var stacks = CuriosApi.getCuriosInventory(living).flatMap(h -> h.getStacksHandler(id)).map(ICurioStacksHandler::getStacks).orElse(null);
        return stacks == null || index < 0 || index >= stacks.getSlots() ? null
                : new WornBaubles1122.Place(living, key(id, index), () -> stacks.getStackInSlot(index), stack -> stacks.setStackInSlot(index, stack), TOLD);
    }

    /** What a slot is called in {@link #TOLD} and among the stacks legacy code holds. */
    private static String key(String id, int index) {
        return "bauble:" + id + ':' + index;
    }

    private static EntityLivingBase legacy(LivingEntity entity) {
        return EntityBridge1122.wrap(entity) instanceof EntityLivingBase l ? l : null;
    }

    /** The legacy stack for a stack Curios calls about: the one the slot answers when it is that slot's, so what the bauble changes on it stays. */
    private static ItemStack worn(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var place = ctx.entity() == null || ctx.cosmetic() ? null : place(ctx.entity(), ctx.identifier(), ctx.index());
        return place != null && place.get() == stack ? place.view() : Stacks1122.view(stack);
    }

    /** Baubles' window called the bauble on the wearer's client as well. */
    private static void tellWearer(SlotContext ctx, EntityLivingBase wearer, boolean on, ItemStack bauble) {
        if (!PacketHandler.mcc$isOpen() || !(wearer instanceof EntityPlayerMP player)) return;
        for (int i = 0; i < INV_ID.length; i++) {
            if (INV_ID[i].equals(ctx.identifier()) && INV_INDEX[i] == ctx.index()) PacketHandler.INSTANCE.sendTo(new PacketWorn(i, on, bauble), player);
        }
    }

    /** A curio whose behaviour is looked up on each stack (a bauble is what the stack's capability says). */
    static final class BaubleCurio implements ICurioItem {
        static final BaubleCurio INSTANCE = new BaubleCurio();

        @Override
        public boolean hasCurioCapability(net.minecraft.world.item.ItemStack stack) {
            return baubleOf(Stacks1122.view(stack)) != null;
        }

        @Override
        public void curioTick(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            ItemStack s = worn(ctx, stack);
            IBauble b = baubleOf(s);
            if (e != null && b != null) b.onWornTick(s, e);
        }

        @Override
        public void onEquip(SlotContext ctx, net.minecraft.world.item.ItemStack prev, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            if (e == null || !TOLD.putOn(ctx.entity(), key(ctx.identifier(), ctx.index()), stack)) return;
            ItemStack s = worn(ctx, stack);
            IBauble b = baubleOf(s);
            if (b == null) return;
            b.onEquipped(s, e);
            tellWearer(ctx, e, true, s);
        }

        @Override
        public void onUnequip(SlotContext ctx, net.minecraft.world.item.ItemStack next, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            var gone = e == null ? null : TOLD.takenOff(ctx.entity(), key(ctx.identifier(), ctx.index()), next, stack);
            if (gone == null) return;
            ItemStack s = Stacks1122.view(gone);
            IBauble b = baubleOf(s);
            if (b == null) return;
            b.onUnequipped(s, e);
            tellWearer(ctx, e, false, s);
        }

        @Override
        public boolean canEquip(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
            ItemStack legacyStack = Stacks1122.view(stack);
            IBauble b = baubleOf(legacyStack);
            if (b == null) return false;
            if (SavedPlaces.reading(ctx)) return true;
            EntityLivingBase e = legacy(ctx.entity());
            return slotsOf(b.getBaubleType(legacyStack)).contains(ctx.identifier()) && (e == null || b.canEquip(legacyStack, e));
        }

        @Override
        public boolean canUnequip(SlotContext ctx, net.minecraft.world.item.ItemStack stack) {
            EntityLivingBase e = legacy(ctx.entity());
            ItemStack s = worn(ctx, stack);
            IBauble b = baubleOf(s);
            return e == null || b == null || b.canUnequip(s, e);
        }
    }
}
