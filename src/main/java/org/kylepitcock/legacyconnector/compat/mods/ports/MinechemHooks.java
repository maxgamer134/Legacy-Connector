package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;

/** MOD-SPECIFIC: runtime side of the MineChem fixes ({@code loader/.../compat/ports/MinechemFixes}). */
public final class MinechemHooks {
    private MinechemHooks() {}

    private static java.lang.reflect.Method recipeSizeUncached;
    private static int recipeSizeNesting;
    @SuppressWarnings("unchecked")
    private static final java.util.Map<Object, Integer>[] RECIPE_SIZE_MEMO = new java.util.Map[22];

    /**
     * Recipe.getSize(MapKey, depth, preCull): Minechem walked every recipe of every input down to depth 20 and never remembered an
     * answer, so cullRecipes at load complete took minutes (or held the loading screen) in a pack with many recipes sharing ingredients.
     * The answer depends only on the key and the depth while one top-level call runs (neither map changes during it), so it is remembered
     * for that call; the next one starts empty, since cullRecipes adds to Minechem's recipe map in between. Same numbers as before.
     */
    public static synchronized int recipeSize(Class<?> owner, Object key, int depth, java.util.Map<?, ?> preCull) {
        if (recipeSizeNesting == 0) for (var m : RECIPE_SIZE_MEMO) if (m != null) m.clear();
        java.util.Map<Object, Integer> memo = null;
        if (key != null && depth >= 0 && depth < RECIPE_SIZE_MEMO.length) {
            memo = RECIPE_SIZE_MEMO[depth];
            if (memo == null) RECIPE_SIZE_MEMO[depth] = memo = new java.util.HashMap<>();
            Integer known = memo.get(key);
            if (known != null) return known;
        }
        recipeSizeNesting++;
        int size;
        try {
            size = (Integer) recipeSizeMethod(owner).invoke(null, key, depth, preCull);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new RuntimeException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        } finally {
            recipeSizeNesting--;
        }
        if (memo != null) memo.put(key, size);
        return size;
    }

    private static java.lang.reflect.Method recipeSizeMethod(Class<?> owner) {
        if (recipeSizeUncached == null) {
            for (var m : owner.getDeclaredMethods()) {
                if (m.getName().equals("mcc$getSizeUncached")) {
                    m.setAccessible(true);
                    recipeSizeUncached = m;
                }
            }
            if (recipeSizeUncached == null) throw new IllegalStateException("Minechem's renamed recipe size method is missing from " + owner.getName());
        }
        return recipeSizeUncached;
    }

    /**
     * SynthesisRecipe.add: a recipe without a single ingredient is not registered (1.7.10 registered book, bookshelf and map with empty
     * inputs, which made those items from energy alone). Returns what {@code Map.put} returns.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object putSynthesis(Map map, Object key, Object recipe) {
        if (recipe != null && isEmpty(recipe)) return null;
        return map.put(key, recipe);
    }

    private static boolean isEmpty(Object recipe) {
        try {
            if (Reflect.get(recipe, "shapedRecipe") instanceof Object[] shaped) {
                for (Object o : shaped) if (o != null) return false;
            }
            return !(Reflect.get(recipe, "unshapedRecipe") instanceof Collection<?> unshaped) || unshaped.isEmpty();
        } catch (IllegalStateException e) {
            return false; // another version of the class: keep the recipe
        }
    }

    /** DecomposerBlock.addStacksDroppedOnBlockBreak: the decomposer's output buffer drops too (it was lost). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void decomposerBuffer(Object tile, ArrayList drops) {
        if (tile == null || drops == null) return;
        Object buffer;
        try {
            buffer = Reflect.get(tile, "outputBuffer");
        } catch (IllegalStateException e) {
            return;
        }
        if (!(buffer instanceof Collection<?> stacks)) return;
        for (Object o : stacks) if (o instanceof ItemStack s && ItemStack.mcc$get$stackSize(s) > 0) drops.add(s);
        stacks.clear();
    }

    /** PolytoolContainer.onContainerClosed: the item left in the infusion slot goes back to the player (it was deleted). */
    public static void polytoolClosed(Object container, EntityPlayer player) {
        if (!(container instanceof Container c) || c.inventorySlots.isEmpty() || !(c.inventorySlots.get(0) instanceof Slot slot)) return;
        PortHooks.returnSlot(slot.inventory, player, 0);
    }

    // ------------------------------------------------------------------ synthesis grid

