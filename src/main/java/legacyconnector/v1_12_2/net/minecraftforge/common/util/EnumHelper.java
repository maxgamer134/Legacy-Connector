package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;

/**
 * Forge's runtime enum extension; see {@link org.kylebeep.legacyconnector.core.LegacyEnums}. Has Forge 1.12.2's members, private ones
 * included (mods reach them by reflection); the JDK 8 {@code sun.reflect} objects in the private fields are stand-ins with the same method
 * shapes. Not here: {@code addDoor}
 * (the stronghold door enum is not part of the layer's legacy API).
 */
public class EnumHelper {
    private static Object reflectionFactory = null;
    private static java.lang.reflect.Method newConstructorAccessor = null;
    private static java.lang.reflect.Method newInstance = null;
    private static java.lang.reflect.Method newFieldAccessor = null;
    private static java.lang.reflect.Method fieldAccessorSet = null;
    private static boolean isSetup = false;

    /** Forge's table of {enum, constructor parameter types...} for {@link #addEnum(Class[][], Class, String, Object...)}. */
    private static Class<?>[][] commonTypes = {
        {legacyconnector.v1_12_2.net.minecraft.item.EnumAction.class},
        {ItemArmor.ArmorMaterial.class, String.class, int.class, int[].class, int.class, SoundEvent.class, float.class},
        {legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.EnumArt.class, String.class, int.class, int.class, int.class, int.class},
        {legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.class},
        {legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType.class, Class.class, int.class,
                legacyconnector.v1_12_2.net.minecraft.block.material.Material.class, boolean.class, boolean.class},
        {legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.class, com.google.common.base.Predicate.class},
        {legacyconnector.v1_12_2.net.minecraft.block.BlockPressurePlate.Sensitivity.class},
        {legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.class},
        {legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.class, int.class},
        {legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.SleepResult.class},
        {Item.ToolMaterial.class, int.class, int.class, float.class, float.class, int.class},
        {legacyconnector.v1_12_2.net.minecraft.item.EnumRarity.class, legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.class, String.class},
        {legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType.class, String.class, int.class},
        {legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType.class, java.util.function.BiPredicate.class}
    };

