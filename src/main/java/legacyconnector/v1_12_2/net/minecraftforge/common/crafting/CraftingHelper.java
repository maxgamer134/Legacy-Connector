package legacyconnector.v1_12_2.net.minecraftforge.common.crafting;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import org.kylebeep.legacyconnector.util.Declared;

public class CraftingHelper {
    public static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** A parsed shaped-recipe description. */
    public static class ShapedPrimer {
        public int width;
        public int height;
        public boolean mirrored = true;
        public NonNullList<Ingredient> input = NonNullList.create();
    }

    /** Null for what is no ingredient, which mods ask about. */
    public static Ingredient getIngredient(Object obj) {
        if (obj instanceof com.google.gson.JsonElement) throw new IllegalArgumentException("JsonObjects must use getIngredient(JsonObject, JsonContext)");
        boolean known = obj instanceof Ingredient || obj instanceof ItemStack || obj instanceof Item || obj instanceof Block || obj instanceof String || obj instanceof List<?>;
        return known ? mcc$ingredient(obj) : null;
    }

    /** For the recipe classes: what is no ingredient (an item that is missing here) is an empty one, where Forge stopped the start. */
    public static Ingredient mcc$ingredient(Object obj) {
        if (obj instanceof Ingredient i) return i;
        if (obj instanceof ItemStack given) {
            ItemStack s = org.kylebeep.legacyconnector.v1_10_2.bridge.ZeroSizeStacks1102.ingredient(given);
            return Ingredient.fromStacks(s.copy());
        }
        if (obj instanceof Item item) return Ingredient.fromItem(item);
        if (obj instanceof Block block) return Ingredient.fromBlock(block);
        if (obj instanceof String ore) return new OreIngredient(ore);
        if (obj instanceof List<?> list) {
            ItemStack[] stacks = list.stream().filter(e -> e instanceof ItemStack)
                    .map(e -> org.kylebeep.legacyconnector.v1_10_2.bridge.ZeroSizeStacks1102.ingredient((ItemStack) e)).toArray(ItemStack[]::new);
            return Ingredient.fromStacks(stacks);
        }
        if (obj instanceof com.google.gson.JsonElement) throw new IllegalArgumentException("JsonObjects must use getIngredient(JsonObject, JsonContext)");
        return obj == null ? Ingredient.EMPTY : null; // nothing: an item this game does not have; anything else is no ingredient, as in Forge
    }

    public static ShapedPrimer parseShaped(Object... recipe) {
        ShapedPrimer primer = new ShapedPrimer();
        int i = 0;
        if (recipe.length > 0 && recipe[0] instanceof Boolean b) {
            primer.mirrored = b;
            // Forge also accepts the complete shape and key array as the Boolean's next argument.
            // Keep the flag from the outer varargs and parse that inner array from its first element.
            // String[] can also be the usual rows argument followed by mappings in the outer array.
            if (recipe.length > 1 && recipe[1] instanceof Object[] nested
                    && !(recipe[1] instanceof String[] && recipe.length > 2)) recipe = nested;
            else i = 1;
        }
        java.util.ArrayList<String> rows = new java.util.ArrayList<>();
        if (i < recipe.length && recipe[i] instanceof String[] arr) {
            for (String row : arr) rows.add(row);
            i++;
        } else {
            while (i < recipe.length && recipe[i] instanceof String row) {
                rows.add(row);
                i++;
            }
        }
        Map<Character, Ingredient> key = new HashMap<>();
        key.put(' ', Ingredient.EMPTY);
        for (; i + 1 < recipe.length; i += 2) {
            if (recipe[i] instanceof Character c) key.put(c, mcc$ingredient(recipe[i + 1]));
        }
        primer.height = rows.size();
        primer.width = rows.isEmpty() ? 0 : rows.get(0).length();
        for (String row : rows) {
            for (int x = 0; x < primer.width; x++) {
                Ingredient ing = x < row.length() ? key.get(row.charAt(x)) : null;
                primer.input.add(ing == null ? Ingredient.EMPTY : ing);
            }
        }
        return primer;
    }

    // ------------------------------------------------------------------ JSON recipes

    /** The item and its {@code "data"}, one of it: Forge reads the {@code "count"} in {@link #getItemStack} only. Data 32767 stays the wildcard. */
    public static ItemStack getItemStackBasic(com.google.gson.JsonObject json, JsonContext context) {
        return mcc$stack(json, context, 1);
    }

