package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: every material of Tinkers' Construct 1.7.10 as a 1.12.2 one, so that a 1.12.2 add-on's tool can be
 * made of it. An add-on's own material is the object it registered. A material of 1.7.10 itself is the original 1.12.2 material of the same name when
 * there is one (with the traits and items the original gives it), and gets the 1.7.10 numbers through {@link TinkersStats1710#to1122}: they are what
 * counts, also where 1.12.2 had others.
 */
final class Materials1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final Map<Integer, Object> BY_ID = new ConcurrentHashMap<>();
    private static boolean installed;

    private Materials1122On1710() {}

    /** The 1.12.2 material of a 1.7.10 material id, or null. */
    static Object of(int id) {
        return BY_ID.get(id);
    }

    static Map<Integer, Object> all() {
        return BY_ID;
    }

    static void install(ClassLoader loader) throws ReflectiveOperationException {
        if (installed) return;
        installed = true;
        originalSetup(loader);
        Class<?> registry = Class.forName(API + "library.TinkerRegistry", true, loader);
        Class<?> type = Class.forName(API + "library.materials.Material", true, loader);
        Class<?> statsType = Class.forName(API + "library.materials.IMaterialStats", true, loader);
        Map<String, Object> known = new HashMap<>();
        for (Object m : known(loader)) known.put(key(identifier(m)), m);
        Method addStats = type.getMethod("addStats", statsType);
        var head = Class.forName(API + "library.materials.HeadMaterialStats", true, loader).getConstructor(int.class, float.class, float.class, int.class);
        var handle = Class.forName(API + "library.materials.HandleMaterialStats", true, loader).getConstructor(float.class, int.class);
        var extra = Class.forName(API + "library.materials.ExtraMaterialStats", true, loader).getConstructor(int.class);
        int own = 0, carried = 0;
        for (var e : ((Map<?, ?>) Class.forName("tconstruct.library.TConstructRegistry", true, loader).getField("toolMaterials").get(null)).entrySet()) {
            int id = ((Number) e.getKey()).intValue();
            Object material = ToolStandIns1122.carriedMaterial(id);
            if (material != null) {
                BY_ID.put(id, material);
                carried++;
                continue;
            }
            Object old = e.getValue();
            String name = String.valueOf(Tinkers1122On1710.field(old, "materialName"));
            material = known.get(key(name));
            if (material == null) {
                material = type.getConstructor(String.class, int.class).newInstance(key(name), (Integer) Tinkers1122On1710.field(old, "primaryColor") & 0xFFFFFF);
                known.put(key(name), material);
            }
            var s = TinkersStats1710.to1122(numbers(old));
            addStats.invoke(material, head.newInstance(s.durability(), s.miningSpeed(), s.attack(), s.harvestLevel()));
            addStats.invoke(material, handle.newInstance(s.handleModifier(), s.handleDurability()));
            addStats.invoke(material, extra.newInstance(s.extraDurability()));
            register(registry, type, material);
            BY_ID.put(id, material);
            own++;
        }
        LOG.info("1.12.2 add-ons' tools can be made of {} materials of Tinkers 1.7.10 and {} add-on materials", own, carried);
    }

    static void put(int id, Object material) {
        BY_ID.put(id, material);
    }

    /** The original's own materials, registered or not, and then the add-ons'. */
    static List<Object> known(ClassLoader loader) throws ReflectiveOperationException {
        List<Object> known = new ArrayList<>(originals(loader));
        for (Object m : (Collection<?>) Class.forName(API + "library.TinkerRegistry", true, loader).getMethod("getAllMaterials").invoke(null))
            if (!known.contains(m)) known.add(m);
        return known;
    }

    /** The materials 1.12.2 Tinkers' Construct brings itself. */
    static java.util.Set<Object> originals(ClassLoader loader) throws ReflectiveOperationException {
        java.util.Set<Object> known = new java.util.LinkedHashSet<>();
        for (var f : Class.forName(API + "tools.TinkerMaterials", true, loader).getDeclaredFields()) {
            if (!f.getType().getSimpleName().equals("Material") || !Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            if (f.get(null) != null) known.add(f.get(null));
        }
        return known;
    }

    /** A tool's tag names its materials, so each must be in the 1.12.2 registry. */
    static void register(Class<?> registry, Class<?> type, Object material) throws ReflectiveOperationException {
        if (!((Collection<?>) registry.getMethod("getAllMaterials").invoke(null)).contains(material)) {
            Tinkers1122On1710.asOriginal(() -> registry.getMethod("addMaterial", type).invoke(null, material));
        }
        type.getMethod("setVisible").invoke(material);
    }

    static TinkersStats1710.Stats1710 numbers(Object material1710) {
        return new TinkersStats1710.Stats1710((Integer) Tinkers1122On1710.field(material1710, "harvestLevel"), (Integer) Tinkers1122On1710.field(material1710, "durability"),
                (Integer) Tinkers1122On1710.field(material1710, "miningspeed"), (Integer) Tinkers1122On1710.field(material1710, "attack"),
                (Float) Tinkers1122On1710.field(material1710, "handleModifier"));
    }

    /** The original's own code gives its materials their repair items and traits; its content module, which called it, is stripped. */
    private static void originalSetup(ClassLoader loader) {
        try {
            Class<?> materials = Class.forName(API + "tools.TinkerMaterials", true, loader);
            for (Method m : materials.getMethods())
                if (m.getName().equals("setupMaterials") && m.getParameterCount() == 1) m.invoke(materials.getConstructor().newInstance(), new Object[] {null});
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("The original 1.12.2 materials have no repair items or traits", e.getCause() == null ? e : e.getCause());
        }
    }

    /**
     * The original modifiers' items that its stripped content module would have made, from the 1.7.10 mod's item of the same use. The 1.12.2 expanders
     * have no 1.7.10 item.
     */
    static void modifierItems(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> tools = Class.forName("tconstruct.tools.TinkerTools", true, loader);
        Class<?> modifiers = Class.forName(API + "tools.TinkerModifiers", true, loader);
        // items made of a stack the module never filled in match every empty slot
        for (var f : modifiers.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            f.setAccessible(true);
            Object items = f.get(null) == null ? null : Tinkers1122On1710.field(f.get(null), "items");
            if (!(items instanceof Collection<?> matches)) continue;
            for (Object match : new ArrayList<>(matches)) {
                List<?> inputs = (List<?>) Declared.publicMethod(match.getClass(), "getInputs").invoke(match);
                boolean real = false;
                for (Object s : inputs) real |= s instanceof ItemStack stack && !stack.isEmpty();
                if (!real && match.getClass().getSimpleName().equals("Item")) matches.remove(match);
            }
        }
        item(modifiers, "modMendingMoss", tools, "materials", 6);
        item(modifiers, "modNecrotic", tools, "materials", 8);
        item(modifiers, "modSilktouch", tools, "materials", 26);
        item(modifiers, "modReinforced", tools, "largePlate", 6);
        item(modifiers, "modCreative", tools, "creativeModifier", 0);
    }

    private static void item(Class<?> modifiers, String modifier, Class<?> tools, String field, int meta) {
        try {
            var f = modifiers.getDeclaredField(modifier);
            f.setAccessible(true);
            if (!(tools.getField(field).get(null) instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item) || f.get(null) == null) return;
            var stack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(
                    new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta).mcc$modern());
            if (!stack.isEmpty()) Declared.publicMethod(f.get(null).getClass(), "addItem", ItemStack.class, int.class, int.class).invoke(f.get(null), stack, 1, 1);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("The 1.12.2 modifier {} has no item on Tinkers 1.7.10", modifier, e.getCause() == null ? e : e.getCause());
        }
    }

    static String identifier(Object material) {
        return String.valueOf(Tinkers1122On1710.field(material, "identifier"));
    }

    static String key(String name) {
        return name == null ? "" : name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
