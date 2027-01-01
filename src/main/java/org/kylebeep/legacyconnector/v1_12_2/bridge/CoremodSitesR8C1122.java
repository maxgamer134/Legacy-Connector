package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's code where coremods put hooks, replayed at the 1.21 place (round 8, part C): the item entity physics rewrite of
 * {@code EntityItem.onUpdate} (one unit: its gravity, drag, bounce and lava hooks), the movement event a hook answers first thing in
 * {@code Entity.move}, a hook that takes {@code /enchant} over, and the spawner tile class of vanilla's spawner data walker. The client places
 * (the global key press, the world selection screen) are in {@link org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8C1122}. The
 * mixins named {@code *Hook1122r8CMixin} call the methods here; every place is a no-op unless the loader listed a hook for its key. Nothing
 * here knows a mod.
 */
public final class CoremodSitesR8C1122 {
    private CoremodSitesR8C1122() {}

    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class;
    private static final Class<?> MOVER_TYPE = legacyconnector.v1_12_2.net.minecraft.entity.MoverType.class;
    private static final Class<?> ENCHANTMENT = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class;
    private static final Class<?> SENDER = legacyconnector.v1_12_2.net.minecraft.command.ICommandSender.class;
    private static final Class<?> COMMAND_ENCHANT = legacyconnector.v1_12_2.net.minecraft.command.CommandEnchant.class;

    private static final String MC = "net/minecraft/";

    private static final AtomicBoolean SPAWNER_WALKER = new AtomicBoolean();