    public static ItemArmor.ArmorMaterial addArmorMaterial(String name, String textureName, int durability, int[] reductionAmounts, int enchantability,
            SoundEvent soundOnEquip, float toughness) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(ItemArmor.ArmorMaterial.class, name,
                new Class<?>[] {String.class, int.class, int[].class, int.class, SoundEvent.class, float.class},
                new Object[] {textureName == null ? name : textureName, durability, reductionAmounts, enchantability, soundOnEquip, toughness});
    }

    /** 1.9's form before 1.9.4 added the toughness. */
    public static ItemArmor.ArmorMaterial addArmorMaterial(String name, String textureName, int durability, int[] reductionAmounts, int enchantability,
            SoundEvent soundOnEquip) {
        return addArmorMaterial(name, textureName, durability, reductionAmounts, enchantability, soundOnEquip, 0.0F);
    }

    /** 1.8's form (no sound, no toughness; the reduction amounts run helmet to boots, 1.9 reversed them). */
    public static ItemArmor.ArmorMaterial addArmorMaterial(String name, String textureName, int durability, int[] reductionAmounts, int enchantability) {
        int[] reversed = new int[reductionAmounts.length];
        for (int i = 0; i < reversed.length; i++) reversed[i] = reductionAmounts[reductionAmounts.length - 1 - i];
        return addArmorMaterial(name, textureName, durability, reversed, enchantability,
                legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, 0.0F);
    }

    public static Item.ToolMaterial addToolMaterial(String name, int harvestLevel, int maxUses, float efficiency, float damage, int enchantability) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(Item.ToolMaterial.class, name,
                new Class<?>[] {int.class, int.class, float.class, float.class, int.class},
                new Object[] {harvestLevel, maxUses, efficiency, damage, enchantability});
    }

    public static legacyconnector.v1_12_2.net.minecraft.item.EnumRarity addRarity(String name, legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting color, String displayName) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.item.EnumRarity.class, name,
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.class, String.class}, new Object[] {color, displayName});
    }

    public static legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType addEnchantmentType(String name, com.google.common.base.Predicate<Item> test) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType.class, name,
                new Class<?>[] {com.google.common.base.Predicate.class}, new Object[] {test});
    }

    /**
     * A new creature type (a spawn group with its own cap): {@code creatureClass} is what counts toward the cap. The modern game spawns
     * by its own categories, so creatures of an added type are counted as the type's legacy class says.
     */
    public static legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType addCreatureType(String name, Class<?> typeClass, int maxNumber,
            legacyconnector.v1_12_2.net.minecraft.block.material.Material material, boolean peaceful, boolean animal) {
        var type = org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType.class, name,
                new Class<?>[] {int.class, boolean.class, boolean.class}, new Object[] {maxNumber, peaceful, animal});
        legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType.mcc$setCreatureClass(type, typeClass);
        return type;
    }

    /** A new use animation (mods' own item actions; the modern game shows it as no animation unless the mod renders one itself). */
    /** A new creature attribute (undead, arthropod, ...): only its identity matters, enchantments compare against vanilla's. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute addCreatureAttribute(String name) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.class, name,
                new Class<?>[0], new Object[0]);
    }

    public static legacyconnector.v1_12_2.net.minecraft.item.EnumAction addAction(String name) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.item.EnumAction.class, name, new Class<?>[0], new Object[0]);
    }

    /** A new pressure plate sensitivity (mods that add one count the entities on their plate themselves). */
    public static legacyconnector.v1_12_2.net.minecraft.block.BlockPressurePlate.Sensitivity addSensitivity(String name) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.block.BlockPressurePlate.Sensitivity.class, name,
                new Class<?>[0], new Object[0]);
    }

    /** Adds a horse armour tier: {@code texture} is the resource path of its layer texture, every added tier has the hash "forge" (as Forge's constructor gave it). */
    public static legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType addHorseArmor(String name, String texture, int armorStrength) {
        return addEnum(legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType.class, name, armorStrength, name, "forge", texture);
    }

    /** Adds a spawn placement type whose rule is the given test (mobs placed this way spawn where it holds). */
    public static legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType addSpawnPlacementType(String name,
            java.util.function.BiPredicate<legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos> predicate) {
        return addEnum(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType.class, name, predicate);
    }

    /** Adds a painting art (title, size and texture offset in pixels); the painting view finds it by its title. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.EnumArt addArt(String name, String tile, int sizeX, int sizeY, int offsetX, int offsetY) {
        return addEnum(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.EnumArt.class, name, tile, sizeX, sizeY, offsetX, offsetY);
    }

    /** A new ray trace hit kind (mods that return it from their own ray traces handle it themselves; vanilla code ignores unknown kinds). */
    public static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type addMovingObjectType(String name) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.class, name,
                new Class<?>[0], new Object[0]);
    }

    /** A new light kind: as in 1.12.2, reading it from the world gives its default level (only sky and block light are stored). */
    public static legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock addSkyBlock(String name, int lightValue) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.class, name,
                new Class<?>[] {int.class}, new Object[] {lightValue});
    }

    /** A new sleep result: the mod returns it from its own sleep checks (a player-sleep event handler) and reads it back. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.SleepResult addStatus(String name) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.SleepResult.class, name,
                new Class<?>[0], new Object[0]);
    }

    /**
     * Checks at start-up that {@code enumType} can take new constants built by the constructor with these extra parameter types (Forge
     * prepends the name and ordinal); throws when it cannot, as Forge did, so a mod's own early check fails where it did before.
     */
    public static void testEnum(Class<? extends Enum<?>> enumType, Class<?>[] paramTypes) {
        Class<?>[] extra = paramTypes == null ? new Class<?>[0] : paramTypes;
        try {
            // a shim tier that is a class (tool and armour materials, ...) is built from (name, extra...): no ordinal
            boolean real = enumType.isEnum();
            Class<?>[] all = new Class<?>[extra.length + (real ? 2 : 1)];
            all[0] = String.class;
            if (real) all[1] = int.class;
            System.arraycopy(extra, 0, all, real ? 2 : 1, extra.length);
            enumType.getDeclaredConstructor(all);
        } catch (NoSuchMethodException | RuntimeException e) {
            throw new legacyconnector.v1_12_2.net.minecraftforge.fml.common.EnhancedRuntimeException(
                    "Could not find constructor for Enum " + enumType.getName(), e) {
                @Override
                protected void printStackTrace(WrappedPrintStream stream) {
                    stream.println("Target Arguments:");
                    stream.println("    java.lang.String, int" + names(extra));
                    stream.println("Found Constructors:");
                    for (java.lang.reflect.Constructor<?> c : enumType.getDeclaredConstructors()) stream.println("    " + names(c.getParameterTypes()).replaceFirst("^, ", ""));
                }
            };
        }
    }

    private static String names(Class<?>[] types) {
        StringBuilder b = new StringBuilder();
        for (Class<?> t : types) b.append(", ").append(t.getName());
        return b.toString();
    }

    /** Adds a constant to a real enum (a synthesized or the mod's own); parameter types inferred from the values. */
    public static <T extends Enum<?>> T addEnum(Class<T> enumType, String enumName, Object... paramValues) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(enumType, enumName, paramValues);
    }

    public static <T extends Enum<?>> T addEnum(Class<?>[][] map, Class<T> enumType, String enumName, Object... paramValues) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(map, enumType, enumName, paramValues);
    }

    public static <T extends Enum<?>> T addEnum(Class<T> enumType, String enumName, Class<?>[] paramTypes, Object... paramValues) {
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(enumType, enumName, paramTypes, paramValues);
    }

    /** Writes a field even when it is static final; a new {@code $VALUES} also drops the enum's constant caches. */
    public static void setFailsafeFieldValue(java.lang.reflect.Field field, Object target, Object value) throws Exception {
        org.kylebeep.legacyconnector.core.LegacyEnums.setFailsafeFieldValue(field, target, value);
    }

    /** Fills the private fields with the stand-ins of {@code LegacyEnums.ReflectionFactoryStandIn}. */
    private static void setup() {
        if (isSetup) return;
        try {
            reflectionFactory = org.kylebeep.legacyconnector.core.LegacyEnums.ReflectionFactoryStandIn.INSTANCE;
            newConstructorAccessor = org.kylebeep.legacyconnector.core.LegacyEnums.ReflectionFactoryStandIn.class.getMethod("newConstructorAccessor",
                    java.lang.reflect.Constructor.class);
            newInstance = org.kylebeep.legacyconnector.core.LegacyEnums.ConstructorAccessorStandIn.class.getMethod("newInstance", Object[].class);
            newFieldAccessor = org.kylebeep.legacyconnector.core.LegacyEnums.ReflectionFactoryStandIn.class.getMethod("newFieldAccessor",
                    java.lang.reflect.Field.class, boolean.class);
            fieldAccessorSet = org.kylebeep.legacyconnector.core.LegacyEnums.FieldAccessorStandIn.class.getMethod("set", Object.class, Object.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        isSetup = true;
    }

    /** Returns a stand-in whose {@code newInstance(Object[])} runs the constructor {@code (String, int, additionalParameterTypes...)}. */
    private static Object getConstructorAccessor(Class<?> enumClass, Class<?>[] additionalParameterTypes) throws Exception {
        return org.kylebeep.legacyconnector.core.LegacyEnums.constructorAccessor(enumClass, additionalParameterTypes);
    }

    /** A new constant with this name and ordinal; NOT added to {@code values()}. */
    private static <T extends Enum<?>> T makeEnum(Class<T> enumClass, String value, int ordinal, Class<?>[] additionalTypes, Object[] additionalValues)
            throws Exception {
        return org.kylebeep.legacyconnector.core.LegacyEnums.make(enumClass, value, ordinal, additionalTypes, additionalValues);
    }

    private static void blankField(Class<?> enumClass, String fieldName) throws Exception {
        org.kylebeep.legacyconnector.core.LegacyEnums.blankClassField(enumClass, fieldName);
    }

    private static void cleanEnumCache(Class<?> enumClass) throws Exception {
        org.kylebeep.legacyconnector.core.LegacyEnums.cleanEnumCache(enumClass);
    }

    /** Forge's worker behind {@link #addEnum(Class, String, Class[], Object...)} and {@link #testEnum}: {@code test} only checks the constructor. */
    private static <T extends Enum<?>> T addEnum(boolean test, Class<T> enumType, String enumName, Class<?>[] paramTypes, Object[] paramValues) {
        if (test) {
            testEnum(enumType, paramTypes);
            return null;
        }
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(enumType, enumName, paramTypes == null ? new Class<?>[0] : paramTypes,
                paramValues == null ? new Object[0] : paramValues);
    }

    static {
        if (!isSetup) setup();
    }
}
