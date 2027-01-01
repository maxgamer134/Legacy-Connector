package legacyconnector.v1_7_10.net.minecraft.item.crafting;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.core.recipe.UnlistedKinds;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/** Legacy smelting registry; registrations become modern smelting recipes. Lookups see legacy registrations. */
public class FurnaceRecipes {
    private static final FurnaceRecipes smeltingBase = new FurnaceRecipes();
    @SuppressWarnings("rawtypes")
    private final Map smeltingList = new org.kylebeep.legacyconnector.core.SeededMap<>(this::mcc$seed);
    @SuppressWarnings("rawtypes")
    private final Map experienceList = new org.kylebeep.legacyconnector.core.SeededMap<>(this::mcc$seed);
    /** Forge 3.x's {@code FurnaceRecipes.metaSmeltingList}: (item id, damage) to the result, for the registrations of one damage value (read by name by mods that merge recipes). */
    @SuppressWarnings("rawtypes")
    public final Map metaSmeltingList = new HashMap();

    public static FurnaceRecipes smelting() {
        return smeltingBase;
    }

    public void addSmeltingRecipeForBlock(Block input, ItemStack output, float xp) {
        addSmelting(Item.getItemFromBlock(input), output, xp);
    }

    public void addSmelting(Item input, ItemStack output, float xp) {
        addSmeltingRecipe(new ItemStack(input, 1, 32767), output, xp);
    }

    @SuppressWarnings("unchecked")
    public void addSmeltingRecipe(ItemStack input, ItemStack output, float xp) {
        getSmeltingList();
        // a mod smelting an input a vanilla entry takes (same item, same damage) to another result replaces that entry, as the id-keyed map of 1.4.7
        // did (RedPower's Stone -> Stone Wafer over the Smooth Stone the host smelts): the vanilla entry counts as removed, so its modern recipes go
        if (input.getItem() != null) {
            synchronized (vanilla) {
                for (Object key : new java.util.ArrayList<>(vanilla)) {
                    ItemStack k = (ItemStack) key;
                    if (k.getItem() != input.getItem() || k.getItemDamage() != input.getItemDamage() || !smeltingList.containsKey(key)) continue;
                    ItemStack was = vanillaResult.get(key);
                    if (was != null && was.getItem() == output.getItem() && was.getItemDamage() == output.getItemDamage()) continue;
                    smeltingList.remove(key);
                }
            }
        }
        smeltingList.put(input, output);
        if (input.getItem() != null && input.getItemDamage() != 32767) {
            metaSmeltingList.put(java.util.Arrays.asList(legacyconnector.v1_6_4.net.minecraft.util.Ids.itemId(input.getItem()), input.getItemDamage()), output);
        }
        experienceList.put(output, xp);
        RecipeBridge.addSmelting(input, output, xp);
    }

    public ItemStack getSmeltingResult(ItemStack input) {
        if (input == null) return null;
        getSmeltingList();
        for (Object o : smeltingList.entrySet()) {
            Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
            if (!func_151397_a(input, (ItemStack) e.getKey())) continue;
            // a vanilla entry: once a server runs the recipe manager decides (a data pack may have removed or changed it)
            if (vanilla.contains(e.getKey()) && mcc$recipeLevel() != null) {
                return mcc$changed(e.getKey(), e.getValue()) ? (ItemStack) e.getValue() : mcc$modernResult(input);
            }
            // a data pack or KubeJS changed or removed the translated recipe: the recipe manager decides
            if (RecipeBridge.replacementOf(e.getKey()) != null) return mcc$modernResult(input);
            return (ItemStack) e.getValue();
        }
        return mcc$modernResult(input);
    }

