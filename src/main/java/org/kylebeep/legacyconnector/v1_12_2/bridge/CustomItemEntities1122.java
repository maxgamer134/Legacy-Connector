package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/**
 * Forge 1.12.2's custom item entities: when a dropped stack's entity joined the world and the item's {@code hasCustomEntity} said yes, the
 * entity {@code createEntity} returned took its place. The mod's entity is spawned the way legacy code spawns one, on the next server tick.
 */
public final class CustomItemEntities1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2");
    /** Set while a replacement is spawned: a mod that returns a plain item entity must not be asked again for it. */
    private static final ThreadLocal<Boolean> SPAWNING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final java.util.Set<Class<?>> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether the item's class answers {@code hasCustomEntity} itself (the shim's answer is no). */
    private static final ClassValue<Boolean> CUSTOM = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && !k.getName().startsWith("legacyconnector."); k = k.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "hasCustomEntity", ItemStack.class)) return true;
            }
            return false;
        }
    };

    private CustomItemEntities1122() {}

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGH, CustomItemEntities1122::onJoin);
    }

    private static Item legacyOf(net.minecraft.world.item.Item item) {
        if (item instanceof Legacy1122Item i) return i.legacy();
        if (item instanceof Legacy1122BlockItem i) return i.legacy();
        return null;
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (e.isCanceled() || SPAWNING.get() || !(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof ItemEntity item)
                || item.getClass() != ItemEntity.class) return;
        var stack = item.getItem();
        Item legacy = stack.isEmpty() ? null : legacyOf(stack.getItem());
        if (legacy == null || !CUSTOM.get(legacy.getClass())) return;
        World world = WorldBridge1122.wrap(level);
        Entity made;
        try {
            ItemStack legacyStack = Stacks1122.fromModern(stack);
            if (!legacy.hasCustomEntity(legacyStack)) return;
            made = legacy.createEntity(world, EntityBridge1122.wrap(item), legacyStack);
        } catch (RuntimeException | LinkageError ex) {
            if (WARNED.add(legacy.getClass())) LOG.warn("The custom item entity of {} failed; the plain item entity stays", legacy.getClass().getName(), ex);
            return;
        }
        if (made == null) return;
        e.setCanceled(true);
        item.discard();
        var server = level.getServer();
        server.schedule(new TickTask(server.getTickCount(), () -> {
            SPAWNING.set(Boolean.TRUE);
            try {
                world.spawnEntity(made);
            } catch (RuntimeException | LinkageError ex) {
                if (WARNED.add(made.getClass())) LOG.warn("The custom item entity {} could not be spawned", made.getClass().getName(), ex);
            } finally {
                SPAWNING.set(Boolean.FALSE);
            }
        }));
    }
}
