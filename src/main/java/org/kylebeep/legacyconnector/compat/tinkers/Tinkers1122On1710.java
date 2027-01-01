package org.kylebeep.legacyconnector.compat.tinkers;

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
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge;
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
 * <li>a 1.7.10 tool made of such a material runs the material's own 1.12.2 trait code ({@link Traits1122On1710}), and add-ons' 1.12.2 modifiers
 *     work at its stations ({@link Modifiers1122On1710}).</li>
 * <li>add-ons' own tools are made at the 1.7.10 stations ({@link Tools1122On1710}), of 1.7.10's parts and of add-ons' own kinds of parts
 *     ({@link OwnParts1122On1710}).</li>
 * </ul>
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

    /** The original's colours of its fluids that are no metal. */
    private static final Map<String, Integer> COLORS = Map.of("blood", 0x540000, "milk", 0xFFFFFF, "blueslime", -278400779, "purpleslime", -271436033);

    /** The API's fluid holders made here, by their 1.12.2 name, with the 1.7.10 names to bind them to. */
    private static final Map<String, String[]> HOLDERS = new HashMap<>();
    /** 1.12.2 fluid name to the 1.7.10 fluid name it was bound to. */
    private static final Map<String, String> BOUND = new HashMap<>();

    /** 1.12.2's casts of a shape both versions have ({@code TinkerSmeltery.castIngot}...): names for the 1.7.10 cast of the shape, not items of their own. */
    private static final List<String> CASTS = List.of("ingot", "nugget", "gem", "plate", "gear"); // by metadata
    private static legacyconnector.v1_12_2.net.minecraft.item.Item cast;
    private static volatile boolean answersYes;

    private Tinkers1122On1710() {}

    /** {@code Loader.isModLoaded} of the 1.12.2 mods whose Tinkers code works here (the loader's {@code TinkersLoaded1122} picks them). */
    public static boolean isModLoaded(String id) {
        if ("tconstruct".equals(id) && (answersYes || (answersYes = active()))) return true;
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.isModLoaded(id);
    }

    /**
     * Whether the stand-in applies: the relocated 1.12.2 API is present, Tinkers 1.7.10 is loaded, no native Tinkers is. With a native one
     * (Modern Foundry or Neo Tinkers', which has the id {@code tconstruct} too) the 1.7.10 jar is only a class library that never runs, and
     * the 1.12.2 add-ons go to the native mod ({@link FoundryTinkers1122}).
     */
    static boolean active() {
        if (ModList.get() != null && (NativeTinkers.id() != null || NativeTinkers.classic())) return false;
        // the original 1.12.2 Tinkers runs as a mod (beside 1.7.10): its own registry and fluids serve the add-ons
        for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if ("1.12.2".equals(m.version) && "tconstruct".equals(m.modernId.toLowerCase(java.util.Locale.ROOT).replaceFirst("_l[0-9]+$", ""))) return false;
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
        if (!active()) {
            nativeModules();
            return;
        }
        FoundryClientApi1122.modelLoaders(Thread.currentThread().getContextClassLoader());
        try {
            // the tools of add-ons are built from these parts in their item registration
            ToolStandIns1122.parts(Thread.currentThread().getContextClassLoader());
            modulesLoaded(Thread.currentThread().getContextClassLoader(), "In Tinkers' Construct 1.7.10");
            casts(Thread.currentThread().getContextClassLoader());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("The Tinkers' Construct 1.12.2 tool parts are missing for add-ons", e.getCause() == null ? e : e.getCause());
        }
        try {
            Class<?> holders = Class.forName(API + "shared.TinkerFluids", true, Thread.currentThread().getContextClassLoader());
            int count = 0;
            for (Field field : holders.getDeclaredFields()) {
                boolean colored = field.getType().getSimpleName().equals("FluidColored");
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !colored && !field.getType().getSimpleName().equals("FluidMolten")) continue;
                field.setAccessible(true);
                if (field.get(null) != null) continue;
                String name = field.getName().equals("searedStone") ? "stone" : field.getName().toLowerCase(Locale.ROOT);
                var existing = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(name);
                Object holder;
                if (field.getType().isInstance(existing)) {
                    holder = existing;
                } else if (colored) {
                    // blood, milk and the slimes: the original's own factory, which knows their pictures
                    Method make = holders.getDeclaredMethod(name.equals("milk") ? "fluidMilk" : "fluidClassic", String.class, int.class);
                    make.setAccessible(true);
                    make.invoke(null, name, COLORS.getOrDefault(name, 0xFFFFFFFF));
                    holder = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry.getFluid(name);
                    if (!field.getType().isInstance(holder)) continue;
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

    private static void casts(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> smeltery = Class.forName(API + "smeltery.TinkerSmeltery", true, loader);
        var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("tconstruct", "cast_custom");
        cast = new legacyconnector.v1_12_2.net.minecraft.item.Item();
        cast.setHasSubtypes(true);
        cast.setRegistryName(name);
        String[] fields = {"castIngot", "castNugget", "castGem"};
        for (int meta = 0; meta < fields.length; meta++) {
            Field field = smeltery.getField(fields[meta]);
            if (field.get(null) == null) field.set(null, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(cast, 1, meta));
        }
        // add-ons also name the casts in recipe files (tconstruct:cast_custom:2)
        org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS.answer(name, cast);
    }

    /** The 1.7.10 stack of a casting recipe's cast, also of one a recipe makes. */
    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack cast1710(Object stack, ClassLoader loader) throws ReflectiveOperationException {
        String shape = castShape(stack);
        return shape == null ? item1710(stack) : shape1710(shape, loader);
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack shape1710(String shape, ClassLoader loader) throws ReflectiveOperationException {
        Object casts = Class.forName("tconstruct.smeltery.TinkerSmeltery", true, loader).getField("metalPattern").get(null);
        if (!(casts instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item)) return null;
        for (int damage = 0; damage < 64; damage++) { // its names say the shapes: "item.tconstruct.MetalPattern.ingot"
            var cast = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, damage);
            if (String.valueOf(item.getUnlocalizedName(cast)).endsWith("." + shape)) return cast;
        }
        return null;
    }

    /** Runs original code that asks Forge which mod is active (the owner of a material, the mod of the module manager) with the original as that mod. */
    static <T> T asOriginal(java.util.concurrent.Callable<T> code) throws ReflectiveOperationException {
        var metadata = new com.google.gson.JsonObject();
        for (String key : new String[] {"modernId", "name"}) metadata.addProperty(key, "tconstruct");
        metadata.addProperty("version", "");
        var before = org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122.active();
        try {
            org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122.setActive(new org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122(
                    new org.kylebeep.legacyconnector.core.LegacyModRecord("1.12.2", "tconstruct", API + "TConstruct", null, null, metadata)));
            return code.call();
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ReflectiveOperationException(e);
        } finally {
            org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122.setActive(before);
        }
    }

    /**
     * With a native Tinkers ({@link NativeTinkers}): its export ({@link FoundryTinkers1122}) takes materials, traits, modifiers and smeltery recipes, so
     * add-ons that ask for the original's modules register them. The original's parts, modifiers and casts are names for the native mod's here.
     */
    private static void nativeModules() {
        String id = ModList.get() == null ? null : NativeTinkers.id();
        if (id == null || !org.kylebeep.legacyconnector.core.LegacyConfig.bridgeEnabled("tconstruct1122")) return;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class.forName(API + "library.TinkerRegistry", false, loader);
        } catch (ClassNotFoundException | LinkageError absent) {
            return; // no 1.12.2 API in the pack
        }
        try {
            ToolStandIns1122.parts(loader);
            casts(loader);
            modulesLoaded(loader, "In " + NativeTinkers.displayName(id));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("Tinkers' Construct 1.12.2 add-ons are told that its modules do not run", e.getCause() == null ? e : e.getCause());
        }
    }

    /** The shape of a cast made by {@link #casts}, or null. */
    static String castShape(Object stack) {
        return stack instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && cast != null && s.getItem() == cast
                && s.mcc$rawDamage() >= 0 && s.mcc$rawDamage() < CASTS.size() ? CASTS.get(s.mcc$rawDamage()) : null;
    }

    /** The original's modules whose content add-ons use reaches 1.7.10 or the native Tinkers. */
    private static final List<String> MODULES = List.of("TinkerTools", "TinkerMaterials", "TinkerModifiers", "TinkerSmeltery", "TinkerFluids");

    /** Add-ons ask whether the original's modules run before they register tools, materials, modifiers or smeltery recipes. */
    private static void modulesLoaded(ClassLoader loader, String where) throws ReflectiveOperationException {
        // the original's class makes its module manager for the mod that is starting: itself, not the add-on that happens to ask first
        Object manager = asOriginal(() -> Class.forName(API + "TConstruct", true, loader).getField("pulseManager").get(null));
        if (!(field(manager, "pulses") instanceof Map<?, ?> pulses)) return;
        @SuppressWarnings("unchecked") Map<Object, Object> open = (Map<Object, Object>) pulses;
        Class<?> meta = Class.forName(manager.getClass().getPackageName().replaceFirst("control$", "pulse") + ".PulseMeta", true, manager.getClass().getClassLoader());
        for (String id : MODULES) {
            open.put(new Object(), meta.getConstructor(String.class, String.class, boolean.class, boolean.class, boolean.class)
                    .newInstance(id, where, true, true, true));
        }
    }

    /** Before the 1.12.2 registry events: the original's item and block fields that add-ons read ({@link Content1122}). */
    public static void bindContent() {
        Content1122.bind();
    }

    /** Before the 1.12.2 fluids get modern fluids: each holder becomes the 1.7.10 Tinkers fluid of the same metal. */
    public static void bindFluidHolders() {
        if (active()) {
            try {
                OwnParts1122On1710.register(Thread.currentThread().getContextClassLoader());
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                LOG.warn("The parts of 1.12.2 add-ons' own kinds have no patterns and casts in Tinkers 1.7.10", e.getCause() == null ? e : e.getCause());
            }
        }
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
    static legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid1710(legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid fluid) {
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

    static legacyconnector.v1_7_10.net.minecraft.item.ItemStack item1710(Object stack) {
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
            Set<String> melted = new HashSet<>();
            int materials = materials(registry, loader, melted);
            int melting = melting(registry);
            int alloys = alloys(registry, loader);
            int casting = casting(registry, "getAllTableCastingRecipes", "getTableCasting", loader) + casting(registry, "getAllBasinCastingRecipes", "getBasinCasting", loader)
                    + oreShapes(registry, loader, melted);
            int fuels = fuels(registry, loader);
            var messages = FMLInterModComms.mcc$drain(TINKERS);
            if (!messages.isEmpty()) {
                Class.forName("tconstruct.util.IMCHandler", true, loader).getMethod("processIMC", List.class).invoke(null, messages);
            }
            LOG.info("Tinkers' Construct 1.12.2 add-on registrations sent to Tinkers 1.7.10: {} materials, {} meltings, {} alloys, {} casting recipes, {} fuels",
                    materials, melting, alloys, casting, fuels);
            Traits1122On1710.install(loader);
        } catch (ClassNotFoundException ignored) {
            // not both present
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("Could not send the Tinkers' Construct 1.12.2 registrations to Tinkers 1.7.10", e);
        }
    }

    /** 1.12.2 Tinkers' integration module ran each queued integration's preInit, then its integrate (an add-on may look up its fluid there); its module is stripped, so the add-ons' run here. */
    private static void runIntegrations(Class<?> registry) {
        try {
            for (Object integration : (Collection<?>) registry.getMethod("getMaterialIntegrations").invoke(null)) {
                try {
                    asOriginal(() -> Declared.publicMethod(integration.getClass(), "preInit").invoke(integration)); // the owner of what it registers
                    asOriginal(() -> Declared.publicMethod(integration.getClass(), "integrate").invoke(integration));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.debug("A material integration failed: {}", e.toString());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("No material integrations: {}", e.toString());
        }
    }

    private static int materials(Class<?> registry, ClassLoader loader, Set<String> melted) throws ReflectiveOperationException {
        Class<?> tc = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
        Set<Integer> usedIds = new HashSet<>();
        Set<String> usedNames = new HashSet<>();
        Map<String, Integer> ownIds = new HashMap<>();
        Set<Object> originals = Materials1122On1710.originals(loader);
        for (Map.Entry<?, ?> e : ((Map<?, ?>) tc.getField("toolMaterials").get(null)).entrySet()) {
            usedIds.add(((Number) e.getKey()).intValue());
            Object name = field(e.getValue(), "materialName");
            if (name == null) continue;
            usedNames.add(key(name.toString()));
            ownIds.put(key(name.toString()), ((Number) e.getKey()).intValue());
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
            if (identifier == null) continue;
            if (usedNames.contains(key(identifier))) {
                // 1.7.10 has this material: its numbers, items and castings stay, the add-on's traits run on its tools
                Integer own = ownIds.get(key(identifier));
                if (own != null && !originals.contains(material)) ToolStandIns1122.traitsOnly(own, material);
                continue;
            }
            Method stats = Declared.publicMethod(material.getClass(), "getStats", String.class);
            Object head = stats.invoke(material, "head");
            if (head == null) continue;
            Object handle = stats.invoke(material, "handle");
            int id = id(identifier, usedIds);
            usedIds.add(id);
            ToolStandIns1122.material(id, material);
            String name = title(identifier);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Id", id);
            tag.setString("Name", name);
            TinkersStats1710.Stats1710 numbers = stats(head, handle, stats.invoke(material, "extra"));
            tag.setInteger("HarvestLevel", numbers.harvestLevel());
            tag.setInteger("Durability", numbers.durability());
            tag.setInteger("MiningSpeed", numbers.miningSpeed());
            tag.setInteger("Attack", numbers.attack());
            tag.setFloat("HandleModifier", numbers.handleModifier());
            tag.setInteger("Reinforced", 0);
            Object bow = stats.invoke(material, "bow");
            if (bow != null) {
                tag.setInteger("Bow_DrawSpeed", TinkersStats1710.bowDraw((Float) field(bow, "drawspeed")));
                tag.setFloat("Bow_ProjectileSpeed", TinkersStats1710.bowShot((Float) field(bow, "range")));
            }
            if (stats.invoke(material, "projectile") != null) {
                tag.setFloat("Projectile_Mass", TinkersStats1710.ARROW_MASS);
                tag.setFloat("Projectile_Fragility", TinkersStats1710.ARROW_FRAGILITY);
            }
            tag.setString("Style", "");
            Object color = field(material, "materialTextColor");
            tag.setInteger("Color", color instanceof Integer c ? c & 0xFFFFFF : 0xFFFFFF);
            String langKey = "material." + identifier;
            tag.setString("localizationString", langKey);
            legacyconnector.v1_7_10.cpw.mods.fml.common.registry.LanguageRegistry.instance().addStringLocalization(langKey, "en_US", name);
            FMLInterModComms.sendMessage(TINKERS, "addMaterial", tag);
            usedNames.add(key(identifier));
            Object suffix = oreSuffixes.get(identifier);
            var fluid = fluids.get(identifier) instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid f ? fluid1710(f) : null;
            // part builder: the material's own items, and its ingot or gem by ore name; what 1.12.2 only casts is only cast here too
            List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> items = new ArrayList<>();
            if (fluid == null || (boolean) Declared.publicMethod(material.getClass(), "isCraftable").invoke(material)) {
                try {
                    var representative = item1710(Declared.publicMethod(material.getClass(), "getRepresentativeItem").invoke(material));
                    if (representative != null) items.add(representative);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                    // no representative item
                }
                if (suffix != null) {
                    for (String prefix : new String[] {"ingot", "gem"}) {
                        for (var s : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(prefix + suffix)) if (s != null) items.add(s);
                    }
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
            if (fluid != null) {
                NBTTagCompound casting = new NBTTagCompound();
                casting.setInteger("MaterialId", id);
                casting.setString("FluidName", fluid.getName());
                casting.setInteger("Amount", 144);
                FMLInterModComms.sendMessage(TINKERS, "addPartCastingMaterial", casting);
                if (suffix != null) {
                    oreMelting(fluid, suffix.toString(), Declared.publicField(head.getClass(), "harvestLevel").getInt(head), null);
                    melted.add(suffix.toString());
                }
            }
            count++;
        }
        return count;
    }

    /** The 1.7.10 numbers of a 1.12.2 material's stat objects ({@code handle} and {@code extra} may be absent). */
    static TinkersStats1710.Stats1710 stats(Object head, Object handle, Object extra) {
        float modifier = handle != null && field(handle, "modifier") instanceof Float f ? f : 1.0F;
        int added = handle != null ? (Integer) field(handle, "durability") : extra != null ? (Integer) field(extra, "extraDurability") : 0;
        return TinkersStats1710.to1710(new TinkersStats1710.Stats1122((Integer) field(head, "harvestLevel"), (Integer) field(head, "durability"),
                (Float) field(head, "miningspeed"), (Float) field(head, "attack"), modifier, added, 0));
    }

    /** The material's ingots, nuggets, blocks, ores and dusts melt into its fluid (1.12.2 Tinkers' integration did this for an ore suffix). */
    private static void oreMelting(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid, String suffix, int level, Method known) throws ReflectiveOperationException {
        var block = first("block" + suffix);
        Object[][] shapes = {{"ingot", 144}, {"nugget", 16}, {"block", 1296}, {"ore", 288}, {"dust", 144}};
        for (Object[] shape : shapes) {
            for (var stack : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(shape[0] + suffix)) {
                if (stack == null || known != null && known.invoke(null, stack) != null) continue;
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
            if (OredictCasting1122.own(recipe)) continue; // 1.7.10's own, or sent by materials() and oreShapes()
            var out = stack1710(field(recipe, "output"));
            Object input = field(recipe, "input");
            if (out == null || input == null) continue;
            int temperature = Declared.publicField(recipe.getClass(), "temperature").getInt(recipe);
            for (Object in : (Collection<?>) Declared.publicMethod(input.getClass(), "getInputs").invoke(input)) {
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
            var result = stack1710(Declared.publicMethod(alloy.getClass(), "getResult").invoke(alloy));
            List<?> parts = (List<?>) Declared.publicMethod(alloy.getClass(), "getFluids").invoke(alloy);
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
        Method add = Declared.publicMethod(casting.getClass(), "addCastingRecipe", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class,
                legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, boolean.class, int.class);
        int count = 0;
        for (Object recipe : (Collection<?>) registry.getMethod(list).invoke(null)) {
            try {
                var output = cast1710(Declared.publicMethod(recipe.getClass(), "getResult").invoke(recipe), loader);
                var fluid = stack1710(Declared.publicMethod(recipe.getClass(), "getFluid").invoke(recipe));
                if (output == null || fluid == null) continue;
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack cast = null;
                Object match = field(recipe, "cast");
                if (match != null) {
                    List<?> casts = (List<?>) Declared.publicMethod(match.getClass(), "getInputs").invoke(match);
                    if (casts != null && !casts.isEmpty()) cast = cast1710(casts.get(0), loader);
                    if (cast == null) continue; // a cast this game does not have
                }
                boolean consumes = (boolean) Declared.publicMethod(recipe.getClass(), "consumesCast").invoke(recipe);
                int time = (int) Declared.publicMethod(recipe.getClass(), "getTime").invoke(recipe);
                add.invoke(casting, output, fluid, cast, consumes, Math.max(1, time));
                count++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.debug("A casting recipe was not carried over: {}", e.toString());
            }
        }
        return count;
    }

    /**
     * {@code TinkerSmeltery.registerOredictMeltingCasting} for every fluid registered with an ore suffix, also one without a tool material: its ingot, nugget
     * and block are cast from it, at the original's amounts and cooling times. What 1.7.10 already casts or melts stays. It has no plate and gear casts.
     */
    private static int oreShapes(Class<?> registry, ClassLoader loader, Set<String> melted) throws ReflectiveOperationException {
        Map<String, Object> metals = new java.util.LinkedHashMap<>(OredictCasting1122.recorded());
        for (Object integration : (Collection<?>) registry.getMethod("getMaterialIntegrations").invoke(null)) {
            Object suffix = field(integration, "oreSuffix"), fluid = field(integration, "fluid");
            if (suffix != null && fluid != null) metals.putIfAbsent(suffix.toString(), fluid);
        }
        Class<?> tc = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
        Class<?> stack1710 = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, fluid1710 = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack.class;
        Method known = Class.forName("tconstruct.library.crafting.Smeltery", true, loader).getMethod("getSmelteryResult", stack1710);
        Method cooling = Class.forName(API + "library.smeltery.CastingRecipe", true, loader)
                .getMethod("calcCooldownTime", legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid.class, int.class);
        Object[][] shapes = {{"ingot", 144, "getTableCasting"}, {"nugget", 16, "getTableCasting"}, {"block", 1296, "getBasinCasting"}};
        int count = 0;
        for (var metal : metals.entrySet()) {
            var fluid = metal.getValue() instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid f ? fluid1710(f) : null;
            if (fluid == null) continue;
            if (melted.add(metal.getKey())) oreMelting(fluid, metal.getKey(), 0, known);
            for (Object[] shape : shapes) {
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack output = null;
                for (var ore : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(shape[0] + metal.getKey())) if (output == null) output = ore;
                if (output == null) continue;
                output = output.copy();
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$set$stackSize(output, 1);
                if (output.getItemDamage() == 32767) output.setItemDamage(0);
                var cast = shape[0].equals("block") ? null : shape1710((String) shape[0], loader);
                if (cast == null && !shape[0].equals("block")) continue;
                int amount = (Integer) shape[1];
                var poured = new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(fluid, amount);
                Object casting = tc.getMethod((String) shape[2]).invoke(null);
                if (Declared.publicMethod(casting.getClass(), "getCastingRecipe", fluid1710, stack1710).invoke(casting, poured, cast) != null) continue;
                Declared.publicMethod(casting.getClass(), "addCastingRecipe", stack1710, fluid1710, stack1710, boolean.class, int.class)
                        .invoke(casting, output, poured, cast, false, Math.max(1, (int) cooling.invoke(null, metal.getValue(), amount)));
                count++;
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

    static Object field(Object owner, String name) {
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

    /** A stable id for a material name: hashed into 1000-9999, probing past taken ids. */
    static int id(String name, Set<Integer> used) {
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
