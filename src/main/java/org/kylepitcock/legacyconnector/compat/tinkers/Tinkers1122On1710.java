package org.kylepitcock.legacyconnector.compat.tinkers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.neoforged.fml.ModList;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.FluidBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: Tinkers' Construct 1.7.10 standing in for Tinkers' Construct 1.12.2. When the pack runs the
 * original 1.7.10 Tinkers, the 1.12.2 Tinkers and Mantle jars in {@code mods/1.12.2/api/} are API libraries only (their content modules are
 * stripped, see the loader's TinkersApiBootstrap1122), and 1.12.2 add-ons (PlusTiC, Tinker Tool Leveling...) register into that API. This
 * class makes that registration reach the 1.7.10 Tinkers the way a 1.7.10 add-on's would:
 * <ul>
 * <li>before preInit, the API's {@code TinkerFluids} molten-metal holders exist (add-ons read them for alloys), and after postInit they are the
 *     1.7.10 Tinkers fluids of the same metal ({@code iron} is {@code iron.molten});</li>
 * <li>after postInit, every registered material becomes a 1.7.10 tool material (head stats on 1.7.10's scale, part builder items, part
 *     casting from its fluid), every melting, alloy, casting and fuel recipe becomes the 1.7.10 one, through Tinkers 1.7.10's own IMC handler
 *     and smeltery API.</li>
 * </ul>
 * Not carried over: 1.12.2 traits and modifiers, and tools built on the 1.12.2 tool classes (they need 1.12.2 Tinkers' own stations).
 */
public final class Tinkers1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final String TINKERS = "TConstruct";

    /** 1.12.2 {@code TinkerFluids} field name to the 1.7.10 Tinkers fluid names it may be (first registered wins). */
    private static final Map<String, String[]> FLUID_NAMES = Map.ofEntries(
            Map.entry("searedStone", new String[] {"stone.seared"}),
            Map.entry("obsidian", new String[] {"obsidian.molten"}),
            Map.entry("glass", new String[] {"glass.molten"}),
            Map.entry("emerald", new String[] {"emerald.liquid"}),
            Map.entry("blood", new String[] {"blood"}),
            Map.entry("blueslime", new String[] {"slime.blue"}),
            Map.entry("pigIron", new String[] {"pigiron.molten"}),
            Map.entry("alubrass", new String[] {"aluminumbrass.molten"}),
            Map.entry("aluminum", new String[] {"aluminum.molten", "aluminium.molten"}),
            Map.entry("milk", new String[] {"milk"}));

    /** The API's fluid holders made here, by their 1.12.2 name, with the 1.7.10 names to bind them to. */
    private static final Map<String, String[]> HOLDERS = new HashMap<>();
    /** 1.12.2 fluid name to the 1.7.10 fluid name it was bound to. */
    private static final Map<String, String> BOUND = new HashMap<>();

    private Tinkers1122On1710() {}

    /** Whether the stand-in applies: the relocated 1.12.2 API is present, Tinkers 1.7.10 is loaded, Modern Foundry is not. */
    private static boolean active() {
        if (ModList.get() != null && ModList.get().isLoaded("modernfoundry")) return false;
        // the original 1.12.2 Tinkers runs as a mod (beside 1.7.10): its own registry and fluids serve the add-ons
        for (var m : org.kylepitcock.legacyconnector.core.LegacyMods.all()) {
            if ("1.12.2".equals(m.version) && "tconstruct".equals(org.kylepitcock.legacyconnector.core.VersionTwins.baseId(m.modernId))) return false;
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class.forName(API + "library.TinkerRegistry", false, loader);
            Class.forName("tconstruct.library.TConstructRegistry", false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ fluids

    /** Before the 1.12.2 preInit: the API's molten fluid holders, registered as 1.12.2 fluids so add-ons find them. */
    public static void createFluidHolders() {
        if (!active()) return;
        try {
            Class<?> holders = Class.forName(API + "shared.TinkerFluids", true, Thread.currentThread().getContextClassLoader());
            int count = 0;
            for (Field field : holders.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !field.getType().getSimpleName().equals("FluidMolten")) continue;
                field.setAccessible(true);
                if (field.get(null) != null) continue;
                String name = field.getName().equals("searedStone") ? "stone" : field.getName().toLowerCase(Locale.ROOT);
                var existing = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(name);
                Object holder;
                if (field.getType().isInstance(existing)) {
                    holder = existing;
                } else {
                    holder = field.getType().getConstructor(String.class, int.class).newInstance(name, 0xFFFFFF);
                    if (!legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.registerFluid((legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid) holder)) {
                        var registered = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(name);
                        if (!field.getType().isInstance(registered)) continue;
                        holder = registered;
                    }
                }
                field.set(null, holder);
                String plain = field.getName().toLowerCase(Locale.ROOT);
                HOLDERS.put(name, FLUID_NAMES.getOrDefault(field.getName(), new String[] {plain + ".molten"}));
                count++;
            }
            LOG.info("Created {} Tinkers' Construct 1.12.2 fluid holders for add-ons; Tinkers 1.7.10 supplies their fluids", count);
        } catch (ClassNotFoundException ignored) {
            // the API has no fluid holders
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("Could not create the Tinkers' Construct 1.12.2 fluid holders", e);
        }
    }

    /** Before the 1.12.2 fluids get modern fluids: each holder becomes the 1.7.10 Tinkers fluid of the same metal. */
    public static void bindFluidHolders() {
        if (HOLDERS.isEmpty()) return;
        int bound = 0;
        for (var e : HOLDERS.entrySet()) {
            var legacy = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(e.getKey());
            if (legacy == null) continue;
            for (String candidate : e.getValue()) {
                var original = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluid(candidate);
                var modern = original == null ? null : FluidBridge.modernOf(original);
                if (modern == null) continue;
                if (FluidBridge1122.bindNative(legacy, modern)) {
                    BOUND.put(e.getKey(), candidate);
                    bound++;
                }
                break;
            }
        }
        LOG.info("Bound {} of {} Tinkers' Construct 1.12.2 fluid holders to Tinkers 1.7.10 fluids", bound, HOLDERS.size());
    }

    /** The 1.7.10 fluid of a 1.12.2 one: a bound holder's original, else the 1.7.10 view of its modern fluid. */
    private static legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid1710(legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid fluid) {
        if (fluid == null) return null;
        String original = BOUND.get(fluid.getName());
        if (original != null) return legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluid(original);
        return FluidBridge.legacyFor(FluidBridge1122.modernOf(fluid));
    }

    private static legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack stack1710(Object fluidStack) {
        if (!(fluidStack instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack s) || s.amount <= 0) return null;
        var f = fluid1710(s.getFluid());
        return f == null ? null : new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(f, s.amount);
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack item1710(Object stack) {
        if (!(stack instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s)) return null;
        try {
            var modern = Stacks1122.toModern(s);
            if (modern == null || modern.isEmpty()) return null;
            return legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modern);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ registrations

    /** After every legacy postInit and the fluids' modern registration: the 1.12.2 API's registrations go to Tinkers 1.7.10. */
    public static void copyRegistrations() {
        if (!active()) return;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class<?> registry = Class.forName(API + "library.TinkerRegistry", true, loader);
            runIntegrations(registry);
            int materials = materials(registry, loader);
            int melting = melting(registry);
            int alloys = alloys(registry, loader);
            int casting = casting(registry, "getAllTableCastingRecipes", "getTableCasting", loader) + casting(registry, "getAllBasinCastingRecipes", "getBasinCasting", loader);
            int fuels = fuels(registry, loader);
            var messages = FMLInterModComms.mcc$drain(TINKERS);
            if (!messages.isEmpty()) {
                Class.forName("tconstruct.util.IMCHandler", true, loader).getMethod("processIMC", List.class).invoke(null, messages);
            }
            LOG.info("Tinkers' Construct 1.12.2 add-on registrations sent to Tinkers 1.7.10: {} materials, {} meltings, {} alloys, {} casting recipes, {} fuels",
                    materials, melting, alloys, casting, fuels);
        } catch (ClassNotFoundException ignored) {
            // not both present
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("Could not send the Tinkers' Construct 1.12.2 registrations to Tinkers 1.7.10", e);
        }
    }

    /** 1.12.2 Tinkers' integration module ran each queued integration's preInit; its module is stripped, so the add-ons' run here. */
    private static void runIntegrations(Class<?> registry) {
        try {
            for (Object integration : (Collection<?>) registry.getMethod("getMaterialIntegrations").invoke(null)) {
                try {
                    integration.getClass().getMethod("preInit").invoke(integration);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.debug("A material integration failed: {}", e.toString());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("No material integrations: {}", e.toString());
        }
    }

    private static int materials(Class<?> registry, ClassLoader loader) throws ReflectiveOperationException {
        Class<?> tc = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
        Set<Integer> usedIds = new HashSet<>();
        Set<String> usedNames = new HashSet<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) tc.getField("toolMaterials").get(null)).entrySet()) {
            usedIds.add(((Number) e.getKey()).intValue());
            Object name = field(e.getValue(), "materialName");
            if (name != null) usedNames.add(key(name.toString()));
        }
        Map<String, Object> oreSuffixes = new HashMap<>();
        Map<String, Object> fluids = new HashMap<>();
        for (Object integration : (Collection<?>) registry.getMethod("getMaterialIntegrations").invoke(null)) {
            Object material = field(integration, "material");
            if (material == null) continue;
            String id = (String) field(material, "identifier");
            Object suffix = field(integration, "oreSuffix");
            if (suffix != null) oreSuffixes.put(id, suffix);
            Object fluid = field(integration, "fluid");
            if (fluid != null) fluids.put(id, fluid);
        }
        Map<?, ?> all = (Map<?, ?>) declared(registry, "materials");
        int count = 0;
        for (Object material : new LinkedHashSet<>(all.values())) {
            if (material == null) continue;
            String identifier = (String) field(material, "identifier");
            if (identifier == null || usedNames.contains(key(identifier))) continue;
            Method stats = material.getClass().getMethod("getStats", String.class);
            Object head = stats.invoke(material, "head");
            if (head == null) continue;
            Object handle = stats.invoke(material, "handle");
            int id = id(identifier, usedIds);
            usedIds.add(id);
            String name = title(identifier);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Id", id);
            tag.setString("Name", name);
            tag.setInteger("HarvestLevel", head.getClass().getField("harvestLevel").getInt(head));
            tag.setInteger("Durability", Math.max(1, head.getClass().getField("durability").getInt(head)));
            // 1.7.10's scale: mining speed in hundredths (iron 600 = 1.12.2's 6.0), attack half of 1.12.2's (iron 2 = 4.0)
            tag.setInteger("MiningSpeed", Math.max(100, Math.round(head.getClass().getField("miningspeed").getFloat(head) * 100.0F)));
            tag.setInteger("Attack", Math.max(0, Math.round(head.getClass().getField("attack").getFloat(head) / 2.0F)));
            // 1.12.2's handle adds durability (iron +60, manyullyn -50) where 1.7.10's multiplies it (wood 1.0, iron 1.3)
            int handleDurability = handle == null ? 0 : handle.getClass().getField("durability").getInt(handle);
            tag.setFloat("HandleModifier", Math.max(0.5F, Math.min(2.5F, 1.0F + handleDurability / 200.0F)));
            tag.setInteger("Reinforced", 0);
            tag.setString("Style", "");
            Object color = field(material, "materialTextColor");
            tag.setInteger("Color", color instanceof Integer c ? c & 0xFFFFFF : 0xFFFFFF);
            String langKey = "material." + identifier;
            tag.setString("localizationString", langKey);
            legacyconnector.v1_7_10.cpw.mods.fml.common.registry.LanguageRegistry.instance().addStringLocalization(langKey, "en_US", name);
            FMLInterModComms.sendMessage(TINKERS, "addMaterial", tag);
            usedNames.add(key(identifier));
            // part builder: the material's own items, and its ingot or gem by ore name
            List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> items = new ArrayList<>();
            try {
                var representative = item1710(material.getClass().getMethod("getRepresentativeItem").invoke(material));
                if (representative != null) items.add(representative);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // no representative item
            }
            Object suffix = oreSuffixes.get(identifier);
            if (suffix != null) {
                for (String prefix : new String[] {"ingot", "gem"}) {
                    for (var s : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(prefix + suffix)) if (s != null) items.add(s);
                }
            }
            Set<String> seen = new HashSet<>();
            for (var stack : items) {
                if (!seen.add(stack.getItem() + "@" + stack.getItemDamage())) continue;
                NBTTagCompound part = new NBTTagCompound();
                part.setInteger("MaterialId", id);
                part.setTag("Item", stack.writeToNBT(new NBTTagCompound()));
                part.setInteger("Value", 2);
                FMLInterModComms.sendMessage(TINKERS, "addPartBuilderMaterial", part);
            }
            var fluid = fluids.get(identifier) instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid f ? fluid1710(f) : null;
            if (fluid != null) {
                NBTTagCompound casting = new NBTTagCompound();
                casting.setInteger("MaterialId", id);
                casting.setString("FluidName", fluid.getName());
                casting.setInteger("Amount", 144);
                FMLInterModComms.sendMessage(TINKERS, "addPartCastingMaterial", casting);
                if (suffix != null) oreMelting(fluid, suffix.toString(), head.getClass().getField("harvestLevel").getInt(head));
            }
            count++;
        }
        return count;
    }

    /** The material's ingots, nuggets, blocks, ores and dusts melt into its fluid (1.12.2 Tinkers' integration did this for an ore suffix). */
    private static void oreMelting(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid, String suffix, int level) {
        var block = first("block" + suffix);
        Object[][] shapes = {{"ingot", 144}, {"nugget", 16}, {"block", 1296}, {"ore", 288}, {"dust", 144}};
        for (Object[] shape : shapes) {
            for (var stack : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(shape[0] + suffix)) {
                if (stack == null) continue;
                sendMelting(stack, block != null ? block : stack, fluid, (Integer) shape[1], 400 + 100 * Math.max(0, level));
            }
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack first(String ore) {
        for (var s : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(ore)) {
            if (s != null && s.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock) return s;
        }
        return null;
    }

    private static void sendMelting(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, legacyconnector.v1_7_10.net.minecraft.item.ItemStack block,
            legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid, int amount, int temperature) {
        var single = item.copy();
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$set$stackSize(single, 1);
        if (single.getItemDamage() == 32767) single.setItemDamage(0);
        var shown = block.copy();
        if (shown.getItemDamage() == 32767) shown.setItemDamage(0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("FluidName", fluid.getName());
        tag.setInteger("Amount", amount);
        tag.setInteger("Temperature", temperature);
        tag.setTag("Item", single.writeToNBT(new NBTTagCompound()));
        tag.setTag("Block", shown.writeToNBT(new NBTTagCompound()));
        FMLInterModComms.sendMessage(TINKERS, "addSmelteryMelting", tag);
    }

    private static int melting(Class<?> registry) throws ReflectiveOperationException {
        int count = 0;
        for (Object recipe : (Collection<?>) registry.getMethod("getAllMeltingRecipies").invoke(null)) {
            var out = stack1710(field(recipe, "output"));
            Object input = field(recipe, "input");
            if (out == null || input == null) continue;
            int temperature = recipe.getClass().getField("temperature").getInt(recipe);
            for (Object in : (Collection<?>) input.getClass().getMethod("getInputs").invoke(input)) {
                var stack = item1710(in);
                if (stack == null) continue;
                sendMelting(stack, stack, out.getFluid(), out.amount, Math.max(300, temperature));
                count++;
            }
        }
        return count;
    }

    private static int alloys(Class<?> registry, ClassLoader loader) throws ReflectiveOperationException {
        Class<?> smeltery = Class.forName("tconstruct.library.crafting.Smeltery", true, loader);
        Method add = smeltery.getMethod("addAlloyMixing", legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack.class,
                legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack[].class);
        int count = 0;
        for (Object alloy : (Collection<?>) registry.getMethod("getAlloys").invoke(null)) {
            var result = stack1710(alloy.getClass().getMethod("getResult").invoke(alloy));
            List<?> parts = (List<?>) alloy.getClass().getMethod("getFluids").invoke(alloy);
            if (result == null || parts == null || parts.isEmpty()) continue;
            var inputs = new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack[parts.size()];
            boolean ok = true;
            for (int i = 0; i < inputs.length && ok; i++) ok = (inputs[i] = stack1710(parts.get(i))) != null;
            if (!ok) continue;
            add.invoke(null, result, inputs);
            count++;
        }
        return count;
    }

    private static int casting(Class<?> registry, String list, String table, ClassLoader loader) throws ReflectiveOperationException {
        Object casting = Class.forName("tconstruct.library.TConstructRegistry", true, loader).getMethod(table).invoke(null);
        Method add = casting.getClass().getMethod("addCastingRecipe", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class,
                legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, boolean.class, int.class);
        int count = 0;
        for (Object recipe : (Collection<?>) registry.getMethod(list).invoke(null)) {
            try {
                var output = item1710(recipe.getClass().getMethod("getResult").invoke(recipe));
                var fluid = stack1710(recipe.getClass().getMethod("getFluid").invoke(recipe));
                if (output == null || fluid == null) continue;
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack cast = null;
                Object match = field(recipe, "cast");
                if (match != null) {
                    List<?> casts = (List<?>) match.getClass().getMethod("getInputs").invoke(match);
                    if (casts != null && !casts.isEmpty()) cast = item1710(casts.get(0));
                    if (cast == null) continue; // a cast this game does not have
                }
                boolean consumes = (boolean) recipe.getClass().getMethod("consumesCast").invoke(recipe);
                int time = (int) recipe.getClass().getMethod("getTime").invoke(recipe);
                add.invoke(casting, output, fluid, cast, consumes, Math.max(1, time));
                count++;
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.debug("A casting recipe was not carried over: {}", e.toString());
            }
        }
        return count;
    }

    private static int fuels(Class<?> registry, ClassLoader loader) throws ReflectiveOperationException {
        Class<?> smeltery = Class.forName("tconstruct.library.crafting.Smeltery", true, loader);
        Method add = smeltery.getMethod("addSmelteryFuel", legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid.class, int.class, int.class);
        Map<?, ?> registered = (Map<?, ?>) declared(registry, "smelteryFuels");
        int count = 0;
        for (var e : registered.entrySet()) {
            if (!(e.getKey() instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack fuel) || fuel.getFluid() == null) continue;
            var fluid = fluid1710(fuel.getFluid());
            if (fluid == null) continue;
            int duration = e.getValue() instanceof Number n ? n.intValue() : 80;
            add.invoke(null, fluid, Math.max(300, fuel.getFluid().getTemperature()), Math.max(1, duration));
            count++;
        }
        return count;
    }

    // ------------------------------------------------------------------ helpers

    private static Object field(Object owner, String name) {
        for (Class<?> c = owner.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(owner);
            } catch (NoSuchFieldException ignored) {
                // superclass
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    private static Object declared(Class<?> owner, String name) throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    /** A stable id for a material name: hashed into 1000-9999 (as TinkersMetals1710), probing past taken ids. */
    private static int id(String name, Set<Integer> used) {
        CRC32 crc = new CRC32();
        crc.update(("1122:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        int id = 1000 + (int) (crc.getValue() % 9000);
        while (used.contains(id)) id = id >= 9999 ? 1000 : id + 1;
        return id;
    }

    private static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String title(String identifier) {
        StringBuilder sb = new StringBuilder();
        boolean up = true;
        for (char c : identifier.toCharArray()) {
            if (c == '_' || c == '.') {
                sb.append(' ');
                up = true;
            } else if (up) {
                sb.append(Character.toUpperCase(c));
                up = false;
            } else {
                if (Character.isUpperCase(c) && sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') sb.append(' ');
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
