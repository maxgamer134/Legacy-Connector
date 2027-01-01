package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: the tools of 1.12.2 add-ons at the Tool Station and Tool Forge of Tinkers' Construct 1.7.10. The tool
 * stays the add-on's own item with its own code. The station only recognises the parts: a 1.7.10 part counts as the 1.12.2 part of the same kind, its
 * material as the 1.12.2 material ({@link Materials1122On1710}), and the add-on's {@code buildItem} makes the tool. Repairing, changing parts, modifiers and
 * names go through the original {@code ToolBuilder}, in the order of the original station. A tool the add-on registered for the forge only is made at the
 * forge only. The loader's {@code TinkersStationHooks1710} calls {@link #build} and {@link #taken}.
 */
public final class Tools1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    /** 1.12.2 {@code TinkerTools} part to the 1.7.10 {@code TinkerTools} item of the same kind; the others have no 1.7.10 part. */
    private static final Map<String, String> PARTS = Map.ofEntries(Map.entry("pickHead", "pickaxeHead"), Map.entry("shovelHead", "shovelHead"),
            Map.entry("axeHead", "hatchetHead"), Map.entry("broadAxeHead", "broadAxeHead"), Map.entry("swordBlade", "swordBlade"),
            Map.entry("largeSwordBlade", "largeSwordBlade"), Map.entry("hammerHead", "hammerHead"), Map.entry("excavatorHead", "excavatorHead"),
            Map.entry("scytheHead", "scytheBlade"), Map.entry("panHead", "frypanHead"), Map.entry("signHead", "signHead"), Map.entry("toolRod", "toolRod"),
            Map.entry("toughToolRod", "toughRod"), Map.entry("binding", "binding"), Map.entry("toughBinding", "toughBinding"),
            Map.entry("wideGuard", "wideGuard"), Map.entry("handGuard", "handGuard"), Map.entry("crossGuard", "crossbar"),
            Map.entry("largePlate", "largePlate"), Map.entry("knifeBlade", "knifeBlade"));

    /** An add-on's tool: the 1.12.2 item, its components ({@code PartMaterialType}) and whether only the forge makes it. */
    record Tool(Object item, List<?> components, boolean forgeOnly) {}

    /** A part in the station: the 1.12.2 part object and material. */
    record Part(Object part, Object material) {}

    private static final List<Tool> TOOLS = new ArrayList<>();
    /** 1.7.10 part item to the 1.12.2 part object. */
    private static final Map<Item, Object> PART_ITEMS = new IdentityHashMap<>();
    private static volatile boolean installed;
    private static Class<?> tinkersItem, toolPart;
    private static Method isValid, buildItem, getMaterial, withMaterial, repair, replace, modify, partId, nativeRecipe;
    private static Object nativeBuilder;

    private Tools1122On1710() {}

    /** The add-ons' tools, before the stand-ins for 1.7.10's own tools join the registry. */
    static void find(ClassLoader loader) throws ReflectiveOperationException {
        if (!TOOLS.isEmpty()) return;
        Class<?> registry = Class.forName(API + "library.TinkerRegistry", true, loader);
        Collection<?> station = (Collection<?>) registry.getMethod("getToolStationCrafting").invoke(null);
        Set<Object> all = new LinkedHashSet<>(station);
        all.addAll((Collection<?>) registry.getMethod("getToolForgeCrafting").invoke(null));
        Method components = Class.forName(API + "library.tinkering.TinkersItem", true, loader).getMethod("getRequiredComponents");
        for (Object tool : all) {
            if (ToolStandIns1122.isStandIn(tool)) continue;
            TOOLS.add(new Tool(tool, List.copyOf((List<?>) components.invoke(tool)), !station.contains(tool)));
        }
    }

    /** The 1.12.2 parts whose kind 1.7.10 has. */
    static Set<Object> standardParts(ClassLoader loader) throws ReflectiveOperationException {
        Set<Object> parts = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        Class<?> owner = Class.forName(API + "tools.TinkerTools", true, loader);
        for (String field : PARTS.keySet()) if (owner.getField(field).get(null) != null) parts.add(owner.getField(field).get(null));
        return parts;
    }

    static List<Tool> tools() {
        return TOOLS;
    }

    static void install(ClassLoader loader) throws ReflectiveOperationException {
        if (TOOLS.isEmpty() || installed) return;
        Materials1122On1710.install(loader);
        Materials1122On1710.modifierItems(loader);
        var stack = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
        tinkersItem = Class.forName(API + "library.tinkering.TinkersItem", true, loader);
        toolPart = Class.forName(API + "library.tools.IToolPart", true, loader);
        Class<?> material = Class.forName(API + "library.materials.Material", true, loader);
        Class<?> builder = Class.forName(API + "library.utils.ToolBuilder", true, loader);
        isValid = Class.forName(API + "library.tinkering.PartMaterialType", true, loader).getMethod("isValid", toolPart, material);
        buildItem = tinkersItem.getMethod("buildItem", List.class);
        getMaterial = toolPart.getMethod("getMaterial", stack);
        withMaterial = Class.forName(API + "library.tools.ToolPart", true, loader).getMethod("getItemstackWithMaterial", material);
        repair = builder.getMethod("tryRepairTool", NonNullList.class, stack, boolean.class);
        replace = builder.getMethod("tryReplaceToolParts", stack, NonNullList.class, boolean.class);
        modify = builder.getMethod("tryModifyTool", NonNullList.class, stack, boolean.class);
        partId = Class.forName("tconstruct.library.util.IToolPart", true, loader).getMethod("getMaterialID", ItemStack.class);
        Class<?> builder1710 = Class.forName("tconstruct.library.crafting.ToolBuilder", true, loader);
        nativeBuilder = builder1710.getField("instance").get(null);
        nativeRecipe = builder1710.getMethod("getMatchingRecipe", Item.class, Item.class, Item.class, Item.class);
        Class<?> parts1122 = Class.forName(API + "tools.TinkerTools", true, loader), parts1710 = Class.forName("tconstruct.tools.TinkerTools", true, loader);
        for (var e : PARTS.entrySet()) {
            Object part = parts1122.getField(e.getKey()).get(null);
            if (part != null && parts1710.getField(e.getValue()).get(null) instanceof Item item) PART_ITEMS.put(item, part);
        }
        OwnParts1122On1710.install(loader);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) ToolButtons1122.add(loader, TOOLS, PART_ITEMS);
        installed = true;
        for (Tool tool : TOOLS) {
            LOG.info("The 1.12.2 tool {} can be made at the {} of Tinkers 1.7.10{}", name(tool.item()), tool.forgeOnly() ? "Tool Forge" : "Tool Station and Tool Forge",
                    tool.components().size() > (tool.forgeOnly() ? 4 : 3) ? ", but has more parts (" + tool.components().size() + ") than the slots there" : "");
        }
    }

    // ------------------------------------------------------------------ the stations

    /**
     * Before a station works out its result.
     *
     * @param slots the station's inventory: 0 is the result, 1 the tool to change, the others parts and items
     * @return true when the result is an add-on's tool (or none for one that lies in the station) and is set
     */
    public static boolean build(ItemStack[] slots, String name, boolean forge) {
        if (!installed || slots == null || slots.length < 3) return false;
        try {
            if (isTool(slots[1])) {
                slots[0] = changed(Arrays.copyOfRange(slots, 1, slots.length), name, null);
                return true;
            }
            ItemStack made = made(slots, name, forge);
            if (made == null) return false;
            slots[0] = made;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    public static boolean taken(IInventory station, InventoryPlayer player, ItemStack output) {
        return taken(station, player == null ? null : player.player, output);
    }

    /** Before a station hands over its result. @return true when it was an add-on's tool and what it was made from is used up */
    public static boolean taken(IInventory station, EntityPlayer player, ItemStack output) {
        if (!installed || !isTool(output)) return false;
        int size = station.getSizeInventory();
        int[] use = new int[size];
        try {
            if (isTool(station.getStackInSlot(1))) {
                ItemStack[] in = new ItemStack[size - 1];
                for (int i = 1; i < size; i++) in[i - 1] = station.getStackInSlot(i);
                changed(in, "", use);
                use[1] = 1;
            } else {
                Arrays.fill(use, 1);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
        boolean worked = false; // 1.7.10 saws only when something lay beside the tool
        for (int i = 2; i < size; i++) worked |= station.getStackInSlot(i) != null;
        for (int i = 1; i < size; i++) if (use[i] > 0 && station.getStackInSlot(i) != null) station.decrStackSize(i, use[i]);
        var world = player == null ? null : EntityPlayer.mcc$get$worldObj(player);
        if (worked && world != null && !world.isRemote) {
            world.playSoundEffect(EntityPlayer.mcc$get$posX(player), EntityPlayer.mcc$get$posY(player), EntityPlayer.mcc$get$posZ(player), "tinker:little_saw", 1.0F,
                    java.util.concurrent.ThreadLocalRandom.current().nextFloat() * 0.2F + 0.9F);
        }
        return true;
    }

    private static ItemStack made(ItemStack[] slots, String name, boolean forge) throws ReflectiveOperationException {
        List<Part> parts = new ArrayList<>();
        Item[] items = new Item[4];
        for (int i = 1; i < slots.length; i++) {
            if (slots[i] == null) continue;
            Part part = part(slots[i]);
            if (part == null) return null;
            if (i <= 4) items[i - 1] = slots[i].getItem();
            parts.add(part);
        }
        if (parts.size() < 2 || nativeRecipe.invoke(nativeBuilder, items[0], items[1], items[2], items[3]) != null) return null; // 1.7.10's own tool
        for (Tool tool : TOOLS) {
            if (tool.forgeOnly() && !forge) continue;
            List<Part> order = arrange(tool.components(), parts, Tools1122On1710::fits);
            if (order == null) continue;
            var built = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) buildItem.invoke(tool.item(), order.stream().map(Part::material).toList());
            if (built.isEmpty()) continue;
            if (name != null && !name.isEmpty()) built.setStackDisplayName(name);
            return old(built);
        }
        return null;
    }

    private static boolean fits(Object component, Part part) {
        try {
            return (boolean) isValid.invoke(component, part.part(), part.material());
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** The parts in the order of the components, whatever slots they lie in; null when they do not fit one to one. */
    static <C, P> List<P> arrange(List<C> components, List<P> parts, BiPredicate<? super C, ? super P> fits) {
        if (components.size() != parts.size()) return null;
        return arrange(components, new ArrayList<>(parts), new ArrayList<>(), fits);
    }

    private static <C, P> List<P> arrange(List<C> components, List<P> left, List<P> done, BiPredicate<? super C, ? super P> fits) {
        if (left.isEmpty()) return done;
        for (int i = 0; i < left.size(); i++) {
            P part = left.get(i);
            if (!fits.test(components.get(done.size()), part)) continue;
            left.remove(i);
            done.add(part);
            if (arrange(components, left, done, fits) != null) return done;
            done.remove(done.size() - 1);
            left.add(i, part);
        }
        return null;
    }

    /**
     * The add-on tool in the first of the stacks after what the others do to it, as the original station works it out.
     *
     * @param use null, or gets how many items of each station slot that takes
     */
    private static ItemStack changed(ItemStack[] in, String name, int[] use) throws ReflectiveOperationException {
        var tool = Stacks1122.fromModern(in[0].mcc$modern().copy());
        var list = NonNullList.withSize(in.length - 1, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        int filled = 0;
        for (int i = 1; i < in.length; i++) {
            if (in[i] == null) continue;
            list.set(i - 1, view(in[i]));
            filled++;
        }
        var result = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        boolean remove = use != null;
        if (filled > 0) {
            try {
                result = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) repair.invoke(null, list, tool, remove);
                if (result.isEmpty()) result = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) replace.invoke(null, tool, list, remove);
                if (result.isEmpty()) result = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) modify.invoke(null, list, tool, remove);
            } catch (InvocationTargetException e) {
                // the original's own "not on this tool"
                if (e.getCause() != null && e.getCause().getClass().getSimpleName().equals("TinkerGuiException")) return null;
                throw e;
            }
        } else {
            result = tool.copy(); // the 1.7.10 station hands a tool that lies there alone back as it is
        }
        if (remove) for (int i = 1; i < in.length; i++) if (in[i] != null) use[i + 1] = in[i].mcc$modern().getCount() - list.get(i - 1).getCount();
        if (result.isEmpty()) return null;
        if (name != null && !name.isEmpty()) result.setStackDisplayName(name);
        return old(result);
    }

    // ------------------------------------------------------------------ parts

    /** The 1.12.2 part a stack counts as, or null. */
    private static Part part(ItemStack stack) throws ReflectiveOperationException {
        Object part = PART_ITEMS.get(stack.getItem());
        if (part != null) {
            Object material = Materials1122On1710.of((int) partId.invoke(stack.getItem(), stack));
            return material == null ? null : new Part(part, material);
        }
        var view = Stacks1122.fromModern(stack.mcc$modern());
        return !view.isEmpty() && toolPart.isInstance(view.getItem()) ? new Part(view.getItem(), getMaterial.invoke(view.getItem(), view)) : null;
    }

    /** A stack for the original tool code; a 1.7.10 part is the 1.12.2 part of its kind. */
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack view(ItemStack stack) throws ReflectiveOperationException {
        if (PART_ITEMS.containsKey(stack.getItem()) && part(stack) instanceof Part p) {
            var part = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) withMaterial.invoke(p.part(), p.material());
            part.setCount(stack.mcc$modern().getCount());
            return part;
        }
        return Stacks1122.fromModern(stack.mcc$modern().copy());
    }

    /** {@link #isTool} for {@link ToolPanel1122}: false while no add-on has a tool. */
    static boolean isAddonTool(ItemStack stack) {
        return installed && isTool(stack);
    }

    /** Whether the stack is an add-on's 1.12.2 tool. */
    private static boolean isTool(ItemStack stack) {
        if (stack == null || stack.mcc$modern().isEmpty()) return false;
        Object item = Stacks1122.fromModern(stack.mcc$modern()).getItem();
        return tinkersItem.isInstance(item) && !ToolStandIns1122.isStandIn(item);
    }

    private static ItemStack old(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var modern = Stacks1122.toModern(stack);
        return modern.isEmpty() ? null : ItemStack.mcc$wrap(modern);
    }

    static Object name(Object item) {
        return ((legacyconnector.v1_12_2.net.minecraft.item.Item) item).getRegistryName();
    }

    private static void fail(Throwable e) {
        Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
        if (FAILED.add(cause.toString())) LOG.warn("A 1.12.2 add-on's tool failed at a 1.7.10 tool station (logged once)", cause);
    }
}