    /**
     * ContainerWithFakeSlots.addStackToSlot: a click on a ghost cell holding the same item adds to it, as before; a cell holding a different
     * item is replaced by the held item (1.7.10 added the count to whatever the cell held). The cell is read through the slot's own index
     * (1.7.10 used the container index, the same number in MineChem's only fake-slot container).
     */
    public static void ghostAdd(Object container, ItemStack held, Slot slot, int amount) {
        if (held == null || slot == null) return;
        ItemStack inSlot = slot.getStack();
        if (inSlot != null && sameKind(inSlot, held)) {
            ItemStack.mcc$set$stackSize(inSlot, Math.min(ItemStack.mcc$get$stackSize(inSlot) + amount, slot.inventory.getInventoryStackLimit()));
            return;
        }
        ItemStack copy = held.copy();
        ItemStack.mcc$set$stackSize(copy, amount);
        slot.putStack(copy);
    }

    /**
     * SynthesisContainer.craftMaxmimum (shift-click on the output): crafts one recipe at a time while the result fits in the player's
     * inventory. 1.7.10 counted free space in items but compared it with the number of crafts while subtracting items, so it stopped at
     * about half, and stacks that did not fit were lost.
     */
    public static void synthesisCraftMax(Object container) {
        if (!(container instanceof Container c)) return;
        Object tile;
        try {
            tile = Reflect.get(container, "synthesis");
        } catch (IllegalStateException e) {
            return;
        }
        if (!(tile instanceof IInventory inv)) return;
        int first = inv.getSizeInventory();
        for (int crafts = 0; crafts < 64 * 64; crafts++) {
            if (!(invoke0(tile, "getOutputTemplate") instanceof ItemStack template) || ItemStack.mcc$get$stackSize(template) <= 0) return;
            if (room(c, first, template) < ItemStack.mcc$get$stackSize(template)) return;
            if (!(Reflect.call(tile, "getOutput", int.class, 1) instanceof List<?> out)) return;
            boolean crafted = false;
            for (Object o : out) {
                if (!(o instanceof ItemStack s) || ItemStack.mcc$get$stackSize(s) <= 0) continue;
                crafted = true;
                merge(c, first, s);
            }
            if (!crafted) return;
        }
    }

    private static boolean sameKind(ItemStack a, ItemStack b) {
        Item item = a.getItem();
        return item != null && item == b.getItem() && (!item.getHasSubtypes() || a.getItemDamage() == b.getItemDamage()) && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static int limit(Slot slot, ItemStack stack) {
        return Math.min(stack.getMaxStackSize(), slot.getSlotStackLimit());
    }

    /** How many of {@code stack} the container's slots from {@code first} on can take. */
    private static int room(Container c, int first, ItemStack stack) {
        int room = 0;
        for (int i = first; i < c.inventorySlots.size(); i++) {
            if (!(c.inventorySlots.get(i) instanceof Slot slot)) continue;
            ItemStack in = slot.getStack();
            if (in == null) {
                if (slot.isItemValid(stack)) room += limit(slot, stack);
            } else if (sameKind(in, stack)) {
                room += Math.max(0, limit(slot, stack) - ItemStack.mcc$get$stackSize(in));
            }
        }
        return room;
    }

    /** Container.mergeItemStack(stack, first, end, true): tops up matching stacks, then fills empty slots, from the last slot back. */
    private static void merge(Container c, int first, ItemStack stack) {
        for (int pass = 0; pass < 2 && ItemStack.mcc$get$stackSize(stack) > 0; pass++) {
            for (int i = c.inventorySlots.size() - 1; i >= first && ItemStack.mcc$get$stackSize(stack) > 0; i--) {
                if (!(c.inventorySlots.get(i) instanceof Slot slot)) continue;
                ItemStack in = slot.getStack();
                int size = ItemStack.mcc$get$stackSize(stack);
                if (pass == 0 && in != null && sameKind(in, stack)) {
                    int move = Math.min(size, limit(slot, stack) - ItemStack.mcc$get$stackSize(in));
                    if (move <= 0) continue;
                    ItemStack.mcc$set$stackSize(in, ItemStack.mcc$get$stackSize(in) + move);
                    ItemStack.mcc$set$stackSize(stack, size - move);
                    slot.onSlotChanged();
                } else if (pass == 1 && in == null && slot.isItemValid(stack)) {
                    int move = Math.min(size, limit(slot, stack));
                    ItemStack put = stack.copy();
                    ItemStack.mcc$set$stackSize(put, move);
                    ItemStack.mcc$set$stackSize(stack, size - move);
                    slot.putStack(put);
                }
            }
        }
    }

    // ------------------------------------------------------------------ decomposer

    /**
     * DecomposerTileEntity.getStateString (ComputerCraft's status): a portion drawn from the tank is decomposing ("Active"); 1.7.10 looked
     * the tank's placeholder stack up as an item recipe and reported "No Recipe". Returns the recipe, or the placeholder as a non-null mark.
     */
    public static Object stateRecipe(Object recipe, Object tile, Object active) {
        if (recipe != null || active == null || tile == null) return recipe;
        try {
            return active == Reflect.field(tile.getClass(), "cheatTankStack").get(null) ? active : null;
        } catch (IllegalStateException | IllegalAccessException | NullPointerException e) {
            return null;
        }
    }

    /**
     * DecomposerDumpFluidMessage.onMessage: the dump button empties the tank of the decomposer in the sender's world (1.7.10 looked it up in
     * the overworld only, so elsewhere only the client's copy was emptied) and sends the change to the players watching. Only a player
     * within reach of the decomposer can dump it.
     */
    public static Object decomposerDump(Object handler, Object message, Object context) {
        if (!(context instanceof MessageContext ctx) || ctx.getServerHandler() == null || message == null) return null;
        EntityPlayer player = ctx.getServerHandler().playerEntity;
        World world = player == null ? null : Entity.mcc$get$worldObj(player);
        if (world == null || world.isRemote) return null;
        int x, y, z;
        try {
            x = (Integer) Reflect.get(message, "posX");
            y = (Integer) Reflect.get(message, "posY");
            z = (Integer) Reflect.get(message, "posZ");
        } catch (IllegalStateException | ClassCastException e) {
            return null;
        }
        if (player.getDistanceSq(x + 0.5, y + 0.5, z + 0.5) > 64.0) return null;
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile == null || !isA(tile.getClass(), "minechem.tileentity.decomposer.DecomposerTileEntity")) return null;
        invoke0(tile, "dumpFluid");
        try {
            Reflect.set(tile, "tankUpdate", Boolean.TRUE);
        } catch (IllegalStateException e) {
            // another version: the tank still empties
        }
        return null;
    }

