package legacyconnector.v1_7_10.net.minecraftforge.common.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.EnumAction;
import legacyconnector.v1_7_10.net.minecraft.item.EnumRarity;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureStrongholdPieces;
import org.kylepitcock.legacyconnector.core.LegacyEnums;

/**
 * Forge's runtime enum extension; see {@link LegacyEnums}. Has Forge 1.7.10's members, private ones included (mods reach them by
 * reflection); the JDK 8 {@code sun.reflect} objects in the private fields are stand-ins with the same method shapes.
 */
public class EnumHelper {
    private static Object reflectionFactory = null;
    private static Method newConstructorAccessor = null;
    private static Method newInstance = null;
    private static Method newFieldAccessor = null;
    private static Method fieldAccessorSet = null;
    private static boolean isSetup = false;

    /** Forge's table of {enum, constructor parameter types...} for {@link #addEnum(Class[][], Class, String, Object...)}. */
    @SuppressWarnings("rawtypes")
    private static Class[][] commonTypes = {
        {EnumAction.class},
        {ItemArmor.ArmorMaterial.class, int.class, int[].class, int.class},
        {EntityPainting.EnumArt.class, String.class, int.class, int.class, int.class, int.class},
        {EnumCreatureAttribute.class},
        {EnumCreatureType.class, Class.class, int.class, Material.class, boolean.class, boolean.class},
        {StructureStrongholdPieces.Stronghold.Door.class},
        {EnumEnchantmentType.class},
        {Entity.EnumEntitySize.class},
        {BlockPressurePlate.Sensitivity.class},
        {MovingObjectPosition.MovingObjectType.class},
        {EnumSkyBlock.class, int.class},
        {EntityPlayer.EnumStatus.class},
        {Item.ToolMaterial.class, int.class, int.class, float.class, float.class, int.class},
        {EnumRarity.class, EnumChatFormatting.class, String.class}
    };

    public EnumHelper() {}

    public static EnumAction addAction(String name) {
        return addEnum(EnumAction.class, name);
    }

    public static ItemArmor.ArmorMaterial addArmorMaterial(String name, int durability, int[] reductionAmounts, int enchantability) {
        return addEnum(ItemArmor.ArmorMaterial.class, name, new Class<?>[] {int.class, int[].class, int.class},
                new Object[] {durability, reductionAmounts, enchantability});
    }

    public static EntityPainting.EnumArt addArt(String name, String tile, int sizeX, int sizeY, int offsetX, int offsetY) {
        return addEnum(EntityPainting.EnumArt.class, name, new Class<?>[] {String.class, int.class, int.class, int.class, int.class},
                new Object[] {tile, sizeX, sizeY, offsetX, offsetY});
    }

    /** Forge 1.6.4: a new creature attribute. */
    public static EnumCreatureAttribute addCreatureAttribute(String name) {
        return addEnum(EnumCreatureAttribute.class, name);
    }

    /** A new spawn category; it spawns under the modern monster/creature category by its peaceful flag. */
    public static EnumCreatureType addCreatureType(String name, Class<?> typeClass, int maxNumber, Material material, boolean peaceful, boolean animal) {
        return addEnum(EnumCreatureType.class, name,
                new Class<?>[] {int.class, boolean.class, boolean.class, net.minecraft.world.entity.MobCategory.class, Class.class, Material.class},
                new Object[] {maxNumber, peaceful, animal,
                        peaceful ? net.minecraft.world.entity.MobCategory.CREATURE : net.minecraft.world.entity.MobCategory.MONSTER, typeClass, material});
    }

    public static StructureStrongholdPieces.Stronghold.Door addDoor(String name) {
        return addEnum(StructureStrongholdPieces.Stronghold.Door.class, name);
    }

    public static EnumEnchantmentType addEnchantmentType(String name) {
        return addEnum(EnumEnchantmentType.class, name);
    }

    public static Entity.EnumEntitySize addEntitySize(String name) {
        return addEnum(Entity.EnumEntitySize.class, name);
    }

    public static BlockPressurePlate.Sensitivity addSensitivity(String name) {
        return addEnum(BlockPressurePlate.Sensitivity.class, name);
    }

    public static MovingObjectPosition.MovingObjectType addMovingObjectType(String name) {
        return addEnum(MovingObjectPosition.MovingObjectType.class, name);
    }

