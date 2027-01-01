package org.kylebeep.legacyconnector.compat.forestry;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.fuels.EngineBronzeFuel;
import legacyconnector.v1_7_10.forestry.api.fuels.EngineCopperFuel;
import legacyconnector.v1_7_10.forestry.api.fuels.FermenterFuel;
import legacyconnector.v1_7_10.forestry.api.fuels.FuelManager;
import legacyconnector.v1_7_10.forestry.api.fuels.MoistenerFuel;
import legacyconnector.v1_7_10.forestry.api.fuels.RainSubstrate;
import legacyconnector.v1_7_10.forestry.api.recipes.ICarpenterRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.ICentrifugeRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IDescriptiveRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IFabricatorRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IFabricatorSmeltingRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IFermenterRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IForestryRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IMoistenerRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.ISqueezerRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.IStillRecipe;
import legacyconnector.v1_7_10.forestry.api.recipes.RecipeManagers;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.compat.forestry.base.ICarpenterManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.ICentrifugeManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IFabricatorManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IFabricatorSmeltingManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IFermenterManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IMoistenerManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.ISqueezerManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IStillManagerBase;
import org.kylebeep.legacyconnector.compat.forestry.genetics.AlleleRegistry;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/**
 * Forestry 4.x machine recipe managers. Legacy mods add carpenter, centrifuge, squeezer, fermenter, moistener, still and fabricator
 * recipes in code; Forestry 1.21 reads its machine recipes from data, so each one becomes a recipe of the generated recipe pack
 * ({@code data/<ns>/recipe/legacy_forestry/<machine>/<n>.json}) in alpha9's format, and FuelManager's maps become fuel data maps.
 * Numbers keep Forestry 4.x's meaning (squeezer remnant chance in percent becomes 0-1, everything else carries over).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class ForestryRecipes {
    private ForestryRecipes() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Recipes in the order mods added them, per machine. */
    static final Map<String, List<IForestryRecipe>> RECIPES = new LinkedHashMap<>();

    private static synchronized boolean add(String machine, IForestryRecipe r) {
        if (r == null) return false;
        RECIPES.computeIfAbsent(machine, k -> new ArrayList<>()).add(r);
        return true;
    }

    private static synchronized boolean remove(String machine, IForestryRecipe r) {
        List<IForestryRecipe> l = RECIPES.get(machine);
        return l != null && l.remove(r);
    }

    private static synchronized List<IForestryRecipe> list(String machine) {
        return new ArrayList<>(RECIPES.getOrDefault(machine, Collections.emptyList()));
    }

    private static Map asMap(String machine) {
        Map m = new LinkedHashMap();
        for (IForestryRecipe r : list(machine)) m.put(r, r);
        return m;
    }

    public static void install() {
        RecipeManagers.carpenterManager = new Carpenter();
        RecipeManagers.centrifugeManager = new Centrifuge();
        RecipeManagers.squeezerManager = new Squeezer();
        RecipeManagers.fermenterManager = new Fermenter();
        RecipeManagers.moistenerManager = new Moistener();
        RecipeManagers.stillManager = new Still();
        RecipeManagers.fabricatorManager = new Fabricator();
        RecipeManagers.fabricatorSmeltingManager = new FabricatorSmelting();
        RecipeManagers.craftingProviders.add(RecipeManagers.carpenterManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.centrifugeManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.squeezerManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.fermenterManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.moistenerManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.stillManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.fabricatorManager);
        RecipeManagers.craftingProviders.add(RecipeManagers.fabricatorSmeltingManager);
    }

    // ---- legacy recipe objects (what recipes() hands back to legacy code) ----

    /** A shaped grid as Forestry 4.x's ShapedRecipeCustom keeps it: the raw legacy pattern and the output. */
    static final class Grid implements IDescriptiveRecipe {
        final ItemStack output;
        final Object[] pattern;

        Grid(ItemStack output, Object[] pattern) {
            this.output = output;
            this.pattern = pattern == null ? new Object[0] : pattern;
        }

        private int rows() {
            int n = 0;
            for (Object o : pattern) if (o instanceof String) n++;
                else if (o instanceof String[] a) n += a.length;
            return n;
        }

        @Override public int getWidth() {
            int w = 0;
            for (Object o : pattern) {
                if (o instanceof String s) w = Math.max(w, s.length());
                else if (o instanceof String[] a) for (String s : a) w = Math.max(w, s.length());
            }
            return w;
        }

        @Override public int getHeight() { return rows(); }
        @Override public Object[] getIngredients() { return pattern; }
        @Override public boolean preserveNBT() { return false; }
        @Override public boolean matches(IInventory inv, World world) { return false; }
        @Override public boolean matches(InventoryCrafting inv, World world) { return false; }
        @Override public ItemStack getCraftingResult(InventoryCrafting inv) { return output == null ? null : output.copy(); }
        @Override public int getRecipeSize() { return getWidth() * getHeight(); }
        @Override public ItemStack getRecipeOutput() { return output; }
    }

    record CarpenterRecipe(int time, FluidStack liquid, ItemStack box, Grid grid) implements ICarpenterRecipe {
        @Override public int getPackagingTime() { return time; }
        @Override public IDescriptiveRecipe getCraftingGridRecipe() { return grid; }
        @Override public ItemStack getBox() { return box; }
        @Override public FluidStack getFluidResource() { return liquid; }
    }

    record CentrifugeRecipe(int time, ItemStack input, Map products) implements ICentrifugeRecipe {
        @Override public ItemStack getInput() { return input; }
        @Override public int getProcessingTime() { return time; }
        @Override public Map getAllProducts() { return Collections.unmodifiableMap(products); }

        @Override
        public Collection getProducts(Random rand) {
            List out = new ArrayList();
            for (Object o : products.entrySet()) {
                Map.Entry e = (Map.Entry) o;
                float chance = ((Number) e.getValue()).floatValue();
                if (rand.nextFloat() < chance) out.add(((ItemStack) e.getKey()).copy());
            }
            return out;
        }
    }

    record SqueezerRecipe(int time, ItemStack[] resources, FluidStack output, ItemStack remnant, float chance) implements ISqueezerRecipe {
        @Override public ItemStack[] getResources() { return resources; }
        @Override public int getProcessingTime() { return time; }
        @Override public ItemStack getRemnants() { return remnant; }
        @Override public float getRemnantsChance() { return chance; }
        @Override public FluidStack getFluidOutput() { return output; }
    }

    /** A squeezer container recipe (Forestry 4.x's addContainerRecipe): emptying a filled container gives its fluid and maybe a remnant. */
    record ContainerRecipe(int time, ItemStack container, ItemStack remnant, float chance) implements IForestryRecipe {}

    record FermenterRecipe(ItemStack resource, int value, float modifier, FluidStack output, FluidStack liquid) implements IFermenterRecipe {
        @Override public ItemStack getResource() { return resource; }
        @Override public FluidStack getFluidResource() { return liquid; }
        @Override public int getFermentationValue() { return value; }
        @Override public float getModifier() { return modifier; }
        @Override public Fluid getOutput() { return output == null ? null : output.getFluid(); }
    }

    record MoistenerRecipe(ItemStack resource, ItemStack product, int time) implements IMoistenerRecipe {
        @Override public int getTimePerItem() { return time; }
        @Override public ItemStack getResource() { return resource; }
        @Override public ItemStack getProduct() { return product; }
    }

    record StillRecipe(int time, FluidStack input, FluidStack output) implements IStillRecipe {
        @Override public int getCyclesPerUnit() { return time; }
        @Override public FluidStack getInput() { return input; }
        @Override public FluidStack getOutput() { return output; }
    }

    record FabricatorRecipe(ItemStack plan, FluidStack molten, Grid grid) implements IFabricatorRecipe {
        @Override public FluidStack getLiquid() { return molten; }
        @Override public Object[] getIngredients() { return grid.pattern; }
        @Override public int getWidth() { return grid.getWidth(); }
        @Override public int getHeight() { return grid.getHeight(); }
        @Override public boolean preservesNbt() { return false; }
        @Override public ItemStack getPlan() { return plan; }
        @Override public ItemStack getRecipeOutput() { return grid.output; }
        @Override public ItemStack getCraftingResult(IInventory inv) { return grid.output == null ? null : grid.output.copy(); }
        @Override public boolean matches(ItemStack plan, ItemStack[][] grid) { return false; }
    }

    record SmeltingRecipe(ItemStack resource, FluidStack product, int meltingPoint) implements IFabricatorSmeltingRecipe {
        @Override public ItemStack getResource() { return resource; }
        @Override public int getMeltingPoint() { return meltingPoint; }
        @Override public FluidStack getProduct() { return product; }
    }

    // ---- managers ----

    static final class Carpenter extends ICarpenterManagerBase {
        @Override public void addRecipe(ItemStack box, ItemStack product, Object[] pattern) { addRecipe(5, null, box, product, pattern); }
        @Override public void addRecipe(int time, ItemStack box, ItemStack product, Object[] pattern) { addRecipe(time, null, box, product, pattern); }

        @Override
        public void addRecipe(int time, FluidStack liquid, ItemStack box, ItemStack product, Object[] pattern) {
            add("carpenter", new CarpenterRecipe(time, liquid, box, new Grid(product, pattern)));
        }

        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof ICarpenterRecipe && add("carpenter", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("carpenter", r); }
        @Override public Collection recipes() { return list("carpenter"); }
        @Override public Map getRecipes() { return asMap("carpenter"); }
    }

    static final class Centrifuge extends ICentrifugeManagerBase {
        @Override
        public void addRecipe(int time, ItemStack input, Map products) {
            add("centrifuge", new CentrifugeRecipe(time, input, products == null ? new LinkedHashMap() : new LinkedHashMap(products)));
        }

        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof ICentrifugeRecipe && add("centrifuge", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("centrifuge", r); }
        @Override public Collection recipes() { return list("centrifuge"); }
        @Override public Map getRecipes() { return asMap("centrifuge"); }
    }

    static final class Squeezer extends ISqueezerManagerBase {
        @Override
        public void addRecipe(int time, ItemStack[] resources, FluidStack output, ItemStack remnant, int chance) {
            add("squeezer", new SqueezerRecipe(time, resources, output, remnant, chance / 100f));
        }

        @Override public void addRecipe(int time, ItemStack[] resources, FluidStack output) { addRecipe(time, resources, output, null, 0); }

        @Override
        public void addContainerRecipe(int time, ItemStack container, ItemStack remnant, float chance) {
            add("squeezer_container", new ContainerRecipe(time, container, remnant, chance));
        }

        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof ISqueezerRecipe && add("squeezer", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("squeezer", r) || remove("squeezer_container", r); }
        @Override public Collection recipes() { return list("squeezer"); }
        @Override public Map getRecipes() { return asMap("squeezer"); }
    }

    static final class Fermenter extends IFermenterManagerBase {
        @Override
        public void addRecipe(ItemStack resource, int value, float modifier, FluidStack output, FluidStack liquid) {
            add("fermenter", new FermenterRecipe(resource, value, modifier, output, liquid));
        }

        /** Forestry 4.x: without a liquid the fermenter takes water. */
        @Override
        public void addRecipe(ItemStack resource, int value, float modifier, FluidStack output) {
            addRecipe(resource, value, modifier, output, null);
        }

        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof IFermenterRecipe && add("fermenter", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("fermenter", r); }
        @Override public Collection recipes() { return list("fermenter"); }
        @Override public Map getRecipes() { return asMap("fermenter"); }
    }

    static final class Moistener extends IMoistenerManagerBase {
        @Override public void addRecipe(ItemStack resource, ItemStack product, int time) { add("moistener", new MoistenerRecipe(resource, product, time)); }
        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof IMoistenerRecipe && add("moistener", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("moistener", r); }
        @Override public Collection recipes() { return list("moistener"); }
        @Override public Map getRecipes() { return asMap("moistener"); }
    }

    static final class Still extends IStillManagerBase {
        @Override public void addRecipe(int time, FluidStack input, FluidStack output) { add("still", new StillRecipe(time, input, output)); }
        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof IStillRecipe && add("still", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("still", r); }
        @Override public Collection recipes() { return list("still"); }
        @Override public Map getRecipes() { return asMap("still"); }
    }

    static final class Fabricator extends IFabricatorManagerBase {
        @Override
        public void addRecipe(ItemStack plan, FluidStack molten, ItemStack result, Object[] pattern) {
            add("fabricator", new FabricatorRecipe(plan, molten, new Grid(result, pattern)));
        }

        @Override public void addSmelting(ItemStack resource, FluidStack molten, int meltingPoint) { add("fabricator_smelting", new SmeltingRecipe(resource, molten, meltingPoint)); }
        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof IFabricatorRecipe && add("fabricator", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("fabricator", r); }
        @Override public Collection recipes() { return list("fabricator"); }
        @Override public Map getRecipes() { return asMap("fabricator"); }
    }

    static final class FabricatorSmelting extends IFabricatorSmeltingManagerBase {
        @Override public void addSmelting(ItemStack resource, FluidStack molten, int meltingPoint) { add("fabricator_smelting", new SmeltingRecipe(resource, molten, meltingPoint)); }
        @Override public boolean addRecipe(IForestryRecipe r) { return r instanceof IFabricatorSmeltingRecipe && add("fabricator_smelting", r); }
        @Override public boolean removeRecipe(IForestryRecipe r) { return remove("fabricator_smelting", r); }
        @Override public Collection recipes() { return list("fabricator_smelting"); }
        @Override public Map getRecipes() { return asMap("fabricator_smelting"); }
    }

    // ---- JSON ----

    static String fluidId(Fluid legacy) {
        if (legacy == null) return null;
        var modern = FluidBridge.modernOf(legacy);
        if (modern == null) return null;
        return BuiltInRegistries.FLUID.getKey(modern).toString();
    }

    static JsonObject fluidJson(FluidStack s) {
        if (s == null || s.getFluid() == null) return null;
        String id = fluidId(s.getFluid());
        if (id == null || id.equals("minecraft:empty")) throw new IllegalArgumentException("fluid " + s.getFluid().getName() + " has no modern fluid");
        JsonObject o = new JsonObject();
        o.addProperty("amount", s.amount);
        o.addProperty("id", id);
        return o;
    }

    static JsonObject water(int amount) {
        JsonObject o = new JsonObject();
        o.addProperty("amount", amount);
        o.addProperty("id", "minecraft:water");
        return o;
    }

    static String itemId(ItemStack s) {
        JsonElement r = RecipeBridge.resultJson(s);
        return r.getAsJsonObject().get("id").getAsString();
    }

    /** Recipe JSON of a legacy grid: the crafting_shaped recipe without its type, as Forestry nests it. */
    static JsonObject gridJson(IDescriptiveRecipe grid) {
        if (grid == null) throw new IllegalArgumentException("no crafting grid");
        JsonObject o = RecipeBridge.shapedJson(grid.getRecipeOutput(), grid.getIngredients());
        if (o == null) throw new IllegalArgumentException("grid did not translate");
        o.remove("type");
        if (!o.has("category")) o.addProperty("category", "misc");
        return o;
    }

    static JsonObject carpenter(ICarpenterRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:carpenter");
        ItemStack box = r.getBox();
        if (box == null) o.add("box", new JsonArray());
        else o.add("box", RecipeBridge.ingredientJson(box));
        JsonObject liquid = fluidJson(r.getFluidResource());
        if (liquid != null) o.add("liquid", liquid);
        o.add("recipe", gridJson(r.getCraftingGridRecipe()));
        o.addProperty("time", Math.max(1, r.getPackagingTime()));
        return o;
    }

    /** A product with a chance as Forestry CE reads it (centrifuge, bees): the item, its count, and as "tag" its kind and data. */
    public static JsonObject productJson(ItemStack s, float chance) {
        JsonObject whole = RecipeBridge.resultJson(s).getAsJsonObject();
        JsonObject p = new JsonObject();
        p.add("item", whole.get("id"));
        if (whole.has("components")) p.add("tag", whole.get("components"));
        int count = ItemStack.mcc$get$stackSize(s);
        if (count > 1) p.addProperty("count", count);
        p.addProperty("chance", chance);
        return p;
    }

    static JsonObject centrifuge(ICentrifugeRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:centrifuge");
        o.add("input", RecipeBridge.ingredientJson(r.getInput()));
        JsonArray products = new JsonArray();
        for (Object e0 : r.getAllProducts().entrySet()) {
            Map.Entry e = (Map.Entry) e0;
            ItemStack s = (ItemStack) e.getKey();
            products.add(productJson(s, Math.min(1f, ((Number) e.getValue()).floatValue())));
        }
        o.add("products", products);
        o.addProperty("time", Math.max(1, r.getProcessingTime()));
        return o;
    }

    static JsonObject squeezer(ISqueezerRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:squeezer");
        o.addProperty("chance", r.getRemnantsChance());
        JsonObject out = new JsonObject();
        JsonObject fluid = fluidJson(r.getFluidOutput());
        if (fluid == null) throw new IllegalArgumentException("no fluid output");
        out.add("stack", fluid);
        o.add("output", out);
        ItemStack rem = r.getRemnants();
        if (rem != null && rem.getItem() != null) o.add("remnant", RecipeBridge.resultJson(rem));
        JsonArray res = new JsonArray();
        for (ItemStack s : r.getResources()) {
            if (s == null) continue;
            // one ingredient per item: Forestry 1.21 takes a stack of several as several ingredients
            for (int i = 0; i < Math.max(1, ItemStack.mcc$get$stackSize(s)); i++) res.add(RecipeBridge.ingredientJson(s));
        }
        if (res.isEmpty()) throw new IllegalArgumentException("no resources");
        o.add("resources", res);
        o.addProperty("time", Math.max(1, r.getProcessingTime()));
        return o;
    }

    static JsonObject container(ContainerRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:squeezer_container");
        o.add("container", RecipeBridge.resultJson(r.container()));
        if (r.remnant() != null && r.remnant().getItem() != null) o.add("remnants", RecipeBridge.resultJson(r.remnant()));
        o.addProperty("remnantsChance", r.chance());
        o.addProperty("time", Math.max(1, r.time()));
        return o;
    }

    static JsonObject fermenter(IFermenterRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:fermenter");
        o.addProperty("fermentationValue", r.getFermentationValue());
        JsonObject liquid = fluidJson(r.getFluidResource());
        o.add("fluidResource", liquid != null ? liquid : water(1000));
        o.addProperty("modifier", r.getModifier());
        String out = fluidId(r.getOutput());
        if (out == null) throw new IllegalArgumentException("no output fluid");
        o.addProperty("output", out);
        o.add("resource", RecipeBridge.ingredientJson(r.getResource()));
        return o;
    }

    static JsonObject moistener(IMoistenerRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:moistener");
        o.add("product", RecipeBridge.resultJson(r.getProduct()));
        o.add("resource", RecipeBridge.ingredientJson(r.getResource()));
        o.addProperty("time", Math.max(1, r.getTimePerItem()));
        return o;
    }

    static JsonObject still(IStillRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:still");
        JsonObject in = fluidJson(r.getInput());
        JsonObject out = fluidJson(r.getOutput());
        if (in == null || out == null) throw new IllegalArgumentException("missing fluid");
        o.add("input", in);
        o.add("output", out);
        o.addProperty("time", Math.max(1, r.getCyclesPerUnit()));
        return o;
    }

    static JsonObject fabricator(IFabricatorRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:fabricator");
        JsonObject molten = fluidJson(r.getLiquid());
        if (molten == null) throw new IllegalArgumentException("no molten fluid");
        o.add("molten", molten);
        Grid g = r instanceof FabricatorRecipe f ? f.grid() : new Grid(r.getRecipeOutput(), r.getIngredients());
        o.add("recipe", gridJson(g));
        if (r.getPlan() != null && r.getPlan().getItem() != null) o.add("plan", RecipeBridge.ingredientJson(r.getPlan()));
        return o;
    }

    static JsonObject smelting(IFabricatorSmeltingRecipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "forestry:fabricator_smelting");
        o.addProperty("melting", r.getMeltingPoint());
        JsonObject p = fluidJson(r.getProduct());
        if (p == null) throw new IllegalArgumentException("no product fluid");
        o.add("product", p);
        o.add("resource", RecipeBridge.ingredientJson(r.getResource()));
        return o;
    }

    static JsonObject toJson(String machine, IForestryRecipe r) {
        return switch (machine) {
            case "carpenter" -> carpenter((ICarpenterRecipe) r);
            case "centrifuge" -> centrifuge((ICentrifugeRecipe) r);
            case "squeezer" -> squeezer((ISqueezerRecipe) r);
            case "squeezer_container" -> container((ContainerRecipe) r);
            case "fermenter" -> fermenter((IFermenterRecipe) r);
            case "moistener" -> moistener((IMoistenerRecipe) r);
            case "still" -> still((IStillRecipe) r);
            case "fabricator" -> fabricator((IFabricatorRecipe) r);
            case "fabricator_smelting" -> smelting((IFabricatorSmeltingRecipe) r);
            default -> throw new IllegalArgumentException("unknown machine " + machine);
        };
    }

    private static Supplier<byte[]> bytes(JsonElement json) {
        byte[] b = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        return () -> b;
    }

    /** The recipe pack part: one recipe per legacy machine recipe. */
    public static final GeneratedPack.Contributor RECIPE_DATA = (type, out) -> {
        if (type != PackType.SERVER_DATA || !ForestryBridge.active()) return;
        int written = 0;
        int failed = 0;
        Map<String, List<IForestryRecipe>> snapshot;
        synchronized (ForestryRecipes.class) {
            snapshot = new LinkedHashMap<>();
            for (var e : RECIPES.entrySet()) snapshot.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        for (var e : snapshot.entrySet()) {
            int n = 0;
            for (IForestryRecipe r : e.getValue()) {
                try {
                    JsonObject json = toJson(e.getKey(), r);
                    String path = "legacy_forestry/" + e.getKey() + "/" + n++;
                    // Forestry CE's recipe codecs read their own id from the file (as its data generator writes it)
                    json.addProperty("id", "legacyconnector:" + path);
                    out.put("data/legacyconnector/recipe/" + path + ".json", bytes(json));
                    written++;
                } catch (RuntimeException ex) {
                    failed++;
                    if (failed <= 20) AlleleRegistry.LOG.warn("Legacy Forestry {} recipe not translated: {}", e.getKey(), ex.toString());
                }
            }
        }
        if (written + failed > 0) AlleleRegistry.LOG.info("Legacy Forestry machine recipes: {} translated, {} skipped", written, failed);
    };

    // ---- fuels ----

    private static JsonObject values(Map<String, Supplier<byte[]>> out, Map<String, JsonObject> maps, String path) {
        return maps.computeIfAbsent(path, k -> new JsonObject());
    }

    /** FuelManager's maps as Forestry 1.21 fuel data maps (they merge with Forestry's own). */
    public static final GeneratedPack.Contributor FUEL_DATA = (type, out) -> {
        if (type != PackType.SERVER_DATA || !ForestryBridge.active()) return;
        Map<String, JsonObject> maps = new LinkedHashMap<>();
        int n = 0;
        for (FermenterFuel f : new ArrayList<>(FuelManager.fermenterFuel.values())) {
            try {
                JsonObject v = new JsonObject();
                v.addProperty("burn_duration", f.burnDuration);
                v.addProperty("ferment_per_cycle", f.fermentPerCycle);
                values(out, maps, "item/fermenter_fuels").add(itemId(f.item), v);
                n++;
            } catch (RuntimeException ignored) {
                // untranslated item
            }
        }
        for (MoistenerFuel f : new ArrayList<>(FuelManager.moistenerResource.values())) {
            try {
                JsonObject v = new JsonObject();
                v.addProperty("moistener_value", f.moistenerValue);
                v.add("product", RecipeBridge.resultJson(f.product));
                v.addProperty("stage", f.stage);
                values(out, maps, "item/moistener_fuels").add(itemId(f.item), v);
                n++;
            } catch (RuntimeException ignored) {
                // untranslated item
            }
        }
        for (RainSubstrate f : new ArrayList<>(FuelManager.rainSubstrate.values())) {
            try {
                JsonObject v = new JsonObject();
                v.addProperty("duration", f.duration);
                v.addProperty("reverse", f.weather == RainSubstrate.WeatherState.CLEAR);
                v.addProperty("speed", f.speed);
                values(out, maps, "item/rainmaker_fuels").add(itemId(f.item), v);
                n++;
            } catch (RuntimeException ignored) {
                // untranslated item
            }
        }
        for (EngineCopperFuel f : new ArrayList<>(FuelManager.copperEngineFuel.values())) {
            try {
                JsonObject v = new JsonObject();
                v.addProperty("burn_duration", f.burnDuration);
                v.addProperty("power_per_cycle", f.powerPerCycle);
                values(out, maps, "item/peat_fuels").add(itemId(f.fuel), v);
                n++;
            } catch (RuntimeException ignored) {
                // untranslated item
            }
        }
        for (EngineBronzeFuel f : new ArrayList<>(FuelManager.bronzeEngineFuel.values())) {
            String id = fluidId(f.liquid);
            if (id == null) continue;
            JsonObject v = new JsonObject();
            v.addProperty("burn_duration", f.burnDuration);
            v.addProperty("dissipation_multiplier", f.dissipationMultiplier);
            v.addProperty("power_per_cycle", f.powerPerCycle);
            values(out, maps, "fluid/biogas_fuels").add(id, v);
            n++;
        }
        for (var e : maps.entrySet()) {
            JsonObject file = new JsonObject();
            file.add("values", e.getValue());
            out.put("data/forestry/data_maps/" + e.getKey() + ".json", bytes(file));
        }
        if (n > 0) AlleleRegistry.LOG.info("Legacy Forestry fuels: {} entries as Forestry data maps", n);
        if (!FuelManager.generatorFuel.isEmpty() && !org.kylebeep.legacyconnector.compat.forestry.machines.ForestryMachines.hasGenerator()) {
            AlleleRegistry.LOG.info("Legacy Forestry bio generator fuels ({}) are for a machine that is only there with IndustrialCraft 2", FuelManager.generatorFuel.size());
        }
    };
}
