package org.kylebeep.legacyconnector.compat.tinkers;

import com.google.common.collect.ImmutableList;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StackView1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: what 1.12.2 code sees when it holds a tool of Tinkers' Construct 1.7.10. Each 1.7.10 tool item
 * gets an instance of the 1.12.2 tool class of its kind (a 1.7.10 hammer is the original {@code Hammer}), so the {@code ToolCore} checks, categories
 * and helpers of the 1.12.2 API and of its add-ons answer for it. The 1.7.10 tool stays the item in the game: durability, damage, speed and
 * free modifiers are read from and written to its {@code InfiTool} tag ({@link ToolStats1710}).
 *
 * <p>A tool with a material that came from a 1.12.2 add-on also gets the 1.12.2 lists of traits and modifiers, made by the original
 * {@code ToolBuilder.addTrait} and {@code TinkerEvent.OnItemBuilding} the first time the tool is seen. Other tools keep exactly the data they have.
 */
final class ToolStandIns1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final String TRAITS = "Traits";

    /** 1.7.10 tool class (simple name, its own or a superclass's) to the 1.12.2 tool class of that kind. */
    private static final Map<String, String> KINDS = Map.ofEntries(
            Map.entry("Pickaxe", "tools.tools.Pickaxe"), Map.entry("Shovel", "tools.tools.Shovel"), Map.entry("Hatchet", "tools.tools.Hatchet"),
            Map.entry("Mattock", "tools.tools.Mattock"), Map.entry("Scythe", "tools.tools.Scythe"), Map.entry("LumberAxe", "tools.tools.LumberAxe"),
            Map.entry("Excavator", "tools.tools.Excavator"), Map.entry("Hammer", "tools.tools.Hammer"),
            Map.entry("Broadsword", "tools.melee.item.BroadSword"), Map.entry("Longsword", "tools.melee.item.LongSword"),
            Map.entry("Rapier", "tools.melee.item.Rapier"), Map.entry("FryingPan", "tools.melee.item.FryPan"),
            Map.entry("BattleSign", "tools.melee.item.BattleSign"), Map.entry("Cleaver", "tools.melee.item.Cleaver"),
            Map.entry("Battleaxe", "tools.melee.item.BattleAxe"),
            Map.entry("ShortBow", "tools.ranged.item.ShortBow"), Map.entry("Shortbow", "tools.ranged.item.ShortBow"),
            Map.entry("LongBow", "tools.ranged.item.LongBow"), Map.entry("Crossbow", "tools.ranged.item.CrossBow"),
            Map.entry("ArrowAmmo", "tools.ranged.item.Arrow"), Map.entry("BoltAmmo", "tools.ranged.item.Bolt"),
            Map.entry("Shuriken", "tools.ranged.item.Shuriken"),
            // no 1.12.2 tool of that name: the plainest one of the kind
            Map.entry("Weapon", "tools.melee.item.BroadSword"), Map.entry("DualHarvestTool", "tools.tools.Mattock"),
            Map.entry("HarvestTool", "tools.tools.Pickaxe"), Map.entry("ProjectileWeapon", "tools.ranged.item.ShortBow"),
            Map.entry("AmmoWeapon", "tools.ranged.item.Shuriken"), Map.entry("AmmoItem", "tools.ranged.item.Arrow"),
            Map.entry("ToolCore", "tools.tools.Pickaxe"));

    private static final Set<String> SIMILAR = Set.of("Weapon", "DualHarvestTool", "HarvestTool", "ProjectileWeapon", "AmmoWeapon", "AmmoItem", "ToolCore");

    /** 1.7.10 material id to the 1.12.2 material it was made from (add-ons' materials only). */
    private static final Map<Integer, Object> MATERIALS = new ConcurrentHashMap<>();
    private static final Set<Integer> TRAITS_ONLY = ConcurrentHashMap.newKeySet();
    /** The 1.12.2 tool objects made here. */
    private static final Set<Object> TOOLS = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private static Method addTrait, fireEvent, setCategories, getCategories, traitsForStats;

    private ToolStandIns1122() {}

    static void material(int id, Object material) {
        MATERIALS.put(id, material);
    }

    /** A material of 1.7.10 itself that an add-on also has: only its traits come from the add-on. The first add-on's counts. */
    static void traitsOnly(int id, Object material) {
        if (MATERIALS.putIfAbsent(id, material) == null) TRAITS_ONLY.add(id);
    }

    /** The add-on's material behind a 1.7.10 material id, or null for a material of 1.7.10 itself. */
    static Object carriedMaterial(int id) {
        return TRAITS_ONLY.contains(id) ? null : MATERIALS.get(id);
    }

    /** Whether one of the parts of {@code tool1710} is made of an add-on's material. */
    static boolean carried(CompoundTag infi, Object tool1710) {
        for (String slot : new String[] {"Head", "Handle", "Accessory", "Extra"}) {
            if (statTypes(slot, tool1710).isEmpty()) continue; // a number of another list
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(infi, slot, Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) && MATERIALS.containsKey(infi.getIntOr(slot, 0))) return true;
        }
        return false;
    }

    static boolean isStandIn(Object tool) {
        return TOOLS.contains(tool);
    }

    /** Makes the stand-ins; the 1.7.10 items must have their modern items. @return how many tools have one */
    static int install(ClassLoader loader) throws ReflectiveOperationException {
        if (MATERIALS.isEmpty() && Tools1122On1710.tools().isEmpty()) return 0;
        parts(loader);
        Class<?> toolBuilder = Class.forName(API + "library.utils.ToolBuilder", true, loader);
        Class<?> trait = Class.forName(API + "library.traits.ITrait", true, loader);
        Class<?> tinkersItem = Class.forName(API + "library.tinkering.TinkersItem", true, loader);
        Class<?> category = Class.forName(API + "library.tinkering.Category", true, loader);
        addTrait = toolBuilder.getMethod("addTrait", NBTTagCompound.class, trait, int.class);
        fireEvent = Class.forName(API + "library.events.TinkerEvent$OnItemBuilding", true, loader)
                .getMethod("fireEvent", NBTTagCompound.class, ImmutableList.class, tinkersItem);
        setCategories = Class.forName(API + "library.utils.TagUtil", true, loader).getMethod("setCategories", NBTTagCompound.class, category.arrayType());
        getCategories = tinkersItem.getDeclaredMethod("getCategories");
        getCategories.setAccessible(true);
        traitsForStats = Class.forName(API + "library.materials.Material", true, loader).getMethod("getAllTraitsForStats", String.class);

        Class<?> toolCore = Class.forName("tconstruct.library.tools.ToolCore", true, loader);
        Set<Object> known = new HashSet<>();
        Collection<?> registered = (Collection<?>) Class.forName(API + "library.TinkerRegistry", true, loader).getMethod("getTools").invoke(null);
        for (Object t : registered) known.add(t.getClass());
        int count = 0;
        for (var modern : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.legacyItemOf(new net.minecraft.world.item.ItemStack(modern));
            if (!toolCore.isInstance(legacy)) continue;
            String kind = kind(legacy.getClass());
            try {
                Class<?> type = Class.forName(API + kind, true, loader);
                Constructor<?> make = type.getConstructor();
                Item stand = (Item) make.newInstance();
                TOOLS.add(stand);
                // the original registers itself in its constructor: one tool of a class is what an add-on looping over them expects
                if (!known.add(type)) remove(loader, stand);
                var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern);
                stand.setRegistryName(key.getNamespace(), key.getPath());
                stand.mcc$stackView = new View(stand, legacy);
                Vanilla1122.aliasItem(stand, modern);
                count++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("No 1.12.2 stand-in for the 1.7.10 tool {} ({}): {}", legacy.getUnlocalizedName(), kind, String.valueOf(e.getCause() == null ? e : e.getCause()));
            }
        }
        return count;
    }

    static String kind(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            String kind = KINDS.get(c.getSimpleName());
            if (kind != null) return kind;
        }
        return KINDS.get("ToolCore");
    }

    /** The name 1.12.2's models give the tool of this kind, or null when 1.12.2 has only a similar one. */
    static String pictureKind(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            String kind = KINDS.get(c.getSimpleName());
            if (kind == null) continue;
            return SIMILAR.contains(c.getSimpleName()) ? null : kind.substring(kind.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
        }
        return null;
    }

    private static void remove(ClassLoader loader, Object tool) throws ReflectiveOperationException {
        var f = Class.forName(API + "library.TinkerRegistry", true, loader).getDeclaredField("tools");
        f.setAccessible(true);
        if (f.get(null) instanceof Set<?> set) set.remove(tool);
    }

    /**
     * The 1.12.2 tool parts the tool classes are built from, made by the original registration code with a registry that takes nothing: they are
     * only names for the 1.7.10 parts, not items of their own.
     */
    static void parts(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> tools = Class.forName(API + "tools.TinkerTools", true, loader);
        if (tools.getField("pickHead").get(null) != null) return;
        Object registry = Proxy.newProxyInstance(ToolStandIns1122.class.getClassLoader(), new Class<?>[] {IForgeRegistry.class}, (proxy, method, args) -> {
            if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            if (method.getName().equals("equals")) return proxy == args[0];
            Class<?> type = method.getReturnType();
            return type == boolean.class ? Boolean.FALSE : Collection.class.isAssignableFrom(type) && type.isAssignableFrom(List.class) ? List.of() : null;
        });
        Method register = tools.getDeclaredMethod("registerToolParts", IForgeRegistry.class);
        register.setAccessible(true);
        register.invoke(tools.getConstructor().newInstance(), registry);
        // add-ons put their parts' stencils on it (OwnParts1122On1710 makes the patterns that work here)
        var pattern = tools.getField("pattern");
        if (pattern.get(null) == null) pattern.set(null, Class.forName(API + "library.tools.Pattern", true, loader).getConstructor().newInstance());
        modifiers(loader);
    }

    /** The modifiers 1.12.2 Tinkers' Construct brings itself, by identifier. A 1.7.10 tool has its own kinds of these and never takes them. */
    static final Set<String> OWN_MODIFIERS = new HashSet<>();

    /**
     * The original's own modifiers, made by its own code: its tool helpers and add-ons read the {@code TinkerModifiers} fields and ask tools for them.
     */
    private static void modifiers(ClassLoader loader) throws ReflectiveOperationException {
        var empty = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        for (var f : Class.forName(API + "shared.TinkerCommons", true, loader).getDeclaredFields()) {
            if (f.getType() != empty.getClass() || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            if (f.get(null) == null) f.set(null, empty); // items of the stripped content module
        }
        Class<?> type = Class.forName(API + "tools.TinkerModifiers", true, loader);
        Method register = type.getDeclaredMethod("registerModifiers");
        register.setAccessible(true);
        register.invoke(type.getConstructor().newInstance());
        for (Object m : (Collection<?>) Class.forName(API + "library.TinkerRegistry", true, loader).getMethod("getAllModifiers").invoke(null))
            OWN_MODIFIERS.add((String) m.getClass().getMethod("getIdentifier").invoke(m));
    }

    /** The 1.12.2 lists for a tool that has none yet. */
    private static void build(CompoundTag tag, Item stand, Object tool1710) throws ReflectiveOperationException {
        CompoundTag infi = tag.getCompoundOrEmpty(ToolStats1710.INFI);
        ToolStats1710.show(tag);
        Class<?> itemClass = stand.getClass();
        List<Object> materials = new ArrayList<>();
        Object unknown = Class.forName(API + "library.materials.Material", true, itemClass.getClassLoader()).getField("UNKNOWN").get(null);
        var names = new net.minecraft.nbt.ListTag();
        List<Object[]> traits = new ArrayList<>();
        for (String slot : new String[] {"Handle", "Head", "Accessory", "Extra"}) { // the order of 1.12.2's parts
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(infi, slot, Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) continue;
            List<String> types = statTypes(slot, tool1710);
            Object material = types.isEmpty() ? null : MATERIALS.get(infi.getIntOr(slot, 0));
            materials.add(material == null ? unknown : material);
            names.add(net.minecraft.nbt.StringTag.valueOf(String.valueOf(Tinkers1122On1710.field(material == null ? unknown : material, "identifier"))));
            if (material == null) continue;
            Object color = Tinkers1122On1710.field(material, "materialTextColor");
            Set<Object> once = new java.util.LinkedHashSet<>();
            for (String type : types) once.addAll((Collection<?>) traitsForStats.invoke(material, type));
            for (Object trait : once)
                traits.add(new Object[] {trait, color instanceof Integer c ? c : 0xFFFFFF});
        }
        CompoundTag base = tag.getCompoundOrEmpty("TinkerData");
        base.put("Materials", names);
        if (!base.contains("Modifiers")) base.put("Modifiers", new net.minecraft.nbt.ListTag());
        tag.put("TinkerData", base);
        tag.put("StatsOriginal", tag.getCompoundOrEmpty(ToolStats1710.STATS).copy());
        if (!tag.contains(TRAITS)) tag.put(TRAITS, new net.minecraft.nbt.ListTag());
        NBTTagCompound root = new NBTTagCompound(tag);
        setCategories.invoke(null, root, getCategories.invoke(stand));
        for (Object[] t : traits) addTrait.invoke(null, root, t[0], t[1]);
        fireEvent.invoke(null, root, ImmutableList.copyOf(materials), stand);
    }

    /** Gives a tool that has none its 1.12.2 lists, whatever it is made of. @return its tag, or null when it is no 1.7.10 tool */
    static CompoundTag listed(net.minecraft.world.item.ItemStack tool) {
        var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(tool);
        if (view.isEmpty() || !(view.getItem().mcc$stackView instanceof View v) || view.getTagCompound() == null) return null;
        CompoundTag tag = view.getTagCompound().mcc$modern().copy();
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, ToolStats1710.INFI, Tag.TAG_COMPOUND) || !tag.contains(TRAITS) && !v.start(tag)) return null;
        tool.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag.copy()));
        return tag;
    }

    /**
     * The 1.12.2 stat types of a 1.7.10 part, as the 1.12.2 tool of its kind asks for them; empty for a bowstring, an arrow shaft and a fletching, which
     * are not made of a tool material in 1.7.10: their numbers belong to lists of their own.
     */
    static List<String> statTypes(String slot, Object tool1710) {
        for (Class<?> c = tool1710 == null ? null : tool1710.getClass(); c != null; c = c.getSuperclass()) {
            switch (c.getSimpleName()) {
                case "ArrowAmmo" -> {
                    return slot.equals("Head") ? List.of("head", "projectile") : List.of();
                }
                case "BoltAmmo" -> {
                    return slot.equals("Head") ? List.of("head") : slot.equals("Handle") ? List.of("shaft") : List.of();
                }
                case "ShortBow", "Shortbow", "LongBow" -> {
                    return slot.equals("Handle") ? List.of() : slot.equals("Extra") ? List.of("extra") : List.of("bow", "head");
                }
                case "Crossbow" -> {
                    return slot.equals("Accessory") ? List.of() : slot.equals("Head") ? List.of("bow", "head")
                            : slot.equals("Handle") ? List.of("handle", "extra") : List.of("extra");
                }
                case "Shuriken" -> {
                    return List.of("head", "extra", "projectile");
                }
                case "Javelin", "ThrowingKnife" -> {
                    if (slot.equals("Head")) return List.of("head", "projectile");
                }
                default -> {}
            }
        }
        return List.of(statType(slot, tool1710));
    }

    /** For a tool in the hand: its class says whether an accessory or extra part counts as a head, a handle or neither. */
    private static String statType(String slot, Object tool1710) {
        if (slot.equals("Head")) return "head";
        if (slot.equals("Handle")) return "handle";
        try {
            Object type = tool1710.getClass().getMethod("durabilityType" + slot).invoke(tool1710);
            return Integer.valueOf(2).equals(type) ? "head" : "extra";
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "extra";
        }
    }

    private record View(Item stand, Object tool1710) implements StackView1122 {
        @Override
        public void read(CompoundTag tag) {
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, ToolStats1710.INFI, Tag.TAG_COMPOUND)) return;
            if (tag.contains(TRAITS)) {
                ToolStats1710.show(tag);
                return;
            }
            if (carried(tag.getCompoundOrEmpty(ToolStats1710.INFI), tool1710)) start(tag);
        }

        /** Makes the lists. @return false when that failed */
        boolean start(CompoundTag tag) {
            CompoundTag before = tag.copy();
            try {
                build(tag, stand, tool1710);
                ToolStats1710.keep(tag);
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                if (FAILED.add(String.valueOf(cause))) LOG.warn("The 1.12.2 traits of a 1.7.10 tool could not be worked out; it stays as it is", cause);
                for (String key : new ArrayList<>(tag.keySet())) tag.remove(key);
                tag.merge(before);
                tag.put(TRAITS, new net.minecraft.nbt.ListTag()); // not tried again on every tick
                ToolStats1710.show(tag);
                return false;
            }
        }

        @Override
        public void write(CompoundTag tag) {
            ToolStats1710.keep(tag);
        }

        @Override
        public int damage(CompoundTag tag) {
            return org.kylebeep.legacyconnector.core.OldNbt.contains(tag, ToolStats1710.INFI, Tag.TAG_COMPOUND) ? tag.getCompoundOrEmpty(ToolStats1710.INFI).getIntOr("Damage", 0) : -1;
        }

        @Override
        public boolean setDamage(CompoundTag tag, int damage) {
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, ToolStats1710.INFI, Tag.TAG_COMPOUND)) return false;
            tag.getCompoundOrEmpty(ToolStats1710.INFI).putInt("Damage", damage);
            return true;
        }
    }
}
