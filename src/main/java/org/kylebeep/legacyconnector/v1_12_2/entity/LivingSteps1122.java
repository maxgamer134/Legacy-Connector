package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraftforge.common.ISpecialArmor;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.LoggerFactory;

/**
 * Steps of {@code EntityLivingBase} that 1.12.2 mods' mixins hook and that run in the modern entity: walking on another block ({@code frostWalk}), a
 * fatal hit ({@code checkTotemDeathProtection}) and the armour's share of a hit ({@code applyArmorCalculations} inside {@code damageEntity}; for
 * players {@code ISpecialArmor.ArmorProperties.applyArmor}). The mixins are applied to the legacy API class, whose methods the game never calls for
 * players and vanilla mobs, so each step runs the legacy method where the modern game does the same thing. Without such a mixin nothing is called.
 *
 * <p>The legacy methods' own work is left to the modern game in these calls: the original totem check runs once, inside the legacy method, and the
 * armour is worn down once, by the modern step.
 */
public final class LivingSteps1122 {
    private static final String LIVING = "legacyconnector/v1_12_2/net/minecraft/entity/EntityLivingBase";
    private static final String ARMOR_PROPERTIES = "legacyconnector/v1_12_2/net/minecraftforge/common/ISpecialArmor$ArmorProperties";
    private static final String SOURCE = "Llegacyconnector/v1_12_2/net/minecraft/util/DamageSource;";
    /** The methods of the living entity class that run through this class. */
    private static final Set<String> STEPS = Set.of("frostWalk", "checkTotemDeathProtection", "damageEntity", "applyArmorCalculations");

    private LivingSteps1122() {}

    /** Whether a mod hooks each step; asked after the classes are loaded, which is when their mixins are recorded. */
    private static final class Hooked {
        static {
            load(EntityLivingBase.class.getName());
            load(ISpecialArmor.ArmorProperties.class.getName());
        }

        static final boolean WALK = LegacyHookTargets.hooked(LIVING, "frostWalk", "(Llegacyconnector/v1_12_2/net/minecraft/util/math/BlockPos;)V");
        static final boolean TOTEM = LegacyHookTargets.hooked(LIVING, "checkTotemDeathProtection", "(" + SOURCE + ")Z");
        static final boolean ARMOUR = armourChanged((name, desc) -> LegacyHookTargets.hooked(LIVING, name, desc));
        static final boolean PLAYER_ARMOUR = LegacyHookTargets.hooked(ARMOR_PROPERTIES, "applyArmor",
                "(L" + LIVING + ";Llegacyconnector/v1_12_2/net/minecraft/util/NonNullList;" + SOURCE + "D)F");

