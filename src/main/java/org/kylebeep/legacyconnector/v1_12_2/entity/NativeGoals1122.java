package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A vanilla mob's own goals as 1.12.2 task entries. 1.12 mods read {@code mob.tasks.taskEntries} and {@code targetTasks.taskEntries} to
 * find a vanilla task and change it (the class an avoid task runs from, the class a target task attacks) or remove it. On the first read
 * of a vanilla mob view's list, each of the mob's goals gets an entry:
 * <ul>
 * <li>an avoid-entity goal becomes an {@link EntityAIAvoidEntity}, a nearest-attackable-target goal an {@link EntityAINearestAttackableTarget},
 * with the legacy class of the goal's class and its numbers. The goal keeps running as before in a {@link Switch} at its priority; once a
 * mod changes the task's class, the switch runs the legacy task (which follows its field) instead. The goal's own extra filter, if any,
 * does not carry over to the legacy task.</li>
 * <li>any other goal becomes an opaque task ({@link NativeTask}) that answers through the goal; removing it removes the goal.</li>
 * </ul>
 */
public final class NativeGoals1122 {
    private NativeGoals1122() {
    }

    /** One of the mob's goals as a task entry: its priority, the legacy task, and the goal in the selector that stands for it. */
    public record Exposed(int priority, EntityAIBase action, Goal goal) {
    }

    private static final Field AVOID_CLASS = Declared.openField(AvoidEntityGoal.class, "avoidClass");
    private static final Field AVOID_DIST = Declared.openField(AvoidEntityGoal.class, "maxDist");
    private static final Field AVOID_WALK = Declared.openField(AvoidEntityGoal.class, "walkSpeedModifier");
    private static final Field AVOID_SPRINT = Declared.openField(AvoidEntityGoal.class, "sprintSpeedModifier");
    private static final Field TARGET_TYPE = Declared.openField(NearestAttackableTargetGoal.class, "targetType");
    private static final Field TARGET_INTERVAL = Declared.openField(NearestAttackableTargetGoal.class, "randomInterval");
    private static final Field MUST_SEE = Declared.openField(TargetGoal.class, "mustSee");
    private static final Field MUST_REACH = Declared.openField(TargetGoal.class, "mustReach");

    public static List<Exposed> expose(EntityLiving owner, GoalSelector selector, boolean targets) {
        List<WrappedGoal> goals = new ArrayList<>(selector.getAvailableGoals());
        List<Exposed> out = new ArrayList<>(goals.size());
        for (WrappedGoal wrapped : goals) {
            Goal goal = wrapped.getGoal();
            int priority = wrapped.getPriority();
            if (goal instanceof LegacyGoal1122) continue; // a task a mod added: already an entry
            if (goal instanceof Switch s) {
                out.add(new Exposed(priority, s.view, s));
                continue;
            }
            Switch made = null;
            try {
                made = switchFor(owner, goal, targets);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                made = null;
            }
            if (made != null) {
                selector.removeGoal(goal);
                selector.addGoal(priority, made);
                out.add(new Exposed(priority, made.view, made));
            } else {
                out.add(new Exposed(priority, new NativeTask(goal), goal));
            }
        }
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Switch switchFor(EntityLiving owner, Goal goal, boolean targets) throws ReflectiveOperationException {
        if (!(owner instanceof EntityCreature creature)) return null;
        Mob mob = owner.mcc$entity instanceof Mob m ? m : null;
        if (goal instanceof AvoidEntityGoal<?> avoid && AVOID_CLASS != null && AVOID_DIST != null && AVOID_WALK != null && AVOID_SPRINT != null) {
            Class<?> legacy = legacyOf((Class<?>) AVOID_CLASS.get(avoid));
            if (legacy == null) return null;
            EntityAIAvoidEntity view = new EntityAIAvoidEntity(creature, legacy, AVOID_DIST.getFloat(avoid), AVOID_WALK.getDouble(avoid), AVOID_SPRINT.getDouble(avoid));
            return new Switch(goal, view, legacy, view::mcc$classToAvoid, targets, mob);
        }
        if (goal instanceof NearestAttackableTargetGoal<?> target && TARGET_TYPE != null && TARGET_INTERVAL != null && MUST_SEE != null && MUST_REACH != null) {
            Class<?> legacy = legacyOf((Class<?>) TARGET_TYPE.get(target));
            if (legacy == null) return null;
            int chance = TARGET_INTERVAL.getInt(target) * 2; // the goal keeps half of what it was given, for being asked in every second tick
            EntityAINearestAttackableTarget view = new EntityAINearestAttackableTarget(creature, (Class) legacy, chance,
                    
                    MUST_SEE.getBoolean(target), MUST_REACH.getBoolean(target), null);
            return new Switch(goal, view, legacy, view::mcc$targetClass, targets, mob);
        }
        return null;
    }

    private static volatile Map<String, String> legacyNames;

    private static final ClassValue<Class<?>> LEGACY = new ClassValue<>() {
        @Override
        protected Class<?> computeValue(Class<?> modern) {
            if (modern == net.minecraft.world.entity.player.Player.class) return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
            if (modern == net.minecraft.server.level.ServerPlayer.class) return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class;
            String name = names().get(normal(modern.getSimpleName()));
            return name == null ? null : VanillaEntities1122.mcc$legacyClass(name);
        }
    };

    /** The legacy class of a vanilla entity class (Ocelot -> EntityOcelot), or null when 1.12 had none. */
    public static Class<?> legacyOf(Class<?> modern) {
        return modern == null ? null : LEGACY.get(modern);
    }

    private static String normal(String s) {
        return s.replace("_", "").toLowerCase(Locale.ROOT);
    }

    /** Normalised modern names (registry path, and the legacy simple name without "Entity") to the legacy names of vanilla types. */
    private static Map<String, String> names() {
        Map<String, String> m = legacyNames;
        if (m != null) return m;
        Map<String, String> made = new HashMap<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String legacy = VanillaEntities1122.mcc$legacyNameOf(type);
            if (legacy == null) continue;
            made.putIfAbsent(normal(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath()), legacy);
            String simple = legacy.substring(legacy.lastIndexOf('.') + 1);
            if (simple.startsWith("Entity")) made.putIfAbsent(normal(simple.substring("Entity".length())), legacy);
        }
        legacyNames = made;
        return made;
    }

