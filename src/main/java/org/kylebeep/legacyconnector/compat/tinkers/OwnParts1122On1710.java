package org.kylebeep.legacyconnector.compat.tinkers;

import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: tool parts only a 1.12.2 add-on has (a kind 1.7.10 does not know). The part itself is the add-on's
 * own item. What 1.7.10's stations need to make it is added the way a 1.7.10 add-on would: a pattern for the Stencil Table and Part Builder and a cast
 * for the smeltery, at the add-on's cost. A material makes the part in the Part Builder or by casting under the rule 1.7.10 has for its own tool rod;
 * materials that only an add-on's part uses follow the 1.12.2 material's own flags.
 */
public final class OwnParts1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    /** The metadata of a tool rod's pattern and cast. */
    private static final int ROD = 1;
    /** Units of 1.12.2 (millibuckets) in one of 1.7.10's part builder (half an ingot). */
    private static final int UNIT = 72;

    /** An add-on's part with its 1.7.10 pattern and cast. */
    record Own(Object part, String id, int cost, boolean crafted, boolean cast, Item pattern, Item mold) {}

    private static final Map<Item, Own> ITEMS = new IdentityHashMap<>();
    private static final List<Own> OWN = new ArrayList<>();
    /** Ids of materials 1.7.10 has no tool material for: only an add-on's own parts are made of them. */
    private static final Set<Integer> PART_ONLY = ConcurrentHashMap.newKeySet();
    private static Method canUse, withMaterial;

    private OwnParts1122On1710() {}

    /** While items can still be registered: a pattern and a cast for each part of an add-on's tool that 1.7.10 has no part for. */
    static void register(ClassLoader loader) throws ReflectiveOperationException {
        Tools1122On1710.find(loader);
        if (Tools1122On1710.tools().isEmpty() || !OWN.isEmpty()) return;
        Set<Object> standard = Tools1122On1710.standardParts(loader);
        Class<?> toolPart = Class.forName(API + "library.tools.IToolPart", true, loader);
        Method possible = Class.forName(API + "library.tinkering.PartMaterialType", true, loader).getMethod("getPossibleParts");
        Map<String, Object> found = new TreeMap<>();
        for (Tools1122On1710.Tool tool : Tools1122On1710.tools()) {
            for (Object component : tool.components()) {
                for (Object part : (Collection<?>) possible.invoke(component))
                    if (!standard.contains(part)) found.put(String.valueOf(Tools1122On1710.name(part)), part);
            }
        }
        Class<?> pattern = Class.forName("tconstruct.tools.items.Pattern", true, loader);
        Map<String, String> hooks = Map.of("getPatternCost", "cost", "getPatternOutput", "output", "getSubItems", "list", "getItemStackDisplayName", "name");
        for (var e : found.entrySet()) {
            Object part = e.getValue();
            if (!e.getKey().contains(":")) {
                LOG.warn("A 1.12.2 tool needs a {} part, which Tinkers 1.7.10 has no part for and the add-on no item", part.getClass().getSimpleName());
                continue;
            }
            String id = e.getKey().replaceAll("[^a-z0-9]+", "_");
            Item[] made = new Item[2];
            for (int i = 0; i < 2; i++) {
                String name = (i == 0 ? "pattern_" : "cast_") + id;
                made[i] = (Item) ToolModClasses1710.subclass("Pattern1122", pattern, OwnParts1122On1710.class, hooks, String[].class, String[].class, String.class)
                        .newInstance(new String[] {name}, new String[] {name}, "materials/");
                org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.register(made[i], name, "TConstruct");
            }
            Own own = new Own(part, id, Math.max(1, Math.round((int) toolPart.getMethod("getCost").invoke(part) / (float) UNIT)),
                    (boolean) toolPart.getMethod("canBeCrafted").invoke(part), (boolean) toolPart.getMethod("canBeCasted").invoke(part), made[0], made[1]);
            OWN.add(own);
            ITEMS.put(made[0], own);
            ITEMS.put(made[1], own);
            if (FMLEnvironment.dist.isClient()) textures(own, e.getKey());
        }
    }

    /** After every material and casting recipe is in: the recipes. */
    static void install(ClassLoader loader) throws ReflectiveOperationException {
        if (OWN.isEmpty()) return;
        Class<?> material = Class.forName(API + "library.materials.Material", true, loader);
        canUse = Class.forName(API + "library.tools.IToolPart", true, loader).getMethod("canUseMaterial", material);
        withMaterial = Class.forName(API + "library.tools.ToolPart", true, loader).getMethod("getItemstackWithMaterial", material);
        Class<?> tc = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
        Object builder = Class.forName("tconstruct.library.crafting.PatternBuilder", true, loader).getField("instance").get(null);
        Class<?> stencils = Class.forName("tconstruct.library.crafting.StencilBuilder", true, loader);
        Method addPattern = Declared.publicMethod(builder.getClass(), "addToolPattern", Class.forName("tconstruct.library.util.IPattern", true, loader));
        Object table = tc.getMethod("getTableCasting").invoke(null);
        Method addCast = Declared.publicMethod(table.getClass(), "addCastingRecipe", ItemStack.class, FluidStack.class, ItemStack.class, boolean.class, int.class);
        Map<Integer, Set<Fluid>> fluids = rodFluids(loader, table);
        partOnlyMaterials(loader, tc, builder, fluids);
        Map<?, ?> stencilIds = (Map<?, ?>) stencils.getField("stencils").get(stencils.getField("instance").get(null));
        int casts = 0;
        for (Own own : OWN) {
            if (own.crafted()) {
                addPattern.invoke(builder, own.pattern());
                int stencil = 0;
                for (Object id : stencilIds.keySet()) stencil = Math.max(stencil, (Integer) id + 1);
                stencils.getMethod("registerStencil", int.class, ItemStack.class).invoke(null, stencil, new ItemStack(own.pattern(), 1, 0));
                if (FMLEnvironment.dist.isClient()) button(loader, stencil, own.id());
            }
            if (!own.cast()) continue;
            var item = Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack((legacyconnector.v1_12_2.net.minecraft.item.Item) own.part()));
            ItemStack mold = new ItemStack(own.mold(), 1, 0), any = new ItemStack(ItemStack.mcc$wrap(item).getItem(), 1, 32767); // of any material
            cast(addCast, table, mold, "aluminumbrass.molten", 144, any);
            cast(addCast, table, mold, "gold.molten", 288, any);
            for (var e : fluids.entrySet()) {
                ItemStack out = part(own, Materials1122On1710.of(e.getKey()));
                if (out == null) continue;
                for (Fluid fluid : e.getValue()) {
                    addCast.invoke(table, out.copy(), new FluidStack(fluid, own.cost() * UNIT), mold, false, 50);
                    casts++;
                }
            }
        }
        LOG.info("{} tool part(s) of 1.12.2 add-ons have a pattern and a cast in Tinkers 1.7.10 ({}), with {} casting recipes and {} materials of their own",
                OWN.size(), String.join(", ", OWN.stream().map(Own::id).toList()), casts, PART_ONLY.size());
    }

    private static void cast(Method add, Object table, ItemStack mold, String fluid, int amount, ItemStack part) throws ReflectiveOperationException {
        Fluid f = FluidRegistry.getFluid(fluid);
        if (f != null) add.invoke(table, mold.copy(), new FluidStack(f, amount), part, false, 50);
    }

    /** Material id to the fluids 1.7.10 casts its tool rod from. */
    private static Map<Integer, Set<Fluid>> rodFluids(ClassLoader loader, Object table) throws ReflectiveOperationException {
        Object cast = Class.forName("tconstruct.smeltery.TinkerSmeltery", true, loader).getField("metalPattern").get(null);
        Object rod = Class.forName("tconstruct.tools.TinkerTools", true, loader).getField("toolRod").get(null);
        Map<Integer, Set<Fluid>> fluids = new LinkedHashMap<>();
        for (Object recipe : (Collection<?>) Declared.publicMethod(table.getClass(), "getCastingRecipes").invoke(table)) {
            if (Tinkers1122On1710.field(recipe, "cast") instanceof ItemStack c && c.getItem() == cast && c.getItemDamage() == ROD
                    && Tinkers1122On1710.field(recipe, "output") instanceof ItemStack out && out.getItem() == rod
                    && Tinkers1122On1710.field(recipe, "castingMetal") instanceof FluidStack metal)
                fluids.computeIfAbsent(out.getItemDamage(), k -> new java.util.LinkedHashSet<>()).add(metal.getFluid());
        }
        return fluids;
    }

    /** Materials that have stats for an add-on's part only (a prism, a rod of blaze) and none of 1.7.10's. */
    private static void partOnlyMaterials(ClassLoader loader, Class<?> tc, Object builder, Map<Integer, Set<Fluid>> fluids) throws ReflectiveOperationException {
        Class<?> registry = Class.forName(API + "library.TinkerRegistry", true, loader), type = Class.forName(API + "library.materials.Material", true, loader);
        Set<Integer> used = new HashSet<>(Materials1122On1710.all().keySet());
        for (Object id : ((Map<?, ?>) tc.getField("toolMaterials").get(null)).keySet()) used.add(((Number) id).intValue());
        Set<Object> known = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        known.addAll(Materials1122On1710.all().values());
        Method key = Declared.publicMethod(builder.getClass(), "getItemKey", ItemStack.class);
        // registerMaterialSet wants a shard and a rod, which these materials do not have
        var set = Class.forName(builder.getClass().getName() + "$MaterialSet", true, loader)
                .getConstructor(builder.getClass(), ItemStack.class, ItemStack.class, int.class);
        @SuppressWarnings("unchecked") Map<String, Object> sets = (Map<String, Object>) Declared.publicField(builder.getClass(), "materialSets").get(builder);
        Method item = Declared.publicMethod(builder.getClass(), "registerMaterial", ItemStack.class, int.class, String.class);
        for (Object material : Materials1122On1710.known(loader)) {
            if (known.contains(material)) continue;
            boolean usable = false;
            for (Own own : OWN) usable |= (boolean) canUse.invoke(own.part(), material);
            if (!usable) continue;
            String identifier = Materials1122On1710.identifier(material);
            int id = Tinkers1122On1710.id(identifier, used);
            used.add(id);
            Materials1122On1710.register(registry, type, material);
            Materials1122On1710.put(id, material);
            PART_ONLY.add(id);
            if ((boolean) type.getMethod("isCastable").invoke(material) || !(boolean) type.getMethod("isCraftable").invoke(material)) {
                Fluid fluid = fluid(loader, type, material, identifier);
                if (fluid != null) fluids.computeIfAbsent(id, k -> new java.util.LinkedHashSet<>()).add(fluid);
            }
            if (!(boolean) type.getMethod("isCraftable").invoke(material)) continue;
            String name = "1122:" + identifier;
            sets.put(name, set.newInstance(builder, null, null, id));
            for (Object match : (Collection<?>) Tinkers1122On1710.field(material, "items")) {
                int value = Declared.publicField(match.getClass(), "amountMatched").getInt(match) / UNIT;
                if (value < 1) continue;
                for (Object input : (List<?>) Declared.publicMethod(match.getClass(), "getInputs").invoke(match)) {
                    ItemStack stack = Tinkers1122On1710.item1710(input);
                    if (stack != null && key.invoke(builder, stack) == null) item.invoke(builder, stack, value, name);
                }
            }
        }
    }

    /** The fluid of a material: its own, else the metal of its name. */
    private static Fluid fluid(ClassLoader loader, Class<?> type, Object material, String identifier) throws ReflectiveOperationException {
        Object fluid = type.getMethod("getFluid").invoke(material);
        if (fluid == null) {
            for (var f : Class.forName(API + "shared.TinkerFluids", true, loader).getDeclaredFields()) {
                if (!f.getType().getSimpleName().equals("FluidMolten") || !Materials1122On1710.key(f.getName()).equals(Materials1122On1710.key(identifier))) continue;
                f.setAccessible(true);
                fluid = f.get(null);
            }
        }
        return fluid instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid f ? Tinkers1122On1710.fluid1710(f) : null;
    }

    private static ItemStack part(Own own, Object material) throws ReflectiveOperationException {
        return material == null || !(boolean) canUse.invoke(own.part(), material) ? null : Tinkers1122On1710.item1710(withMaterial.invoke(own.part(), material));
    }

    // ------------------------------------------------------------------ the items' methods (called by the generated subclass of Pattern)

    public static int cost(ItemStack pattern) {
        Own own = ITEMS.get(pattern.getItem());
        return own == null ? 0 : own.cost();
    }

    /** What a pattern makes of a material of 1.7.10's part builder. */
    public static ItemStack output(ItemStack pattern, ItemStack input, Object set) {
        Own own = ITEMS.get(pattern.getItem());
        if (own == null || canUse == null || own.pattern() != pattern.getItem()) return null;
        try {
            int id = (Integer) Tinkers1122On1710.field(set, "materialID");
            if (!PART_ONLY.contains(id)) {
                // 1.7.10's own rule for this material: what makes no tool rod here has to be cast
                Class<?> tools = Class.forName("tconstruct.tools.TinkerTools", true, set.getClass().getClassLoader());
                Object rod = Class.forName("tconstruct.library.TConstructRegistry", true, set.getClass().getClassLoader()).getMethod("getPartMapping", Item.class, int.class, int.class)
                        .invoke(null, tools.getField("woodPattern").get(null), ROD, id);
                if (rod == null) return null;
            }
            return part(own, Materials1122On1710.of(id));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("No {} from the part builder: {}", own.id(), e.toString());
            return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void list(Item item, CreativeTabs tab, List out) {
        out.add(new ItemStack(item, 1, 0));
    }

    public static String name(ItemStack stack) {
        Own own = ITEMS.get(stack.getItem());
        if (own == null) return "";
        String key = ((legacyconnector.v1_12_2.net.minecraft.item.Item) own.part()).getTranslationKey() + ".name";
        return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(key) + (stack.getItem() == own.pattern() ? " Pattern" : " Cast");
    }

    // ------------------------------------------------------------------ pictures

    /** 1.7.10's Stencil Table draws every button from the sheet of the last one, so all added parts share one sheet, each in a cell of its own. */
    private static final Map<String, int[]> CELLS = new java.util.HashMap<>();
    private static BufferedImage sheet;

    /** The button of the Stencil Table. */
    private static void button(ClassLoader loader, int stencil, String id) {
        int[] cell = CELLS.getOrDefault(id, new int[] {0, 0});
        try {
            Class.forName("tconstruct.library.client.TConstructClientRegistry", true, loader)
                    .getMethod("addStencilButton2", int.class, int.class, int.class, String.class, String.class).invoke(null, cell[0], cell[1], stencil, "tinker", "textures/gui/1122_parts.png");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("The Stencil Table has no button for {}", id, e);
        }
    }

    /** 1.7.10's blank pattern, blank cast and button sheet with the shape of the add-on's own part picture. */
    private static void textures(Own own, String name) {
        try {
            BufferedImage part = partPicture(name);
            if (part == null) {
                LOG.warn("No picture for the 1.12.2 part {}: its pattern and cast are blank", name);
                part = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            }
            write("items/materials/pattern_" + own.id(), Pictures1122.cutOut(image("tinker", "items/materials/blank_pattern"), part));
            write("items/materials/cast_" + own.id(), Pictures1122.cutOut(image("tinker", "items/materials/blank_cast"), part));
            if (sheet == null) sheet = image("tinker", "gui/icons");
            if (sheet == null) return;
            int[] cell = Pictures1122.free(sheet);
            CELLS.put(own.id(), cell);
            sheet = Pictures1122.button(sheet, part, cell[0], cell[1]);
            write("gui/1122_parts", sheet);
        } catch (IOException | RuntimeException e) {
            LOG.warn("No pictures for the pattern and cast of {}", name, e);
        }
    }

    private static BufferedImage partPicture(String name) throws IOException {
        int colon = name.indexOf(':');
        Path model = resource(name.substring(0, colon), "models/item/parts/" + name.substring(colon + 1) + ".tmat.json");
        if (model == null) return null;
        try (Reader in = Files.newBufferedReader(model)) {
            String layer = JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("textures").get("layer0").getAsString();
            int at = layer.indexOf(':');
            return at < 0 ? null : image(layer.substring(0, at), layer.substring(at + 1));
        }
    }

    static BufferedImage image(String domain, String path) throws IOException {
        Path file = resource(domain, "textures/" + path + ".png");
        if (file == null) return null;
        try (var in = Files.newInputStream(file)) {
            return ImageIO.read(in);
        }
    }

    static void write(String path, BufferedImage image) throws IOException {
        if (image == null) return;
        Path file = FMLPaths.GAMEDIR.get().resolve(".legacyconnector/api/assets/tinker/textures/" + path + ".png");
        Files.createDirectories(file.getParent());
        try (var out = Files.newOutputStream(file)) {
            ImageIO.write(image, "png", out);
        }
    }

    /** A file under {@code assets/<domain>/} of any mod, or null. */
    static Path resource(String domain, String path) {
        for (var mod : ModList.get().getModFiles()) {
            Path p = mod.getFile().findResource("assets", domain, path);
            if (p != null && Files.isRegularFile(p)) return p;
        }
        Path api = FMLPaths.GAMEDIR.get().resolve(".legacyconnector/api/assets/" + domain + "/" + path);
        return Files.isRegularFile(api) ? api : null;
    }
}