    /** GuiFluidTank.draw: the fluid is drawn in its colour (1.7.10 drew every fluid untinted). */
    public static void fluidTint(FluidStack stack) {
        if (stack == null || stack.getFluid() == null) return;
        int rgb = stack.getFluid().getColor(stack);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, 1.0F);
    }

    /** GuiFluidTank.draw: white again before the tank's own textures. */
    public static void whiteTint() {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ fuel

    /**
     * MinechemFuelHandler.getBurnTime: a chemical bucket is looked up as its tube (fuel values are registered per tube; the handler then
     * multiplies by 8 for a bucket, but the bucket itself was never found, so it never burned).
     */
    public static ItemStack fuelStack(ItemStack stack) {
        Item item = stack == null ? null : stack.getItem();
        if (item == null || !isA(item.getClass(), "minechem.item.bucket.MinechemBucketItem")) return stack;
        try {
            Object chemical = Reflect.get(item, "chemical");
            if (chemical == null) return stack;
            Method create = staticMethod(item.getClass().getClassLoader(), "minechem.utils.MinechemUtil", "createItemStack");
            return create != null && create.invoke(null, chemical, 1) instanceof ItemStack tube && tube.getItem() != null ? tube : stack;
        } catch (ReflectiveOperationException | IllegalStateException | IllegalArgumentException e) {
            return stack;
        }
    }

    // ------------------------------------------------------------------ delirium

    private static volatile Method renderEffects;

    /**
     * Minechem.onPreRender: draws the Delirium overlay once, under the HUD (the ALL pass). 1.7.10 subscribed it on the FML bus, where
     * RenderGameOverlayEvent never fires; the fix registers it on the Forge bus, which posts the event for every HUD element.
     */
    public static void deliriumOverlay(Object mod, Object event) {
        if (mod == null || !(event instanceof RenderGameOverlayEvent e) || e.type != RenderGameOverlayEvent.ElementType.ALL) return;
        try {
            Method m = renderEffects;
            if (m == null) {
                m = Class.forName("minechem.render.EffectsRenderer", true, mod.getClass().getClassLoader()).getMethod("renderEffects");
                renderEffects = m;
            }
            m.invoke(null);
        } catch (ReflectiveOperationException e2) {
            // another version of the mod: no overlay, as before
        }
    }

    /** EffectsRenderer.RenderDelirium: the overlay alpha is clamped to 0..220 (1.7.10 shifted 220 * m - 150 unclamped into the top byte). */
    public static int deliriumAlpha(int alpha) {
        return Math.max(0, Math.min(220, alpha));
    }

    // ------------------------------------------------------------------ animation speed

    /** Per-object clock state: the last time it was read and the fraction of a step not yet handed out. */
    private static final class Clock {
        double last = Double.NaN;
        double rest;
        int step;
    }

    private static final Map<Object, Clock> CLOCKS = Collections.synchronizedMap(new WeakHashMap<>());

    private static Clock clock(Object key) {
        return CLOCKS.computeIfAbsent(key, k -> new Clock());
    }

    /** Elapsed units of {@code now} since the clock's last read, between 0 and {@code cap} (0 on the first read). */
    private static double elapsed(Clock c, double now, double cap) {
        double d = Double.isNaN(c.last) ? 0.0 : now - c.last;
        c.last = now;
        return Math.max(0.0, Math.min(cap, d));
    }

    private static double seconds() {
        return System.nanoTime() / 1.0e9;
    }

    /**
     * DecomposerModel.updateWindillRotation / SynthesisModel.updateArm: the step for the game ticks drawn since the model's last frame
     * ({@code perTick} a tick, the 60 fps speed), so the windmill and the arm move per tick with partial-tick interpolation instead of per
     * frame. At most 5 ticks after a model was out of sight.
     */
    public static float tickStep(Object model, float perTick) {
        if (model == null) return 0.0F;
        double now = Client.ticks();
        if (Double.isNaN(now)) return 0.0F;
        synchronized (CLOCKS) {
            return (float) (perTick * elapsed(clock(model), now, 5.0));
        }
    }

    /** ElementGuiHelper.draw (polytool orbit): {@code perSecond} radians a second instead of 0.01 a frame. */
    public static double secondStep(Object key, double perSecond) {
        if (key == null) return 0.0;
        synchronized (CLOCKS) {
            return perSecond * elapsed(clock(key), seconds(), 0.25);
        }
    }

    /** Whole sixtieths of a second since the key's last read, the fraction carried over (a 60 fps frame count). */
    private static int sixtieths(Clock c, double perSixtieth) {
        double units = elapsed(c, seconds(), 0.25) * 60.0 * perSixtieth + c.rest;
        int whole = (int) Math.floor(units);
        c.rest = units - whole;
        return whole;
    }

    /** Microscope / journal slideshow timer: advances by the sixtieths of a second elapsed (a page every 160/60 s) instead of 1 a frame. */
    public static int slideStep(Object gui) {
        if (gui == null) return 0;
        synchronized (CLOCKS) {
            return sixtieths(clock(gui), 1.0);
        }
    }

    /** GuiTab.update start: the tab's slide for this frame, 8 px per sixtieth of a second (1.7.10: 8 px a frame). */
    public static void tabBegin(Object tab) {
        if (tab == null) return;
        synchronized (CLOCKS) {
            Clock c = clock(tab);
            c.step = sixtieths(c, 8.0);
        }
    }

    /** GuiTab.update: the slide {@link #tabBegin} worked out (used for the width and the height). */
    public static int tabStep(Object tab) {
        if (tab == null) return 0;
        synchronized (CLOCKS) {
            Clock c = CLOCKS.get(tab);
            return c == null ? 0 : c.step;
        }
    }

    /** Client-only reads, in their own class so the server never resolves client classes. */
    private static final class Client {
        /** The client world's game time plus the partial tick, or NaN without a world. */
        static double ticks() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.level == null) return Double.NaN;
            return mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        }
    }

    // ------------------------------------------------------------------ reflection

    private static boolean isA(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) if (c.getName().equals(name)) return true;
        return false;
    }

    private static final ConcurrentHashMap<String, java.util.Optional<Method>> METHODS = new ConcurrentHashMap<>();

    /** Calls the no-argument instance method {@code name} (looked up in the class hierarchy); null when it is missing. */
    private static Object invoke0(Object self, String name) {
        Method m = METHODS.computeIfAbsent(self.getClass().getName() + '#' + name, k -> {
            for (Class<?> c = self.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    Method found = c.getDeclaredMethod(name);
                    found.setAccessible(true);
                    return java.util.Optional.of(found);
                } catch (NoSuchMethodException e) {
                    // look in the superclass
                }
            }
            return java.util.Optional.empty();
        }).orElse(null);
        if (m == null) return null;
        try {
            return m.invoke(self);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    /** The public static two-argument method {@code name(?, int)} of {@code className}, or null. */
    private static Method staticMethod(ClassLoader loader, String className, String name) {
        return METHODS.computeIfAbsent(className + '#' + name + "/2", k -> {
            try {
                for (Method m : Class.forName(className, true, loader).getMethods()) {
                    if (m.getName().equals(name) && java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 2
                            && m.getParameterTypes()[1] == int.class) return java.util.Optional.of(m);
                }
            } catch (ClassNotFoundException | LinkageError e) {
                // not there
            }
            return java.util.Optional.empty();
        }).orElse(null);
    }
}