    public static EnumSkyBlock addSkyBlock(String name, int lightValue) {
        return addEnum(EnumSkyBlock.class, name, new Class<?>[] {int.class}, new Object[] {lightValue});
    }

    public static EntityPlayer.EnumStatus addStatus(String name) {
        return addEnum(EntityPlayer.EnumStatus.class, name);
    }

    public static Item.ToolMaterial addToolMaterial(String name, int harvestLevel, int maxUses, float efficiency, float damage, int enchantability) {
        return addEnum(Item.ToolMaterial.class, name, new Class<?>[] {int.class, int.class, float.class, float.class, int.class},
                new Object[] {harvestLevel, maxUses, efficiency, damage, enchantability});
    }

    /** Forge 1.5.2 and 1.6.4: the damage is an int. */
    public static Item.ToolMaterial addToolMaterial(String name, int harvestLevel, int maxUses, float efficiency, int damage, int enchantability) {
        return addToolMaterial(name, harvestLevel, maxUses, efficiency, (float) damage, enchantability);
    }

    public static EnumRarity addRarity(String name, EnumChatFormatting color, String displayName) {
        return addEnum(EnumRarity.class, name, new Class<?>[] {EnumChatFormatting.class, String.class}, new Object[] {color, displayName});
    }

    /** Fills the private fields with the stand-ins of {@link LegacyEnums.ReflectionFactoryStandIn}. */
    private static void setup() {
        if (isSetup) return;
        try {
            reflectionFactory = LegacyEnums.ReflectionFactoryStandIn.INSTANCE;
            newConstructorAccessor = LegacyEnums.ReflectionFactoryStandIn.class.getMethod("newConstructorAccessor", Constructor.class);
            newInstance = LegacyEnums.ConstructorAccessorStandIn.class.getMethod("newInstance", Object[].class);
            newFieldAccessor = LegacyEnums.ReflectionFactoryStandIn.class.getMethod("newFieldAccessor", Field.class, boolean.class);
            fieldAccessorSet = LegacyEnums.FieldAccessorStandIn.class.getMethod("set", Object.class, Object.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        isSetup = true;
    }

    /** Returns a stand-in whose {@code newInstance(Object[])} runs the constructor {@code (String, int, additionalParameterTypes...)}. */
    private static Object getConstructorAccessor(Class<?> enumClass, Class<?>[] additionalParameterTypes) throws Exception {
        return LegacyEnums.constructorAccessor(enumClass, additionalParameterTypes);
    }

    /** A new constant with this name and ordinal; NOT added to {@code values()}. */
    private static <T extends Enum<?>> T makeEnum(Class<T> enumClass, String value, int ordinal, Class<?>[] additionalTypes, Object[] additionalValues)
            throws Exception {
        return LegacyEnums.make(enumClass, value, ordinal, additionalTypes, additionalValues);
    }

    /** Writes a field even when it is static final; a new {@code $VALUES} also drops the enum's constant caches. */
    public static void setFailsafeFieldValue(Field field, Object target, Object value) throws Exception {
        LegacyEnums.setFailsafeFieldValue(field, target, value);
    }

    private static void blankField(Class<?> enumClass, String fieldName) throws Exception {
        LegacyEnums.blankClassField(enumClass, fieldName);
    }

    private static void cleanEnumCache(Class<?> enumClass) throws Exception {
        LegacyEnums.cleanEnumCache(enumClass);
    }

    /** Parameter types inferred from the values (boxed types matched against primitive constructor parameters), not only {@code commonTypes}. */
    public static <T extends Enum<?>> T addEnum(Class<T> enumType, String enumName, Object... paramValues) {
        return LegacyEnums.add(enumType, enumName, paramValues);
    }

    @SuppressWarnings("rawtypes")
    public static <T extends Enum<?>> T addEnum(Class[][] map, Class<T> enumType, String enumName, Object... paramValues) {
        return LegacyEnums.add(map, enumType, enumName, paramValues);
    }

    public static <T extends Enum<?>> T addEnum(Class<T> enumType, String enumName, Class<?>[] paramTypes, Object[] paramValues) {
        return LegacyEnums.add(enumType, enumName, paramTypes, paramValues);
    }

    static {
        if (!isSetup) setup();
    }
}