        private static void load(String name) {
            try {
                Class.forName(name, true, LivingSteps1122.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** Whether the armour step or the calculation it asks (1.12.2's {@code damageEntity} calls it for every living thing but the player) is a mod's as well. */
    static boolean armourChanged(java.util.function.BiPredicate<String, String> hooked) {
        return hooked.test("damageEntity", "(" + SOURCE + "F)V") || hooked.test("applyArmorCalculations", "(" + SOURCE + "F)F");
    }

    /** Whether everything the mixin hooks in the living entity class runs through here, so that its views need no ticks, clicks or NBT of their own. */
    static boolean covers(Class<?> target, String mixin) {
        return target == EntityLivingBase.class && LegacyHookTargets.hooksOnly(target.getName().replace('.', '/'), mixin, STEPS);
    }

    // ------------------------------------------------------------------ another block

    public static boolean walkHooked() {
        return Hooked.WALK;
    }

    /** The entity stepped on another block (server; the game has frozen water for its own frost walker). */
    public static void walk(LivingEntity entity, net.minecraft.core.BlockPos pos) {
        try {
            if (!(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return;
            org.kylebeep.legacyconnector.core.EnchantmentCalls.run(view,
                    () -> view.mcc$frostWalk(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ())));
        } catch (RuntimeException | LinkageError e) {
            failed("frostWalk", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    // ------------------------------------------------------------------ a fatal hit

    private record Totem(EntityLivingBase entity, BooleanSupplier original) {}

    private static final ThreadLocal<Totem> TOTEM = new ThreadLocal<>();

    public static boolean totemHooked() {
        return Hooked.TOTEM;
    }

    /** Whether something saves the entity from this death: the legacy method with the mods' code in it, around the modern check. */
    public static boolean savedFromDeath(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, BooleanSupplier original) {
        if (entity.level().isClientSide() || !(EntityBridge1122.wrap(entity) instanceof EntityLivingBase view)) return original.getAsBoolean();
        boolean[] asked = new boolean[2];
        Totem before = TOTEM.get();
        TOTEM.set(new Totem(view, () -> {
            asked[0] = true;
            return asked[1] = original.getAsBoolean();
        }));
        try {
            return view.mcc$checkTotemDeathProtection(DamageSource.mcc$of(source));
        } catch (RuntimeException | LinkageError e) {
            failed("checkTotemDeathProtection", e);
            return asked[0] ? asked[1] : original.getAsBoolean();
        } finally {
            if (before == null) TOTEM.remove();
            else TOTEM.set(before);
            Stacks1122.flushViews();
        }
    }

    /** For the legacy method: the modern check when the game is asking about this entity, once; null for a mod's own call. */
    public static BooleanSupplier takeTotem(EntityLivingBase view) {
        Totem t = TOTEM.get();
        if (t == null || t.entity != view) return null;
        TOTEM.remove();
        return t.original;
    }

    // ------------------------------------------------------------------ the armour's share

    /** One hit's armour step: the damage before and after the modern armour, and what the legacy method makes of it. */
    public static final class Armour {
        final EntityLivingBase entity;
        final float before, after;
        private boolean taken;
        /** What the legacy method leaves of the damage; stays 0 when a mod cancels the method (no damage was dealt then). */
        public float left;

        Armour(EntityLivingBase entity, float before, float after) {
            this.entity = entity;
            this.before = before;
            this.after = after;
        }
    }

    private static final ThreadLocal<Armour> ARMOUR = new ThreadLocal<>();

    public static boolean armourHooked(LivingEntity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player ? Hooked.PLAYER_ARMOUR : Hooked.ARMOUR;
    }

    /**
     * The armour's reduction of a hit after the mods' {@code damageEntity} (players: {@code applyArmor}) hooks. {@code before} is the damage the armour
     * gets, {@code reduction} what the modern armour takes off it.
     */
    public static float armour(EntityLivingBase view, DamageSource source, float before, float reduction) {
        if (before <= 0.0F || reduction >= before) return reduction;
        // a mod mob's own applyArmorCalculations has had its say in the modern step: asked again it would count twice
        if (!(view instanceof EntityPlayer) && Hosts1122.overrides(view.getClass(), "applyArmorCalculations", DamageSource.class, float.class)) return reduction;
        Armour outer = ARMOUR.get(), step = new Armour(view, before, before - reduction);
        ARMOUR.set(step);
        try {
            float left;
            if (view instanceof EntityPlayer) {
                // the hooks sit on the plain formula: what they change of it is added to the modern result, which knows more than that formula
                float hooked = ISpecialArmor.ArmorProperties.applyArmor(view, legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create(), source, before);
                left = step.after + hooked - legacyconnector.v1_12_2.net.minecraft.util.CombatRules.getDamageAfterAbsorb(before, armour(view), toughness(view));
            } else {
                view.mcc$armourStep(source, before);
                left = step.left;
            }
            return Float.isNaN(left) ? reduction : before - Math.max(0.0F, Math.min(before, left));
        } catch (RuntimeException | LinkageError e) {
            failed("the armour step", e);
            return reduction;
        } finally {
            if (outer == null) ARMOUR.remove();
            else ARMOUR.set(outer);
            Stacks1122.flushViews();
        }
    }

    /** For the legacy method: this hit's armour step when the game is running it for the entity, once; null for any other call. */
    public static Armour takeArmour(EntityLivingBase view) {
        Armour a = ARMOUR.get();
        if (a == null || a.taken || a.entity != view) return null;
        a.taken = true;
        return a;
    }

    /** For the legacy {@code applyArmorCalculations} inside the step: the modern armour's result, already worked out; NaN outside a step. */
    public static float knownArmour(EntityLivingBase view, float amount) {
        Armour a = ARMOUR.get();
        return a == null || !a.taken || a.entity != view ? Float.NaN : amount * (a.after / a.before);
    }

    public static float armour(EntityLivingBase view) {
        return view.getTotalArmorValue();
    }

    public static float toughness(EntityLivingBase view) {
        var toughness = view.getEntityAttribute(legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ARMOR_TOUGHNESS);
        return toughness == null ? 0.0F : (float) toughness.getAttributeValue();
    }

    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private static void failed(String what, Throwable e) {
        if (FAILED.add(what)) LoggerFactory.getLogger("LegacyConnector/Entities").warn("1.12.2 mods' code in {} of a living entity failed (told once)", what, e);
    }
}
