package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_20_1.ComponentFields1201;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reflective reads and writes of the item fields that became default data components ({@link ComponentFields1201}: {@code Item.maxDamage},
 * {@code Item.maxStackSize}). A write made while mods load (a mod that scales every tool's durability in its common setup) is kept and becomes the
 * item's default component in {@link ModifyDefaultComponentsEvent}, which NeoForge posts after common setup, the way a native mod changes an item's
 * defaults; a write during that event is applied at once. A read answers the value written last, else the item's component. A write after the default
 * components were built is not applied (logged once per item and field): the items' stacks already share those defaults.
 */
public final class ItemComponentFields1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ItemComponentFields1201");
    /** The values legacy code wrote, by item and stand-in field name, until the default components are built. */
    private static final Map<Item, Map<String, Integer>> PENDING = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile boolean applied;

    private ItemComponentFields1201() {}

    /** {@code Field.get(target)} / {@code getInt} of a stand-in: the item's value of that field, boxed as an int field's value is. */
    public static Object get(Field field, Object target) {
        return getInt(field, target);
    }

    public static int getInt(Field field, Object target) {
        Item item = item(field, target);
        Map<String, Integer> pending = PENDING.get(item);
        Integer written = pending == null ? null : pending.get(field.getName());
        if (written != null) return written;
        DataComponentMap components = item.components();
        return switch (field.getName()) {
            case ComponentFields1201.MAX_DAMAGE -> components.getOrDefault(DataComponents.MAX_DAMAGE, 0);
            case ComponentFields1201.MAX_STACK_SIZE -> components.getOrDefault(DataComponents.MAX_STACK_SIZE, 1);
            default -> throw new IllegalStateException("no component field " + field.getName());
        };
    }

    /** {@code Field.set(target, value)} of a stand-in: as on an int field, a boxed int, short, byte or char is taken, anything else fails. */
    public static void set(Field field, Object target, Object value) {
        int v;
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) v = ((Number) value).intValue();
        else if (value instanceof Character c) v = c;
        else throw new IllegalArgumentException("Can not set int field " + field.getName() + " of " + Item.class.getName() + " to "
                + (value == null ? "null value" : value.getClass().getName()));
        setInt(field, target, v);
    }

    public static void setInt(Field field, Object target, int value) {
        Item item = item(field, target);
        String name = field.getName();
        if (!applied) {
            PENDING.computeIfAbsent(item, k -> new ConcurrentHashMap<>()).put(name, value);
            return;
        }
        if (net.neoforged.neoforge.internal.RegistrationEvents.canModifyComponents()) {
            item.modifyDefaultComponentsFrom(patch(item, name.equals(ComponentFields1201.MAX_DAMAGE) ? value : null,
                    name.equals(ComponentFields1201.MAX_STACK_SIZE) ? value : null));
            return;
        }
        if (WARNED.add(item + "." + name)) {
            LOG.warn("legacy code set {} of {} to {} after the default components were built; the change is not applied", name, item, value);
        }
    }

    /** Mod bus listener of the runtime: every recorded write becomes the item's default components. */
    public static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        applied = true;
        int n = 0;
        for (Map.Entry<Item, Map<String, Integer>> e : PENDING.entrySet()) {
            Item item = e.getKey();
            Map<String, Integer> written = e.getValue();
            DataComponentPatch patch = patch(item, written.get(ComponentFields1201.MAX_DAMAGE), written.get(ComponentFields1201.MAX_STACK_SIZE));
            if (patch.isEmpty()) continue;
            event.modify(item, builder -> copy(patch, builder));
            n++;
        }
        PENDING.clear();
        if (n > 0) LOG.info("{} item(s) took max damage or stack size written by legacy code through reflection", n);
    }

    private static DataComponentPatch patch(Item item, Integer newDamage, Integer newStack) {
        DataComponentMap c = item.components();
        Map<String, Integer> changes = ComponentFields1201.resolve(c.get(DataComponents.MAX_DAMAGE), c.getOrDefault(DataComponents.MAX_STACK_SIZE, 1),
                c.has(DataComponents.DAMAGE), newDamage, newStack);
        DataComponentPatch.Builder b = DataComponentPatch.builder();
        for (Map.Entry<String, Integer> e : changes.entrySet()) {
            DataComponentType<Integer> type = switch (e.getKey()) {
                case ComponentFields1201.MAX_DAMAGE -> DataComponents.MAX_DAMAGE;
                case ComponentFields1201.MAX_STACK_SIZE -> DataComponents.MAX_STACK_SIZE;
                default -> DataComponents.DAMAGE;
            };
            if (e.getValue() == null) b.remove(type);
            else b.set(type, e.getValue());
        }
        return b.build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void copy(DataComponentPatch patch, DataComponentPatch.Builder builder) {
        for (Map.Entry<DataComponentType<?>, java.util.Optional<?>> e : patch.entrySet()) {
            if (e.getValue().isPresent()) builder.set((DataComponentType) e.getKey(), e.getValue().get());
            else builder.remove(e.getKey());
        }
    }

    /** The receiver as {@code Field.get/set} checks it on an instance field of {@code Item}. */
    private static Item item(Field field, Object target) {
        if (target == null) throw new NullPointerException("Cannot get field " + field.getName() + " of a null Item");
        if (!(target instanceof Item item)) {
            throw new IllegalArgumentException("Can not set int field " + Item.class.getName() + "." + field.getName() + " to " + target.getClass().getName());
        }
        return item;
    }
}