    /**
     * Registers the places (their class initialises on first use; the hook report counts the places that exist when the server starts), the
     * spawner data walker when its hook is listed, and on the client the client places.
     */
    public static void touch() {
        ITEM_PHYSICS_PRE.listed();
        if (SPAWNER_DATA_CLASS.listed() && SPAWNER_WALKER.compareAndSet(false, true)) {
            legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner.registerFixesMobSpawner(
                    legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixesManager.getDataFixer());
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8C1122.touch();
    }

    // ---- item entity physics (1.21's ItemEntity.tick)

    private static final String ITEM_UPDATE = MC + "entity/item/EntityItem.func_70071_h_()V#";

    /**
     * EntityItem.onUpdate, in place of the {@code hasNoGravity()} check before {@code motionY -= 0.04}: the hook answers whether the game's gravity
     * is left out (true: the item has no gravity, or the hook moved it itself, in a fluid). Value: the item entity. Part of one rewrite with
     * {@link #ITEM_PHYSICS_POST}: the game's own fluid motion, the vertical drag and the bounce on the ground give way to the hooks only when
     * both are listed.
     */
    public static final Site ITEM_PHYSICS_PRE = CoremodSites.site("item entity physics: gravity and fluid motion", new Class<?>[] {ENTITY_ITEM},
            ITEM_UPDATE + "replace:func_189652_ae()Z").returns(boolean.class);
    /**
     * EntityItem.onUpdate, in place of the bounce on the ground ({@code motionY *= -0.5}, after the drag): the hook does the vertical drag and the
     * bounce itself (the rewrite took the game's {@code motionY *= 0.98} out). Value: the item entity.
     */
    public static final Site ITEM_PHYSICS_POST = CoremodSites.site("item entity physics: vertical drag and bounce", new Class<?>[] {ENTITY_ITEM},
            "=" + ITEM_UPDATE + "before:aload 0@2").returns(void.class);
    /**
     * EntityItem.onUpdate, in place of the lava check (motion up and a fizz, when the item moved to another block or every 25 ticks): the hook
     * burns, smokes or ignites as it sees fit. Value: the item entity. 1.21 has no such check in the item's tick; the hook runs at the same
     * moments after the move. Exact keys, this one and the one above: each is a hook of its own.
     */
    public static final Site ITEM_PHYSICS_BURN = CoremodSites.site("item entity in lava (the lava check)", new Class<?>[] {ENTITY_ITEM},
            "=" + ITEM_UPDATE + "before:aload 0").returns(void.class);

    /** Whether the physics rewrite runs: its gravity hook and its drag hook are both listed and callable. */
    public static boolean itemPhysics() {
        return ITEM_PHYSICS_PRE.listed() && ITEM_PHYSICS_POST.listed() && ITEM_PHYSICS_PRE.active() && ITEM_PHYSICS_POST.active();
    }

    private static legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem legacyItem(ItemEntity item) {
        return EntityBridge1122.wrap(item) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem e ? e : null;
    }

    /**
     * {@link #ITEM_PHYSICS_PRE} at the game's choice of gravity or fluid motion: true when the hook took this tick's vertical motion (the game's
     * gravity or fluid motion is left out), false when the game's own runs (no rewrite, no answer, or the hook asked for gravity).
     */
    public static boolean itemPhysicsTakesMotion(ItemEntity item) {
        if (!itemPhysics()) return false;
        try {
            var legacy = legacyItem(item);
            Object[] a = legacy == null ? null : ITEM_PHYSICS_PRE.answer(legacy);
            return a != null && a[0] instanceof Boolean b && b;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** {@link #ITEM_PHYSICS_POST}, after the game's horizontal drag. */
    public static void itemPhysicsPost(ItemEntity item) {
        if (!itemPhysics()) return;
        var legacy = legacyItem(item);
        if (legacy != null) ITEM_PHYSICS_POST.fire(legacy);
    }

    /** {@link #ITEM_PHYSICS_BURN}: when the item entered another block this tick or every 25 ticks, as 1.12's lava check. */
    public static void itemPhysicsBurn(ItemEntity item) {
        if (!ITEM_PHYSICS_BURN.active()) return;
        boolean moved = (int) item.xo != (int) item.getX() || (int) item.yo != (int) item.getY() || (int) item.zo != (int) item.getZ();
        if (!moved && item.tickCount % 25 != 0) return;
        var legacy = legacyItem(item);
        if (legacy != null) ITEM_PHYSICS_BURN.fire(legacy);
    }

    // ---- Entity.move: a hook that answers an event of its own

    /**
     * Entity.move, first thing: the hook answers an event (a 1.12 Forge event of its mod) that is either cancelled (the entity does not move) or
     * carries the mover type and the motion to move with (its public fields of the legacy MoverType and its public doubles x, y, z). Values: the
     * entity, the mover type, the motion x, y, z. Hooks of the same key that return nothing are {@code CoremodSites1122.MOVE_START}'s.
     */
    public static final Site MOVE_EVENT = CoremodSites.site("entity move (an event the hook answers)",
            new Class<?>[] {ENTITY, MOVER_TYPE, double.class, double.class, double.class},
            MC + "entity/Entity.func_70091_d(Lnet/minecraft/entity/MoverType;DDD)V#after:aload 0").returns(Object.class);

    /** The move after the hooks: the mover type and the motion. */
    public record Move(MoverType type, Vec3 movement) {}

    /** {@link #moveEvent}'s answer when a hook cancelled the move. */
    public static final Move MOVE_CANCELLED = new Move(null, null);

    /** The fields of an event class the move is read from (all null when it has none of them). */
    private record MoveFields(Field type, Field x, Field y, Field z) {}

    private static final ClassValue<MoveFields> MOVE_FIELDS = new ClassValue<>() {
        @Override
        protected MoveFields computeValue(Class<?> event) {
            Field type = null, x = null, y = null, z = null;
            for (Class<?> c = event; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : Declared.fields(c)) {
                    int m = f.getModifiers();
                    if (!Modifier.isPublic(m) || Modifier.isStatic(m)) continue;
                    if (type == null && f.getType() == MOVER_TYPE) type = f;
                    else if (f.getType() == double.class) {
                        switch (f.getName()) {
                            case "x" -> x = x == null ? f : x;
                            case "y" -> y = y == null ? f : y;
                            case "z" -> z = z == null ? f : z;
                            default -> {
                            }
                        }
                    }
                }
            }
            try {
                if (type != null) type.setAccessible(true);
                if (x != null && y != null && z != null) {
                    x.setAccessible(true);
                    y.setAccessible(true);
                    z.setAccessible(true);
                } else {
                    x = y = z = null;
                }
            } catch (RuntimeException e) {
                return new MoveFields(null, null, null, null);
            }
            return new MoveFields(type, x, y, z);
        }
    };

    /**
     * {@link #MOVE_EVENT}: null when no hook answered (the move goes on as asked), {@link #MOVE_CANCELLED} when a hook cancelled it, else the
     * mover type and motion the event carries.
     */
    public static Move moveEvent(Entity entity, MoverType type, Vec3 movement) {
        if (!MOVE_EVENT.listed() || !MOVE_EVENT.active()) return null;
        try {
            Object legacy = EntityBridge1122.wrap(entity);
            if (legacy == null) return null;
            legacyconnector.v1_12_2.net.minecraft.entity.MoverType legacyType = legacyMover(type);
            Object[] a = MOVE_EVENT.answer(legacy, legacyType, movement.x, movement.y, movement.z);
            Object event = a == null ? null : a[0];
            if (event == null) return null;
            if (event instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event e && e.isCanceled()) return MOVE_CANCELLED;
            MoveFields f = MOVE_FIELDS.get(event.getClass());
            MoverType newType = type;
            if (f.type() != null && f.type().get(event) instanceof legacyconnector.v1_12_2.net.minecraft.entity.MoverType t) newType = t.mcc$modern();
            Vec3 newMovement = movement;
            if (f.x() != null) {
                double x = f.x().getDouble(event), y = f.y().getDouble(event), z = f.z().getDouble(event);
                if (x != movement.x || y != movement.y || z != movement.z) newMovement = new Vec3(x, y, z);
            }
            return newType == type && newMovement == movement ? null : new Move(newType, newMovement);
        } catch (IllegalAccessException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.entity.MoverType legacyMover(MoverType type) {
        if (type == null) return legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF;
        try {
            return legacyconnector.v1_12_2.net.minecraft.entity.MoverType.valueOf(type.name());
        } catch (IllegalArgumentException e) {
            return legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF;
        }
    }

    // ---- /enchant (1.21's EnchantCommand.enchant)

    /**
     * CommandEnchant.execute, from where the target's held item is read on: a hook that carries the rest of the command out (the level from the
     * arguments, the checks, the enchanting and the feedback). Values: the command, the target, the enchantment, the sender, the arguments
     * ({@code <target> <enchantment> <level>}).
     */
    public static final Site ENCHANT = CoremodSites.site("/enchant (rest of the command)", new Class<?>[] {COMMAND_ENCHANT, LIVING, ENCHANTMENT, SENDER, String[].class},
            MC + "command/CommandEnchant.func_184881_a(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/command/ICommandSender;[Ljava/lang/String;)V"
                    + "#replace:func_184614_ca()Lnet/minecraft/item/ItemStack;").returns(void.class);

    private static legacyconnector.v1_12_2.net.minecraft.command.CommandEnchant enchantCommand;

    private static synchronized legacyconnector.v1_12_2.net.minecraft.command.CommandEnchant enchantCommand() {
        if (enchantCommand == null) enchantCommand = new legacyconnector.v1_12_2.net.minecraft.command.CommandEnchant();
        return enchantCommand;
    }

    /**
     * {@link #ENCHANT}: -1 when no hook takes the command (the game runs its own), else the number of targets the hooks enchanted. A target that
     * is no living entity, holds nothing or that the hook refused is reported to the source (a refusing hook says why in its own exception,
     * which the hook call logs).
     */
    public static int enchant(CommandSourceStack source, Collection<? extends Entity> targets, Holder<Enchantment> enchantment, int level) {
        if (!ENCHANT.listed() || !ENCHANT.active()) return -1;
        var legacyEnchantment = CoremodSitesGame1122.legacyEnchantment(enchantment);
        if (legacyEnchantment == null) return -1;
        String id = enchantment.unwrapKey().map(k -> k.location().toString()).orElse(String.valueOf(legacyEnchantment.getRegistryName()));
        var sender = CommandBridge1122.sender(source);
        var command = enchantCommand();
        int done = 0;
        for (Entity target : targets) {
            if (!(target instanceof LivingEntity living) || !(EntityBridge1122.wrap(living) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase legacy)) {
                source.sendFailure(Component.translatable("commands.enchant.failed.entity", target.getName()));
                continue;
            }
            String[] args = {target.getScoreboardName(), id, String.valueOf(level)};
            Object[] a = ENCHANT.answer(command, legacy, legacyEnchantment, sender, args);
            if (a != null) {
                done++;
            } else if (living.getMainHandItem().isEmpty()) {
                source.sendFailure(Component.translatable("commands.enchant.failed.itemless", target.getName()));
            } else {
                source.sendFailure(Component.translatable("commands.enchant.failed"));
            }
        }
        return done;
    }

    // ---- spawner data walker (the shim's TileEntityMobSpawner.registerFixesMobSpawner)

    /**
     * TileEntityMobSpawner's data walker, the spawner tile class whose saved data it fixes: the hook answers the class to use (a mod that replaced
     * the spawner tile names its own). No values.
     */
    public static final Site SPAWNER_DATA_CLASS = CoremodSites.site("spawner data walker: the spawner tile class", new Class<?>[0],
            MC + "tileentity/TileEntityMobSpawner$2.func_188266_a(Lnet/minecraft/util/datafix/IDataFixer;Lnet/minecraft/nbt/NBTTagCompound;I)"
                    + "Lnet/minecraft/nbt/NBTTagCompound;#const:Lnet/minecraft/tileentity/TileEntityMobSpawner;").returns(Class.class);

    /** {@link #SPAWNER_DATA_CLASS}: the hook's class, or {@code fallback}. */
    public static Class<?> spawnerDataClass(Class<?> fallback) {
        if (!SPAWNER_DATA_CLASS.listed() || !SPAWNER_DATA_CLASS.active()) return fallback;
        return SPAWNER_DATA_CLASS.replace(fallback) instanceof Class<?> c ? c : fallback;
    }
}
