package legacyconnector.v1_20_1;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Item fields of 1.20.1 and older that became default data components in 1.21.1 ({@code Item.maxDamage} is {@code minecraft:max_damage},
 * {@code Item.maxStackSize} is {@code minecraft:max_stack_size}). Mods reach them by reflection ({@code ObfuscationReflectionHelper.findField(Item.class,
 * "f_41371_")}, {@code Item.class.getDeclaredField(...)}) and change an item's durability or stack size; the lookup failed with NoSuchFieldException.
 *
 * <p>A lookup of such a name is answered with a static field of this class (a stand-in: a real {@link Field} of the right type, so the mod's own code
 * keeps working); the translated mod's {@code Field.get/set/getInt/setInt} (rows {@code Early.field*} of {@code forge-call-rewrites.tsv}) see the
 * stand-in and read or write the item's default component instead ({@code org.kylebeep.legacyconnector.v1_20_1.migrate.ItemComponentFields1201}).
 * Every other field behaves exactly as Java reflection does.
 *
 * <p>This class names no Minecraft class (it is reached from {@link Early1201}, which runs while Mixin prepares); owners are compared by name.
 */
public final class ComponentFields1201 {
    private ComponentFields1201() {}

    static final String ITEM = "net.minecraft.world.item.Item";
    public static final String MAX_DAMAGE = "maxDamage";
    public static final String MAX_STACK_SIZE = "maxStackSize";

    /** Stand-in of {@code Item.maxDamage}; its value is never used (reads and writes go to the item's component). */
    @SuppressWarnings("unused")
    private static int maxDamage;
    /** Stand-in of {@code Item.maxStackSize}. */
    @SuppressWarnings("unused")
    private static int maxStackSize;

    /**
     * The stand-in name of field {@code name} of class {@code owner} (a binary name) when 1.21.1 keeps it as a default data component, else null.
     * Mojang names and the SRG names Forge 1.17 to 1.20.1 used (reflection with {@code ObfuscationReflectionHelper}) are both answered.
     */
    public static String standInName(String owner, String name) {
        if (!ITEM.equals(owner) || name == null) return null;
        return switch (name) {
            case "maxDamage", "f_41371_" -> MAX_DAMAGE;
            case "maxStackSize", "f_41370_" -> MAX_STACK_SIZE;
            default -> null;
        };
    }

    /** The stand-in {@link Field} for {@code owner.name}, made accessible, or null when the field is no data component. */
    public static Field find(Class<?> owner, String name) {
        String standIn = owner == null ? null : standInName(owner.getName(), name);
        if (standIn == null) return null;
        try {
            Field f = ComponentFields1201.class.getDeclaredField(standIn);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether {@code field} is one of the stand-ins. */
    public static boolean isStandIn(Field field) {
        return field != null && field.getDeclaringClass() == ComponentFields1201.class;
    }

    /** Smallest and largest stack size of an item: 1.21.1's 99 holds for a size written on one stack, not for an item's own ({@code BigStacks}). */
    static final int MIN_STACK = 1;
    static final int MAX_STACK = 1_000_000_000;

    /**
     * The component changes that the legacy field writes {@code newDamage} / {@code newStack} (null: not written) make on an item whose default
     * components hold {@code curDamage} (null: no {@code max_damage}) and {@code curStack}. The answer maps {@link #MAX_DAMAGE}, {@link #MAX_STACK_SIZE}
     * and {@code "damage"} to the new value, or to null to remove the component.
     *
     * <ul>
     *   <li>max damage above 0 makes the item damageable as {@code Item.Properties.durability} does in 1.21.1: {@code max_damage}, a {@code damage} of 0
     *   when it had none, and a stack size of 1 (1.21.1 rejects an item that is both damageable and stackable: such a stack fails validation);</li>
     *   <li>max damage 0 or less (1.20.1: not damageable) removes {@code max_damage} and {@code damage};</li>
     *   <li>the stack size is at least 1 and is kept at 1 on a damageable item.</li>
     * </ul>
     */
    public static Map<String, Integer> resolve(Integer curDamage, int curStack, boolean hasDamage, Integer newDamage, Integer newStack) {
        Map<String, Integer> out = new LinkedHashMap<>();
        boolean damageable = curDamage != null && curDamage > 0;
        int stack = curStack;
        if (newDamage != null) {
            if (newDamage > 0) {
                out.put(MAX_DAMAGE, newDamage);
                if (!hasDamage) out.put("damage", 0);
                damageable = true;
                if (stack != 1) {
                    out.put(MAX_STACK_SIZE, 1);
                    stack = 1;
                }
            } else {
                if (curDamage != null) out.put(MAX_DAMAGE, null);
                if (hasDamage) out.put("damage", null);
                damageable = false;
            }
        }
        if (newStack != null) {
            int clamped = Math.max(MIN_STACK, Math.min(MAX_STACK, newStack));
            if (damageable) clamped = 1;
            if (clamped != stack || out.containsKey(MAX_STACK_SIZE)) out.put(MAX_STACK_SIZE, clamped);
        }
        return out;
    }
}