    /**
     * A mob's own goal that runs as it was until a mod changes the class of the legacy task standing for it; from then on the legacy
     * task runs (through {@link LegacyGoal1122}). The switch happens only while neither is running.
     */
    public static final class Switch extends Goal {
        private final Goal nativeGoal;
        final EntityAIBase view;
        private final Object original;
        private final Supplier<Object> key;
        private final boolean targets;
        private final Mob mob;
        private Goal active;
        private Object activeFor;

        @SuppressWarnings({"unchecked", "rawtypes"})
        Switch(Goal nativeGoal, EntityAIBase view, Object original, Supplier key, boolean targets, Mob mob) {
            this.nativeGoal = nativeGoal;
            this.view = view;
            this.original = original;
            this.key = key;
            this.targets = targets;
            this.mob = mob;
            this.active = nativeGoal;
            this.activeFor = original;
            EnumSet<Flag> flags = EnumSet.noneOf(Flag.class);
            flags.addAll(nativeGoal.getFlags());
            setFlags(flags);
        }

        public EntityAIBase view() {
            return view;
        }

        private boolean changed() {
            return key.get() != activeFor;
        }

        @Override
        public boolean canUse() {
            Object now = key.get();
            if (now != activeFor) {
                activeFor = now;
                active = now == original ? nativeGoal : new LegacyGoal1122(view, targets, mob);
            }
            return active.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !changed() && active.canContinueToUse();
        }

        @Override
        public boolean isInterruptable() {
            return active.isInterruptable();
        }

        @Override
        public void start() {
            active.start();
        }

        @Override
        public void stop() {
            active.stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return active.requiresUpdateEveryTick();
        }

        @Override
        public void tick() {
            active.tick();
        }
    }

    /** A mob's own goal with no 1.12 task class to stand for it: answers through the goal (the selector runs it). */
    public static final class NativeTask extends EntityAIBase {
        private final Goal goal;
        private final int ownBits;

        NativeTask(Goal goal) {
            this.goal = goal;
            int bits = 0;
            if (goal.getFlags().contains(Goal.Flag.MOVE)) bits |= 1;
            if (goal.getFlags().contains(Goal.Flag.LOOK)) bits |= 2;
            if (goal.getFlags().contains(Goal.Flag.JUMP)) bits |= 4;
            setMutexBits(bits);
            ownBits = bits;
        }

        /** Whether no mod gave this task other mutex bits. */
        boolean keepsFlags() {
            return getMutexBits() == ownBits;
        }

        public Goal goal() {
            return goal;
        }

        @Override
        public boolean shouldExecute() {
            return goal.canUse();
        }

        @Override
        public boolean shouldContinueExecuting() {
            return goal.canContinueToUse();
        }

        @Override
        public boolean isInterruptible() {
            return goal.isInterruptable();
        }

        @Override
        public void startExecuting() {
            goal.start();
        }

        @Override
        public void resetTask() {
            goal.stop();
        }

        @Override
        public void updateTask() {
            goal.tick();
        }
    }
}