    /** Where recipes are looked up: the server's world, else the world of a client on another server, which has the server's recipes. */
    private static net.minecraft.world.level.Level mcc$recipeLevel() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.overworld();
        return net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? ClientRecipes.level() : null;
    }

    /** Only loaded on the client. */
    private static final class ClientRecipes {
        static net.minecraft.world.level.Level level() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            Object level = mc == null ? null : mc.level; // through Object: a server that verifies this class must not need ClientLevel
            return (net.minecraft.world.level.Level) level;
        }
    }

    private static volatile Object mcc$cacheOwner;
    private static volatile Map<net.minecraft.world.item.Item, Modern> MCC$MODERN = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile long mcc$generation;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(FurnaceRecipes::mcc$forgetResults);
    }

    private static synchronized void mcc$forgetResults() {
        mcc$generation++;
        mcc$cacheOwner = null;
        // A recipe callback may still be computing in the old map. Never clear and reuse it.
        MCC$MODERN = new java.util.concurrent.ConcurrentHashMap<>();
    }

    /** What the game smelts an item to, and the recipe's id (null: to nothing). */
    private record Modern(net.minecraft.resources.ResourceLocation id, net.minecraft.world.item.ItemStack result) {}
    private static final Modern NOTHING = new Modern(null, net.minecraft.world.item.ItemStack.EMPTY);

    /**
     * Whether a recipe of the game may answer for {@code input}: not when a mod took its entry out of the list, which was the end of it in 1.7.10. The
     * game keeps the recipe until the data packs are loaded again.
     */
    static boolean mcc$answers(net.minecraft.resources.ResourceLocation id, ItemStack input) {
        FurnaceRecipes list = smeltingBase;
        if (RecipeBridge.smeltingGone(id, list.smeltingList)) return false;
        // the copy of an entry for another kind, whose item this one's stack borrows
        if (UnlistedKinds.carried(ItemStack.mcc$toModern(input)) && Boolean.FALSE.equals(RecipeBridge.oldSmelts(id, ItemStack.mcc$toModern(input)))) return false;
        // the game's own, or the copy with the result a mod gave it (VanillaSmeltingRemovals)
        if (!"minecraft".equals(id.getNamespace()) && !("legacyconnector".equals(id.getNamespace()) && id.getPath().startsWith("vanilla_changed/"))) return true;
        boolean removed = false;
        for (Object key : list.vanilla) {
            if (!list.func_151397_a(input, (ItemStack) key)) continue;
            if (list.smeltingList.containsKey(key)) return true;
            removed = true;
        }
        return !removed;
    }

    /** The answers found so far. A client keeps its recipe manager when the server sends new recipes: the recipes themselves are compared. */
    private static synchronized Map<net.minecraft.world.item.Item, Modern> mcc$results(net.minecraft.world.item.crafting.RecipeManager manager, long started) {
        if (started != mcc$generation) return null;
        Object recipes = manager.byName;
        if (mcc$cacheOwner != recipes) {
            MCC$MODERN = new java.util.concurrent.ConcurrentHashMap<>();
            mcc$cacheOwner = recipes;
        }
        return MCC$MODERN;
    }

    /**
     * The vanilla smelting recipes 1.7.10's table held live in the modern recipe manager: once a server runs, an input no legacy
     * recipe takes is looked up there (cached per item, as smelting inputs are matched by item), so mod furnaces and machines
     * built on {@code getSmeltingResult} smelt ores and food as before.
     */
    private static ItemStack mcc$modernResult(ItemStack input) {
        long started = mcc$generation;
        if (input == null || input.getItem() == null) return null;
        var level = mcc$recipeLevel();
        if (level == null) return null;
        var manager = level.getRecipeManager();
        Map<net.minecraft.world.item.Item, Modern> results = mcc$results(manager, started);
        if (results == null) return null;
        net.minecraft.world.item.ItemStack modern = ItemStack.mcc$toModern(input);
        if (modern.isEmpty()) return null;
        Modern known = results.get(modern.getItem());
        if (known == null || known.id != null && !mcc$answers(known.id, input)) {
            boolean refused = false;
            try {
                var in = new net.minecraft.world.item.crafting.SingleRecipeInput(new net.minecraft.world.item.ItemStack(modern.getItem()));
                var type = net.minecraft.world.item.crafting.RecipeType.SMELTING;
                var found = manager.getRecipeFor(type, in, level);
                if (found.isPresent() && !mcc$answers(found.get().id(), input)) {
                    refused = true; // of this damage value, and until the mod puts it back: not remembered
                    found = manager.getRecipesFor(type, in, level).stream().filter(h -> mcc$answers(h.id(), input)).findFirst();
                }
                known = found.map(h -> new Modern(h.id(), h.value().getResultItem(level.registryAccess()).copy())).orElse(NOTHING);
            } catch (RuntimeException e) {
                known = NOTHING;
            }
            if (!refused) results.put(modern.getItem(), known);
        }
        return known.result.isEmpty() ? null : ItemStack.mcc$wrap(known.result.copy());
    }

    public boolean func_151397_a(ItemStack a, ItemStack b) {
        return b.getItem() == a.getItem() && (b.getItemDamage() == 32767 || b.getItemDamage() == a.getItemDamage());
    }

    /** The input keys of the vanilla entries (modern recipes already, so never translated again). */
    private final java.util.Set<Object> vanilla = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** The result each vanilla entry was seeded with, so a mod writing another result for a vanilla input is noticed. */
    private final java.util.Map<Object, ItemStack> vanillaResult = new java.util.IdentityHashMap<>();
    private final java.util.concurrent.atomic.AtomicBoolean seeded = new java.util.concurrent.atomic.AtomicBoolean();

    /**
     * 1.7.10's list held vanilla's smelting recipes, and mods copy it into their own machines (a powered furnace) while loading, when
     * the modern recipe manager does not exist yet: so it is seeded once with the 1.7.10 set (the map only: no recipes are translated,
     * vanilla has them). Claimed without a lock because resolving the init fields may wait for another thread's class initialisation.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public Map getSmeltingList() {
        mcc$seed();
        return smeltingList;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void mcc$seed() {
        if (seeded.compareAndSet(false, true)) {
            for (String[] r : new String[][] {
                {"B", "sand", "32767", "B", "glass", "0", "0.1"}, {"B", "iron_ore", "32767", "I", "iron_ingot", "0", "0.7"},
                {"B", "gold_ore", "32767", "I", "gold_ingot", "0", "1.0"}, {"B", "diamond_ore", "32767", "I", "diamond", "0", "1.0"},
                {"B", "emerald_ore", "32767", "I", "emerald", "0", "1.0"}, {"B", "lapis_ore", "32767", "I", "dye", "4", "0.2"},
                {"B", "coal_ore", "32767", "I", "coal", "0", "0.1"}, {"B", "redstone_ore", "32767", "I", "redstone", "0", "0.7"},
                {"B", "quartz_ore", "32767", "I", "quartz", "0", "0.2"}, {"B", "log", "32767", "I", "coal", "1", "0.15"},
                {"B", "log2", "32767", "I", "coal", "1", "0.15"}, {"B", "netherrack", "32767", "I", "netherbrick", "0", "0.1"},
                {"B", "clay", "32767", "B", "hardened_clay", "0", "0.35"}, {"B", "cactus", "32767", "I", "dye", "2", "0.2"},
                {"B", "cobblestone", "32767", "B", "stone", "0", "0.1"}, {"B", "stonebrick", "0", "B", "stonebrick", "2", "0.1"},
                {"I", "clay_ball", "32767", "I", "brick", "0", "0.3"}, {"I", "porkchop", "32767", "I", "cooked_porkchop", "0", "0.35"},
                {"I", "beef", "32767", "I", "cooked_beef", "0", "0.35"}, {"I", "chicken", "32767", "I", "cooked_chicken", "0", "0.35"},
                {"I", "fish", "0", "I", "cooked_fished", "0", "0.35"}, {"I", "fish", "1", "I", "cooked_fished", "1", "0.35"},
                {"I", "potato", "32767", "I", "baked_potato", "0", "0.35"},
            }) {
                try {
                    ItemStack in = mcc$stack(r[0], r[1], Integer.parseInt(r[2]));
                    ItemStack out = mcc$stack(r[3], r[4], Integer.parseInt(r[5]));
                    if (in.getItem() == null || out.getItem() == null) continue;
                    smeltingList.put(in, out);
                    experienceList.put(out, Float.parseFloat(r[6]));
                    vanilla.add(in);
                    vanillaResult.put(in, out);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // an entry the host cannot resolve is left out
                }
            }
            mcc$seedModern();
        }
    }

    /**
     * What the game smelts that 1.7.10 did not (raw ores, wood and stripped logs, glazed terracotta, ancient debris...): a mod machine that
     * copies the list at load would never smelt it. Read from the vanilla pack, tags expanded; inputs an entry already takes are skipped.
     */
    @SuppressWarnings("unchecked")
    private void mcc$seedModern() {
        try {
            for (var e : org.kylebeep.legacyconnector.core.ModernSmelting.entries()) {
                ItemStack in = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(e.input()));
                if (in == null || in.getItem() == null) continue;
                if (!in.getItem().getHasSubtypes()) in = new ItemStack(in.getItem(), 1, 32767);
                boolean listed = false;
                for (Object k : smeltingList.keySet()) {
                    if (func_151397_a(in, (ItemStack) k)) {
                        listed = true;
                        break;
                    }
                }
                if (listed) continue;
                ItemStack out = ItemStack.mcc$wrap(e.result().copy());
                if (out == null) continue;
                smeltingList.put(in, out);
                experienceList.put(out, e.experience());
                vanilla.add(in);
                vanillaResult.put(in, out);
            }
        } catch (RuntimeException | LinkageError e) {
            // without the vanilla pack the 1.7.10 entries stay
        }
    }

    /** Whether a mod gave the vanilla entry {@code key} another result than it was seeded with. */
    private boolean mcc$changed(Object key, Object value) {
        ItemStack was = vanillaResult.get(key);
        if (was == null || value == was) return false;
        if (!(value instanceof ItemStack now)) return true;
        return now.getItem() != was.getItem() || now.getItemDamage() != was.getItemDamage() || ItemStack.mcc$get$stackSize(now) != ItemStack.mcc$get$stackSize(was);
    }

    /** A vanilla input a mod gave another result: the vanilla pack's smelting inputs the key took, and the new result (modern). */
    public record ChangedVanilla(java.util.Set<String> inputs, String result, int count, float experience) {}

    /**
     * The modern items of the vanilla entries mods removed from the list (1.7.10 mods took vanilla smelting results out this way and expected
     * the input not to smelt any more): the ids of the vanilla pack's smelting inputs each removed key took. Inputs whose result a mod changed
     * are in it too (their vanilla recipes give way to {@link #mcc$changedVanilla}). Empty when nothing was removed or changed.
     */
    public java.util.Set<String> mcc$removedVanillaInputs() {
        java.util.List<Object> removed = new java.util.ArrayList<>();
        java.util.Map<Object, Object> changed = new java.util.IdentityHashMap<>();
        mcc$vanillaEdits(removed, changed);
        removed.addAll(changed.keySet());
        return mcc$modernInputs(removed);
    }

    /** The vanilla inputs whose result a mod changed (writing another result for the vanilla key), grouped per key. */
    public java.util.List<ChangedVanilla> mcc$changedVanilla() {
        java.util.Map<Object, Object> changed = new java.util.IdentityHashMap<>();
        mcc$vanillaEdits(new java.util.ArrayList<>(), changed);
        java.util.List<ChangedVanilla> out = new java.util.ArrayList<>();
        for (var e : changed.entrySet()) {
            if (!(e.getValue() instanceof ItemStack result) || result.getItem() == null) continue;
            net.minecraft.world.item.ItemStack modern = ItemStack.mcc$toModern(result);
            if (modern.isEmpty()) continue;
            java.util.Set<String> inputs = mcc$modernInputs(java.util.List.of(e.getKey()));
            if (inputs.isEmpty()) continue;
            Object xp = experienceList.get(result);
            out.add(new ChangedVanilla(inputs, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern.getItem()).toString(), modern.getCount(),
                    mcc$experience(result, xp instanceof Float f ? f : 0.0F)));
        }
        out.sort(java.util.Comparator.comparing(c -> c.inputs().toString()));
        return out;
    }

    private void mcc$vanillaEdits(java.util.List<Object> removed, java.util.Map<Object, Object> changed) {
        getSmeltingList();
        java.util.Map<Object, Object> now = new java.util.IdentityHashMap<>();
        synchronized (vanilla) {
            for (Object o : new java.util.ArrayList<>(smeltingList.entrySet())) {
                Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
                now.put(e.getKey(), e.getValue());
            }
            for (Object key : vanilla) {
                if (!now.containsKey(key)) removed.add(key);
                else if (mcc$changed(key, now.get(key))) changed.put(key, now.get(key));
            }
        }
    }

    /** The ids of the vanilla pack's smelting inputs that the legacy {@code keys} take. */
    private java.util.Set<String> mcc$modernInputs(java.util.List<Object> keys) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        if (keys.isEmpty()) return out;
        for (var e : org.kylebeep.legacyconnector.core.ModernSmelting.entries()) {
            ItemStack in = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(e.input()));
            if (in == null || in.getItem() == null) continue;
            for (Object key : keys) {
                if (func_151397_a(in, (ItemStack) key)) {
                    out.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.input()).toString());
                    break;
                }
            }
        }
        return out;
    }

    private static ItemStack mcc$stack(String kind, String field, int damage) throws ReflectiveOperationException {
        if (kind.equals("B")) {
            return new ItemStack((Block) legacyconnector.v1_7_10.net.minecraft.init.Blocks.class.getField(field).get(null), 1, damage);
        }
        return new ItemStack((Item) legacyconnector.v1_7_10.net.minecraft.init.Items.class.getField(field).get(null), 1, damage);
    }

    /** The experience a furnace gives for {@code result}: its item's own answer (Forge's {@code Item.getSmeltingExperience}), else the registered one. */
    public static float mcc$experience(ItemStack result, float registered) {
        float own = result == null || result.getItem() == null ? -1.0F : result.getItem().getSmeltingExperience(result);
        return own == -1.0F ? registered : own;
    }

    /** The experience of one smelted {@code stack} (a result): what its item answers itself, else what its recipe was registered with. */
    public float getSmeltingExperience(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return 0.0F;
        float own = stack.getItem().getSmeltingExperience(stack);
        if (own != -1.0F) return own;
        getSmeltingList();
        for (Object o : experienceList.entrySet()) {
            Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
            if (func_151397_a(stack, (ItemStack) e.getKey())) return (Float) e.getValue();
        }
        return 0.0F;
    }
}