    private static ItemStack mcc$stack(com.google.gson.JsonObject json, JsonContext context, int count) {
        String itemName = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "item");
        // Forge resolves names relative to the owning recipe's mod; an unknown one is an error, not an empty result.
        if (context != null) itemName = context.appendModId(itemName);
        Item item = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS
                .getValue(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(itemName));
        int data = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(json, "data", 0);
        if (item == null) {
            // an add-on's name for another version's mod's item (its mod's 1.12.2 name)
            ItemStack foreign = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.foreign(itemName, data, count);
            if (foreign != null) return foreign;
            throw new com.google.gson.JsonSyntaxException("Unknown item '" + itemName + "'");
        }
        if (!json.has("data") && item.getHasSubtypes() && !mcc$subtypesOfOurs(item)) throw new com.google.gson.JsonParseException("Missing data for item '" + itemName + "'");
        return new ItemStack(item, count, data);
    }

    /** Whether the item has subtypes only here: Forge's universal bucket, and the view of another version's mod item, whose 1.12.2 recipe names no data. */
    private static boolean mcc$subtypesOfOurs(Item item) {
        return item instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket || item.mcc$vanillaModern != null && item.mcc$vanilla == null;
    }

    /**
     * Forge 1.12's {@code getItemStack}: the basic stack plus its {@code "nbt"} entry, an object or a string holding the NBT as text (LucraftCore
     * extractor recipes name an injection that way: without the tag every injection came out empty).
     */
    public static ItemStack getItemStack(com.google.gson.JsonObject json, JsonContext context) {
        ItemStack stack = mcc$stack(json, context, legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(json, "count", 1));
        if (json.has("nbt")) {
            try {
                com.google.gson.JsonElement element = json.get("nbt");
                var nbt = legacyconnector.v1_12_2.net.minecraft.nbt.JsonToNBT.getTagFromJson(element.isJsonObject() ? element.toString() : element.getAsString());
                var existing = stack.getTagCompound();
                if (existing != null) existing.merge(nbt);
                else stack.setTagCompound(nbt);
            } catch (legacyconnector.v1_12_2.net.minecraft.nbt.NBTException e) {
                throw new com.google.gson.JsonSyntaxException("Invalid NBT Entry: " + e);
            }
        }
        return stack;
    }

    public static Ingredient getIngredient(com.google.gson.JsonElement json, JsonContext context) {
        if (json == null || json.isJsonNull()) throw new com.google.gson.JsonSyntaxException("Json cannot be null");
        if (json.isJsonArray()) {
            // the plain ones become one, after the others: an ore name, a stack with NBT or a mod's own kind keeps its way of matching
            java.util.ArrayList<Ingredient> parts = new java.util.ArrayList<>();
            java.util.ArrayList<ItemStack> plain = new java.util.ArrayList<>();
            for (com.google.gson.JsonElement e : json.getAsJsonArray()) {
                Ingredient part = getIngredient(e, context);
                if (part.getClass() == Ingredient.class) plain.addAll(java.util.Arrays.asList(part.mcc$listedStacks()));
                else parts.add(part);
            }
            if (!plain.isEmpty()) parts.add(Ingredient.fromStacks(plain.toArray(new ItemStack[0])));
            if (parts.isEmpty()) throw new com.google.gson.JsonSyntaxException("Item array cannot be empty, at least one item must be defined");
            return parts.size() == 1 ? parts.get(0) : new CompoundIngredient(parts);
        }
        if (!json.isJsonObject()) throw new com.google.gson.JsonSyntaxException("Expected ingredient to be a object or array of objects");
        com.google.gson.JsonObject obj = json.getAsJsonObject();
        if (context != null && obj.has("item") && obj.get("item").isJsonPrimitive() && obj.get("item").getAsString().startsWith("#")) {
            // a constant of the mod's _constants.json
            Ingredient constant = context.getConstant(obj.get("item").getAsString().substring(1));
            if (constant == null) throw new com.google.gson.JsonSyntaxException("Ingredient referenced invalid constant: " + obj.get("item").getAsString());
            return constant;
        }
        String type = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(obj, "type", "minecraft:item");
        if (type.equals("forge:ore_dict") && obj.has("ore")) return new OreIngredient(obj.get("ore").getAsString());
        // Forge's own "minecraft:item_nbt": the item with its "nbt" entry, matched with the tag (a filled bucket of one fluid, an injection of one power)
        if (type.equals("minecraft:item_nbt") && obj.has("item")) return new IngredientNBT(getItemStack(obj, context));
        if (!type.equals("minecraft:item") && !type.equals("forge:ore_dict")) {
            // a registered ingredient factory, or the mod's own from _factories.json
            IIngredientFactory factory = ingredients.get(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(type));
            if (factory == null && customFactory(context, type, "ingredients") instanceof IIngredientFactory f) factory = f;
            if (factory != null) return factory.parse(context, obj);
        }
        if (obj.has("item")) {
            ItemStack stack = getItemStackBasic(obj, context);
            int data = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getInt(obj, "data", 0);
            if (data == 32767) return Ingredient.fromItem(stack.getItem());
            return Ingredient.fromStacks(stack);
        }
        return Ingredient.EMPTY;
    }

    /** A recipe from its JSON (shaped and shapeless, plain and ore dictionary); other recipe types need their mod's own factory. */
    public static legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe getRecipe(com.google.gson.JsonObject json, JsonContext context) {
        String type = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "type");
        var builtin = builtinRecipe(type, json, context);
        if (builtin != null) return builtin;
        if (customFactory(context, type, "recipes") instanceof IRecipeFactory f) return f.parse(context, json);
        IRecipeFactory registered = recipes.get(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(type.indexOf(':') < 0 ? context.getModId() + ":" + type : type));
        return registered == null ? null : registered.parse(context, json);
    }

    /** A recipe of the types Forge itself reads, or null for another type. */
    private static legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe builtinRecipe(String type, com.google.gson.JsonObject json, JsonContext context) {
        String group = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "group", "");
        legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation groupId = group.isEmpty() ? null : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(group);
        if (type.endsWith("crafting_shaped") || type.equals("forge:ore_shaped")) {
            Map<Character, Ingredient> key = new HashMap<>();
            for (var e : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "key").entrySet()) {
                key.put(e.getKey().charAt(0), getIngredient(e.getValue(), context));
            }
            key.put(' ', Ingredient.EMPTY);
            com.google.gson.JsonArray pattern = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, "pattern");
            ShapedPrimer primer = new ShapedPrimer();
            primer.height = pattern.size();
            primer.width = primer.height == 0 ? 0 : pattern.get(0).getAsString().length();
            for (com.google.gson.JsonElement row : pattern) {
                String r = row.getAsString();
                for (int x = 0; x < primer.width; x++) {
                    Ingredient ing = x < r.length() ? key.get(r.charAt(x)) : null;
                    primer.input.add(ing == null ? Ingredient.EMPTY : ing);
                }
            }
            primer.mirrored = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getBoolean(json, "mirrored", true);
            ItemStack result = getItemStack(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "result"), context);
            // the game's type makes the game's class (always mirrored), Forge's makes Forge's: mods go by the class
            if (!type.equals("forge:ore_shaped")) return new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes(group, primer.width, primer.height, primer.input, result);
            return new legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe(groupId, result, primer);
        }
        if (type.endsWith("crafting_shapeless") || type.equals("forge:ore_shapeless")) {
            NonNullList<Ingredient> ings = NonNullList.create();
            for (com.google.gson.JsonElement e : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, "ingredients")) ings.add(getIngredient(e, context));
            ItemStack result = getItemStack(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "result"), context);
            if (!type.equals("forge:ore_shapeless")) return new legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes(group, result, ings);
            return new legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe(groupId, ings, result);
        }
        return null;
    }

    /** The factory a mod's assets/&lt;mod&gt;/recipes/_factories.json names for a recipe or ingredient type. */
    private static Object customFactory(JsonContext context, String type, String kind) {
        try {
            int colon = type.indexOf(':');
            String modId = colon >= 0 ? type.substring(0, colon) : context.getModId();
            String name = colon >= 0 ? type.substring(colon + 1) : type;
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            // the translated jar stages recipe JSON under legacyconnector_legacy/ (the loader's resource converter); read through the mod's container
            try (var in = org.kylebeep.legacyconnector.v1_12_2.bridge.JsonRecipes1122.open(modId, "_factories.json", loader)) {
                if (in == null) return null;
                var mod = org.kylebeep.legacyconnector.core.LegacyMods.find(modId);
                if (mod != null && mod.mainClass != null) loader = mod.mainClass.getClassLoader();
                com.google.gson.JsonObject root = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                if (!root.has(kind) || !root.getAsJsonObject(kind).has(name)) return null;
                String className = root.getAsJsonObject(kind).get(name).getAsString();
                return Declared.constructor(Class.forName(className, true, loader)).newInstance();
            }
        } catch (java.io.IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static boolean findFiles(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mod, String base,
            java.util.function.Function<java.nio.file.Path, Boolean> preprocessor,
            java.util.function.BiFunction<java.nio.file.Path, java.nio.file.Path, Boolean> processor) {
        return findFiles(mod, base, preprocessor, processor, false, false);
    }

    public static boolean findFiles(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mod, String base,
            java.util.function.Function<java.nio.file.Path, Boolean> preprocessor,
            java.util.function.BiFunction<java.nio.file.Path, java.nio.file.Path, Boolean> processor, boolean defaultUnfoundRoot) {
        return findFiles(mod, base, preprocessor, processor, defaultUnfoundRoot, false);
    }

    /**
     * Visits what is under {@code base} (for example "assets/mod/recipes") in the mod's own file, folders included: the preprocessor gets the root, the
     * processor the root and each path. {@code defaultUnfoundRoot} when the file has no such folder; a callback that says no, or nothing, ends the
     * visit with a no (the processor's only at the end with {@code visitAllFiles}). Without a mod: in every jar.
     */
    public static boolean findFiles(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mod, String base,
            java.util.function.Function<java.nio.file.Path, Boolean> preprocessor,
            java.util.function.BiFunction<java.nio.file.Path, java.nio.file.Path, Boolean> processor, boolean defaultUnfoundRoot, boolean visitAllFiles) {
        if (mod != null && "minecraft".equals(mod.getModId())) return true;
        try {
            java.util.List<java.nio.file.Path> roots = new java.util.ArrayList<>();
            var owner = mod == null ? null : org.kylebeep.legacyconnector.core.LegacyMods.find(mod.getModId());
            if (owner != null && owner.container != null) {
                String path = org.kylebeep.legacyconnector.core.Ids.normalizePath(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownPath(base));
                String[] parts = java.util.Arrays.stream(path.split("/")).filter(p -> !p.isEmpty()).toArray(String[]::new);
                roots.add(owner.container.getModInfo().getOwningFile().getFile().findResource(parts));
            } else {
                var urls = Thread.currentThread().getContextClassLoader().getResources(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownPath(base));
                while (urls.hasMoreElements()) roots.add(folderOf(urls.nextElement()));
            }
            roots.removeIf(root -> root == null || !java.nio.file.Files.exists(root));
            if (roots.isEmpty()) return defaultUnfoundRoot;
            boolean success = true;
            for (java.nio.file.Path root : roots) {
                // Forge's paths begin at the jar's root ("/assets/..."): Patchouli cuts its books' folders out of the text
                java.nio.file.Path from = root.toAbsolutePath();
                if (preprocessor != null && !Boolean.TRUE.equals(preprocessor.apply(from))) return false;
                if (processor == null) continue;
                try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(root)) {
                    for (java.nio.file.Path file : (Iterable<java.nio.file.Path>) walk::iterator) {
                        if (Boolean.TRUE.equals(processor.apply(from, file.toAbsolutePath()))) continue;
                        if (!visitAllFiles) return false;
                        success = false;
                    }
                }
            }
            return success;
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").error("Error iterating the files of {} under {}", mod == null ? null : mod.getModId(), base, e);
            return false;
        }
    }

    /** The path of a folder on the class path, or null when it cannot be opened. */
    private static java.nio.file.Path folderOf(java.net.URL url) {
        try {
            java.net.URI uri = url.toURI();
            if (!"jar".equals(uri.getScheme())) return java.nio.file.Paths.get(uri);
            java.nio.file.FileSystem fs;
            try {
                fs = java.nio.file.FileSystems.getFileSystem(uri);
            } catch (java.nio.file.FileSystemNotFoundException e) {
                fs = java.nio.file.FileSystems.newFileSystem(uri, java.util.Map.of());
            }
            return fs.getPath(uri.getSchemeSpecificPart().substring(uri.getSchemeSpecificPart().indexOf("!/") + 1));
        } catch (java.net.URISyntaxException | java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** Forge's names and key type: SuperMartijn642's core lib adds its conditions to {@code conditions} by reflection. */
    private static java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, IConditionFactory> conditions = new java.util.concurrent.ConcurrentHashMap<>();
    private static java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, IIngredientFactory> ingredients = new java.util.concurrent.ConcurrentHashMap<>();
    private static java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, IRecipeFactory> recipes = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        // Forge's own factories: a mod's factory takes the vanilla one from this map and wraps its recipe (as a ShapedRecipes)
        recipes.put(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "crafting_shaped"), (context, json) -> builtinRecipe("minecraft:crafting_shaped", json, context));
        recipes.put(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "crafting_shapeless"), (context, json) -> builtinRecipe("minecraft:crafting_shapeless", json, context));
        recipes.put(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("forge", "ore_shaped"), (context, json) -> builtinRecipe("forge:ore_shaped", json, context));
        recipes.put(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("forge", "ore_shapeless"), (context, json) -> builtinRecipe("forge:ore_shapeless", json, context));
    }

    public static final FactoryLoader<IIngredientFactory> INGREDIENTS = new FactoryLoader<>("ingredients", IIngredientFactory.class, CraftingHelper::register);
    public static final FactoryLoader<IRecipeFactory> RECIPES = new FactoryLoader<>("recipes", IRecipeFactory.class, CraftingHelper::register);
    public static final FactoryLoader<IConditionFactory> CONDITIONS = new FactoryLoader<>("conditions", IConditionFactory.class, CraftingHelper::register);

    /** One of the lists of a {@code _factories.json}: its name there, what its classes are, and where they go. */
    public static final class FactoryLoader<T> {
        final String name;
        final Class<T> type;
        final java.util.function.BiConsumer<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, T> consumer;

        FactoryLoader(String name, Class<T> type, java.util.function.BiConsumer<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, T> consumer) {
            this.name = name;
            this.type = type;
            this.consumer = consumer;
        }
    }

    /** Mods with add-ons in files of their own call it by reflection. */
    private static void loadFactories(com.google.gson.JsonObject json, JsonContext context, FactoryLoader<?>... loaders) {
        for (FactoryLoader<?> loader : loaders) loadFactory(json, context, loader);
    }

    private static <T> void loadFactory(com.google.gson.JsonObject json, JsonContext context, FactoryLoader<T> loader) {
        if (!json.has(loader.name)) return;
        for (var entry : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, loader.name).entrySet()) {
            var key = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(context.getModId(), entry.getKey());
            String className = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(entry.getValue(), loader.name + "[" + entry.getValue() + "]");
            loader.consumer.accept(key, getClassInstance(className, loader.type, context.getModId()));
        }
    }

    private static <T> T getClassInstance(String className, Class<T> expected, String modId) {
        try {
            var mod = org.kylebeep.legacyconnector.core.LegacyMods.find(modId);
            ClassLoader loader = mod != null && mod.mainClass != null ? mod.mainClass.getClassLoader() : Thread.currentThread().getContextClassLoader();
            Class<?> type = Class.forName(className, true, loader);
            if (!expected.isAssignableFrom(type)) throw new com.google.gson.JsonSyntaxException("Class '" + className + "' is not an " + expected.getSimpleName());
            return expected.cast(Declared.constructor(type).newInstance());
        } catch (ClassNotFoundException e) {
            throw new com.google.gson.JsonSyntaxException("Could not find " + expected.getSimpleName() + ": " + className, e);
        } catch (ReflectiveOperationException e) {
            throw new com.google.gson.JsonSyntaxException("Could not instantiate " + expected.getSimpleName() + ": " + className, e);
        }
    }

    public static void register(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key, IConditionFactory factory) {
        if (key != null && factory != null) conditions.put(key, factory);
    }

    public static void register(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key, IIngredientFactory factory) {
        if (key != null && factory != null) ingredients.put(key, factory);
    }

    public static void register(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key, IRecipeFactory factory) {
        if (key != null && factory != null) recipes.put(key, factory);
    }

    /** True when every condition of a recipe's {@code conditions} array holds (Forge's built-in ones and the registered factories). */
    /** Whether the conditions of the member pass; without the member they do. */
    public static boolean processConditions(com.google.gson.JsonObject json, String memberName, JsonContext context) {
        return !json.has(memberName) || processConditions(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, memberName), context);
    }

    public static boolean processConditions(com.google.gson.JsonArray conditions, JsonContext context) {
        for (int x = 0; x < conditions.size(); x++) {
            if (!conditions.get(x).isJsonObject()) throw new com.google.gson.JsonSyntaxException("Conditions must be an array of JsonObjects");
            if (!getCondition(conditions.get(x).getAsJsonObject(), context).getAsBoolean()) return false;
        }
        return true;
    }

    /** Forge's own condition types, asked before the registered factories; null for any other type. */
    private static java.util.function.BooleanSupplier mcc$builtin(String type, com.google.gson.JsonObject json, JsonContext context) {
        switch (type) {
            case "forge:mod_loaded":
                String modid = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "modid");
                return () -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.isModLoaded(modid);
            case "minecraft:item_exists": // Forge 1.12 registered the check under both names
            case "forge:item_exists":
                String item = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "item");
                return () -> Item.REGISTRY.containsKey(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(item));
            case "forge:not":
                java.util.function.BooleanSupplier child = getCondition(legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonObject(json, "value"), context);
                return () -> !child.getAsBoolean();
            case "forge:or": {
                java.util.List<java.util.function.BooleanSupplier> children = new java.util.ArrayList<>();
                for (com.google.gson.JsonElement e : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, "values")) children.add(getCondition(e.getAsJsonObject(), context));
                return () -> children.stream().anyMatch(java.util.function.BooleanSupplier::getAsBoolean);
            }
            case "forge:and": {
                java.util.List<java.util.function.BooleanSupplier> children = new java.util.ArrayList<>();
                for (com.google.gson.JsonElement e : legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getJsonArray(json, "values")) children.add(getCondition(e.getAsJsonObject(), context));
                return () -> children.stream().allMatch(java.util.function.BooleanSupplier::getAsBoolean);
            }
            case "forge:false":
                return () -> false;
            default:
                return null;
        }
    }

    /**
     * Forge's {@code init}: it registered Forge's own factories through {@link #register}, where mods' injections saw each of them. Here only the
     * conditions are; Forge's recipe and ingredient types are answered by the reader itself. Forge also emptied the three maps; the layer keeps them,
     * so what a mod registered before this stays.
     */
    public static void init() {
        for (String name : new String[] {"forge:mod_loaded", "minecraft:item_exists", "forge:not", "forge:or", "forge:and", "forge:false"}) {
            var key = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name);
            if (!conditions.containsKey(key)) register(key, (IConditionFactory) (context, json) -> mcc$builtin(name, json, context));
        }
    }

    private static boolean mcc$recipeFilesRead;

    /**
     * Forge's {@code loadRecipes}: the factories, then every mod's recipe files. It runs once: the layer cannot revert the recipe registry
     * ({@code revertFrozenRegistries}), so a later call does nothing rather than register every recipe a second time.
     */
    public static void loadRecipes(boolean revertFrozenRegistries) {
        if (mcc$recipeFilesRead) return;
        init();
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().setActiveModContainer(null);
        mcc$readRecipeFiles();
    }

    /** The reading alone, once; the platform's fallback when a mod's injection into {@link #loadRecipes} failed before it. */
    public static void mcc$readRecipeFiles() {
        if (mcc$recipeFilesRead) return;
        mcc$recipeFilesRead = true;
        org.kylebeep.legacyconnector.v1_12_2.bridge.JsonRecipes1122.load();
    }

    public static java.util.function.BooleanSupplier getCondition(com.google.gson.JsonObject json, JsonContext context) {
        String type = legacyconnector.v1_12_2.net.minecraft.util.JsonUtils.getString(json, "type");
        if (type.indexOf(':') < 0 && context != null && context.getModId() != null) type = context.getModId() + ":" + type;
        java.util.function.BooleanSupplier builtin = mcc$builtin(type, json, context);
        if (builtin != null) return builtin;
        IConditionFactory factory = conditions.get(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(type));
        if (factory == null && customFactory(context, type, "conditions") instanceof IConditionFactory f) factory = f;
        if (factory == null) throw new com.google.gson.JsonSyntaxException("Unknown condition type: " + type);
        return factory.parse(context, json);
    }
}
