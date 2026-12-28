package legacyconnector.v1_12_2.net.minecraft.item.crafting;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122;

/** Legacy smelting registry: registrations become modern smelting recipes; one removed from {@link #getSmeltingList()} is left out. */
public class FurnaceRecipes {
    private static final FurnaceRecipes INSTANCE = new FurnaceRecipes();
    /** Input -> output of the registrations, vanilla's included (keys compare by identity, as legacy ItemStacks do). */
    private final java.util.Map<ItemStack, ItemStack> smeltingList = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());

    /** Output -> experience of the mod registrations (the private vanilla map some mods reach by reflection or access transformer). */
    public final java.util.Map<ItemStack, Float> experienceList = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());

    /** The input keys of the vanilla entries: modern recipes already, so never translated again. */
    private final java.util.Set<ItemStack> vanilla = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** The vanilla entries as they were seeded, and which of them 1.12.2 did not have. */
    private final java.util.Map<ItemStack, ItemStack> vanillaResult = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private final java.util.Set<ItemStack> modern = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    private final java.util.concurrent.atomic.AtomicBoolean seeded = new java.util.concurrent.atomic.AtomicBoolean();

    public static FurnaceRecipes instance() {
        return INSTANCE;
    }

    public void addSmeltingRecipe(ItemStack input, ItemStack stack, float experience) {
        input = org.kylebeep.legacyconnector.v1_10_2.bridge.ZeroSizeStacks1102.ingredient(input);
        if (mcc$conflicts(input)) {
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLLog.log.info("Ignored smelting recipe with conflicting input: {} = {}", input, stack);
            return;
        }
        smeltingList.put(input, stack);
        experienceList.put(stack, experience);
        RecipeBridge1122.addSmelting(input, stack, experience);
    }

    /**
     * Whether the list already smelts this input: the first recipe stays, as in 1.12.2. An entry of the game's that 1.12.2 did not have (stone to smooth
     * stone) was in no mod's way, so it goes instead.
     */
    private boolean mcc$conflicts(ItemStack input) {
        seedVanilla();
        synchronized (smeltingList) {
            for (ItemStack in : new java.util.ArrayList<>(smeltingList.keySet())) {
                if (in.getItem() != input.getItem() || in.mcc$rawDamage() != 32767 && in.mcc$rawDamage() != input.mcc$rawDamage()) continue;
                if (!modern.contains(in)) return true;
                smeltingList.remove(in);
            }
        }
        return false;
    }

    /** A vanilla input a mod gave another result: the ids of the modern inputs the key takes, and the new result. */
    public record ChangedVanilla(java.util.Set<String> inputs, net.minecraft.world.item.ItemStack result, float experience) {}

    /** The ids of the modern items whose vanilla entry a mod took out of the list or gave another result: the game must not smelt them its own way. */
    public java.util.Set<String> mcc$removedVanillaInputs() {
        if (!seeded.get()) return java.util.Set.of();
        java.util.List<ItemStack> gone = new java.util.ArrayList<>();
        synchronized (smeltingList) {
            for (var was : java.util.List.copyOf(vanillaResult.entrySet())) {
                ItemStack now = smeltingList.get(was.getKey());
                if (now == null || mcc$differs(now, was.getValue())) gone.add(was.getKey());
            }
        }
        return mcc$modernInputs(gone);
    }

    /** The vanilla entries a mod gave another result (it put one for the vanilla key). */
    public java.util.List<ChangedVanilla> mcc$changedVanilla() {
        java.util.List<ChangedVanilla> out = new java.util.ArrayList<>();
        if (!seeded.get()) return out;
        java.util.Map<ItemStack, ItemStack> changed = new java.util.IdentityHashMap<>();
        synchronized (smeltingList) {
            for (var was : java.util.List.copyOf(vanillaResult.entrySet())) {
                ItemStack now = smeltingList.get(was.getKey());
                if (now != null && mcc$differs(now, was.getValue())) changed.put(was.getKey(), now);
            }
        }
        for (var e : changed.entrySet()) {
            var result = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(e.getValue());
            var inputs = mcc$modernInputs(java.util.List.of(e.getKey()));
            if (result.isEmpty() || inputs.isEmpty()) continue;
            out.add(new ChangedVanilla(inputs, result, mcc$experience(e.getValue(), experienceList.getOrDefault(e.getValue(), 0.0F))));
        }
        out.sort(java.util.Comparator.comparing(c -> c.inputs().toString()));
        return out;
    }

    private static boolean mcc$differs(ItemStack now, ItemStack was) {
        return now != was && (now.getItem() != was.getItem() || now.mcc$rawDamage() != was.mcc$rawDamage() || now.getCount() != was.getCount());
    }

    /** The ids of the game's smelting inputs that the legacy {@code keys} take. */
    private static java.util.Set<String> mcc$modernInputs(java.util.List<ItemStack> keys) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        if (keys.isEmpty()) return out;
        for (var e : org.kylebeep.legacyconnector.core.ModernSmelting.entries()) {
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.input()).toString();
            ItemStack in = modern(id);
            if (in.isEmpty()) continue;
            for (ItemStack key : keys) {
                if (key.getItem() == in.getItem() && (key.mcc$rawDamage() == 32767 || key.mcc$rawDamage() == in.mcc$rawDamage())) {
                    out.add(id);
                    break;
                }
            }
        }
        return out;
    }

    public void addSmeltingRecipeForBlock(Block input, ItemStack stack, float experience) {
        addSmeltingRecipe(new ItemStack(input, 1, 32767), stack, experience);
    }

    public void addSmelting(Item input, ItemStack stack, float experience) {
        addSmeltingRecipe(new ItemStack(input, 1, 32767), stack, experience);
    }

    public ItemStack getSmeltingResult(ItemStack stack) {
        Object[] s = RecipeBridge1122.smeltingFor(stack);
        if (s != null) return (ItemStack) s[1];
        seedVanilla();
        synchronized (smeltingList) {
            for (var e : smeltingList.entrySet()) {
                ItemStack in = e.getKey();
                if (vanilla.contains(in) && in.getItem() == stack.getItem() && (in.mcc$rawDamage() == 32767 || in.mcc$rawDamage() == stack.mcc$rawDamage())) {
                    return e.getValue();
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** The experience a furnace gives for {@code result}: its item's own answer (Forge's {@code Item.getSmeltingExperience}), else the registered one. */
    public static float mcc$experience(ItemStack result, float registered) {
        float own = result == null || result.isEmpty() ? -1.0F : result.getItem().getSmeltingExperience(result);
        return own == -1.0F ? registered : own;
    }

    /** The experience of one smelted {@code stack}, which is a result (the furnace slot asks with what was taken out), not an input. */
    public float getSmeltingExperience(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0F;
        float own = mcc$experience(stack, -1.0F);
        if (own != -1.0F) return own;
        getSmeltingList();
        synchronized (experienceList) {
            for (var e : experienceList.entrySet()) {
                ItemStack out = e.getKey();
                if (out.getItem() == stack.getItem() && (out.mcc$rawDamage() == 32767 || out.mcc$rawDamage() == stack.mcc$rawDamage())) return e.getValue();
            }
        }
        return 0.0F;
    }

    public java.util.Map<ItemStack, ItemStack> getSmeltingList() {
        seedVanilla();
        return smeltingList;
    }

    /**
     * 1.12.2's table held the vanilla smelting recipes and mods copy it into their own machines (a powered furnace). Here those live in
     * the modern recipe manager, which does not exist while mods load, so the list is seeded with the 1.12.2 set on first use. The
     * entries only go into the map; they are not translated to recipes (vanilla has them).
     */
    private void seedVanilla() {
        // claimed without a lock: resolving the Blocks and Items fields may wait for another thread's class initialisation, which may
        // itself be reading this list (a lock here deadlocked chunk generation)
        if (!seeded.compareAndSet(false, true)) return;
        for (String[] r : new String[][] {
            // input kind, input field, input meta, output kind, output field, output meta, experience
            {"B", "SAND", "32767", "B", "GLASS", "0", "0.1"}, {"B", "IRON_ORE", "32767", "I", "IRON_INGOT", "0", "0.7"},
            {"B", "GOLD_ORE", "32767", "I", "GOLD_INGOT", "0", "1.0"}, {"B", "DIAMOND_ORE", "32767", "I", "DIAMOND", "0", "1.0"},
            {"B", "EMERALD_ORE", "32767", "I", "EMERALD", "0", "1.0"}, {"B", "LAPIS_ORE", "32767", "I", "DYE", "4", "0.2"},
            {"B", "COAL_ORE", "32767", "I", "COAL", "0", "0.1"}, {"B", "REDSTONE_ORE", "32767", "I", "REDSTONE", "0", "0.7"},
            {"B", "QUARTZ_ORE", "32767", "I", "QUARTZ", "0", "0.2"}, {"B", "LOG", "32767", "I", "COAL", "1", "0.15"},
            {"B", "LOG2", "32767", "I", "COAL", "1", "0.15"}, {"B", "NETHERRACK", "32767", "I", "NETHERBRICK", "0", "0.1"},
            {"B", "CLAY", "32767", "B", "HARDENED_CLAY", "0", "0.35"}, {"B", "CACTUS", "32767", "I", "DYE", "2", "0.2"},
            {"B", "COBBLESTONE", "32767", "B", "STONE", "0", "0.1"}, {"B", "STONEBRICK", "0", "B", "STONEBRICK", "2", "0.1"},
            {"B", "SPONGE", "1", "B", "SPONGE", "0", "0.15"}, {"I", "CLAY_BALL", "32767", "I", "BRICK", "0", "0.3"},
            {"I", "PORKCHOP", "32767", "I", "COOKED_PORKCHOP", "0", "0.35"}, {"I", "BEEF", "32767", "I", "COOKED_BEEF", "0", "0.35"},
            {"I", "CHICKEN", "32767", "I", "COOKED_CHICKEN", "0", "0.35"}, {"I", "MUTTON", "32767", "I", "COOKED_MUTTON", "0", "0.35"},
            {"I", "RABBIT", "32767", "I", "COOKED_RABBIT", "0", "0.35"}, {"I", "FISH", "0", "I", "COOKED_FISH", "0", "0.35"},
            {"I", "FISH", "1", "I", "COOKED_FISH", "1", "0.35"}, {"I", "POTATO", "32767", "I", "BAKED_POTATO", "0", "0.35"},
            {"I", "CHORUS_FRUIT", "32767", "I", "CHORUS_FRUIT_POPPED", "0", "0.1"},
        }) {
            try {
                ItemStack in = stack(r[0], r[1], Integer.parseInt(r[2]));
                ItemStack out = stack(r[3], r[4], Integer.parseInt(r[5]));
                if (in.isEmpty() || out.isEmpty()) continue;
                smeltingList.put(in, out);
                experienceList.put(out, Float.parseFloat(r[6]));
                vanilla.add(in);
                vanillaResult.put(in, out);
            } catch (ReflectiveOperationException | RuntimeException e) {
                // an entry the host cannot resolve is left out
            }
        }
        seedModern();
    }

    /**
     * The game's own smelting recipes for what 1.12 did not have (deepslate and copper ores, raw ores, wood, ancient debris...), from the
     * shared vanilla-pack reader (tag ingredients expanded): a mod's powered furnace copies this list once, while mods load.
     */
    private void seedModern() {
        try {
            for (var e : org.kylebeep.legacyconnector.core.ModernSmelting.entries()) {
                ItemStack in = modern(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.input()).toString());
                if (in.isEmpty() || listed(in)) continue;
                ItemStack out = modern(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.result().getItem()).toString());
                if (out.isEmpty()) continue;
                out.setCount(e.result().getCount());
                smeltingList.put(in, out);
                experienceList.put(out, e.experience());
                vanilla.add(in);
                vanillaResult.put(in, out);
                modern.add(in);
            }
        } catch (RuntimeException | LinkageError e) {
            // without the vanilla pack the 1.12 entries stay
        }
    }

    /** The legacy stack of a modern item id (empty for none). */
    private static ItemStack modern(String id) {
        if (id == null) return ItemStack.EMPTY;
        var rl = net.minecraft.resources.Identifier.tryParse(id);
        if (rl == null) return ItemStack.EMPTY;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(rl);
        if (item == net.minecraft.world.item.Items.AIR) return ItemStack.EMPTY;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item));
    }

    /** Whether an input of the list already takes this stack. */
    private boolean listed(ItemStack stack) {
        synchronized (smeltingList) {
            for (ItemStack in : smeltingList.keySet()) {
                if (in.getItem() == stack.getItem() && (in.mcc$rawDamage() == 32767 || in.mcc$rawDamage() == stack.mcc$rawDamage())) return true;
            }
        }
        return false;
    }

    private static ItemStack stack(String kind, String field, int meta) throws ReflectiveOperationException {
        if (kind.equals("B")) {
            return new ItemStack((Block) legacyconnector.v1_12_2.net.minecraft.init.Blocks.class.getField(field).get(null), 1, meta);
        }
        return new ItemStack((Item) legacyconnector.v1_12_2.net.minecraft.init.Items.class.getField(field).get(null), 1, meta);
    }
}
