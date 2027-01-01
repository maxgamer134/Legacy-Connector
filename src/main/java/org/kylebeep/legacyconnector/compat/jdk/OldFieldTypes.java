package org.kylebeep.legacyconnector.compat.jdk;

import java.lang.reflect.Field;
import java.util.Set;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/**
 * The game's number fields that 1.6 gave a wider type (health and damage int to float, speeds float to double). A mod up to 1.5.2 that reads one by reflection casts the
 * boxed value to the type of its own game, so it gets that type; direct reads are converted when the mod is translated, and writes widen by themselves.
 * The names are the shim's, of the fields whose type differs between the field lists of 1.4.7 / 1.5.2 and 1.7.10 (joined by their SRG ids). What the shim has
 * no field for ({@code CombatEntry}, {@code EntityPlayerMP.lastHealth}, {@code EnchantmentHelper$ModifierLiving},
 * {@code EntityAIMoveTowardsRestriction} and {@code EntityAIMoveTowardsTarget}) is not among them.
 */
public final class OldFieldTypes {
    private OldFieldTypes() {}

    private static final String GAME = "legacyconnector.v1_7_10.net.minecraft.";

    /** int up to 1.5.2, float from 1.6. */
    static final Set<String> INTS = Set.of(
            "EntityLivingBase.lastDamage", "EntityLivingBase.prevHealth", "ItemTool.damageVsEntity", "ToolMaterial.damageVsEntity");

    /** float up to 1.5.2, double from 1.6. */
    static final Set<String> FLOATS = Set.of(
            "EntityAIArrowAttack.entityMoveSpeed", "EntityAIAttackOnCollide.speedTowardsTarget", "EntityAIAvoidEntity.farSpeed", "EntityAIAvoidEntity.nearSpeed", "EntityAIFleeSun.movementSpeed",
            "EntityAIFollowOwner.speed", "EntityAIFollowParent.moveSpeed", "EntityAIMate.moveSpeed",
            "EntityAIMoveThroughVillage.movementSpeed", "EntityAIPanic.speed", "EntityAIPlay.field_75261_c", "EntityAITempt.field_75282_b",
            "EntityAIWander.speed", "EntityMoveHelper.speed", "PathNavigate.speed");

    /** The value just read from the field, in the type the reading mod's game had. */
    public static Object asRead(Field field, Object value) {
        if (!(value instanceof Float) && !(value instanceof Double) || !changed(field)) return value;
        LegacyModRecord mod = ReflectionCompat.callerRecord();
        return mod == null ? value : asRead(field, value, mod.version);
    }

    /** @param version the version the reading mod is hosted as (1.0 to 1.3.2 mods as 1.4.7) */
    static Object asRead(Field field, Object value, String version) {
        if (!"1.4.7".equals(version) && !"1.5.2".equals(version) || !field.getDeclaringClass().getName().startsWith(GAME)) return value;
        String name = name(field);
        if (value instanceof Float f && INTS.contains(name)) return f.intValue();
        if (value instanceof Double d && FLOATS.contains(name)) return d.floatValue();
        return value;
    }

    /** {@code WorldInfo.theGameType} was the mode's number up to 1.2.5. */
    private static final Set<String> NUMBERED_MODES = Set.of("1.0", "1.1", "1.2.3", "1.2.5");

    private static boolean numbersModes() {
        LegacyModRecord mod = ReflectionCompat.callerRecord();
        return mod != null && NUMBERED_MODES.contains(mod.minecraftVersion());
    }

    /** The value read from a field the shim has only as accessors, in the type the reading mod's game had. */
    static Object standInRead(Object value) {
        return value instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType mode && numbersModes() ? (Object) mode.getID() : value;
    }

    /** The value a mod writes to such a field, in the shim's type. */
    static Object standInWritten(Field field, Object value) {
        return value instanceof Number id && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(field) == legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.class
                ? legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.getByID(id.intValue()) : value;
    }

    private static final java.util.Map<Field, java.util.Optional<Field>> OLDER = new java.util.concurrent.ConcurrentHashMap<>();

    /** The versions whose classes the 1.6.4 facades stand for, as the layer hosts them (1.0 to 1.3.2 as 1.4.7). */
    static boolean facadeShapes(String version) {
        return "1.6.4".equals(version) || "1.5.2".equals(version) || "1.4.7".equals(version);
    }

    /**
     * The facade's stand-in for what a field of the shim was before 1.7, or null: of a static field ({@code SoundManager.sndSystem}) or of one each object had
     * ({@code netManager}). A field of one number type each object had and the shim has as another is left to {@link #asRead}.
     */
    static Field older(Field field) {
        if (!field.getDeclaringClass().getName().startsWith("legacyconnector.v1_7_10.")) return null;
        return OLDER.computeIfAbsent(field, f -> {
            Field older = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facade(f.getDeclaringClass(), f.getName());
            if (older == null) {
                older = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facadeOfObject(f.getDeclaringClass(), f.getName());
                if (older != null && f.getType().isPrimitive() && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(older).isPrimitive()) older = null;
            }
            return java.util.Optional.ofNullable(older);
        }).orElse(null);
    }

    /**
     * The stand-in an old mod reads instead of the shim's field, whose value is not of the type the field had in its game ({@code netManager}, an
     * {@code INetworkManager} then), so that {@code Field.get} answers what {@code getType} promises; null when the shim's value fits.
     */
    static Field retyped(Field field) {
        Field older = older(field);
        if (older == null) return null;
        Class<?> then = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(older), now = field.getType();
        return then.isAssignableFrom(now) || then.isPrimitive() && now.isPrimitive() ? null : older;
    }

    /**
     * The same for a write: the stand-in that takes {@code value}, when the shim's field cannot hold it and the old one could ({@code GameSettings.difficulty} was a
     * number, {@code BiomeGenBase.topBlock} a byte); else null.
     */
    static Field writtenAs(Field field, Object value) {
        if (value == null || field.getType().isPrimitive() || field.getType().isInstance(value)) return null;
        Field older = retyped(field);
        if (older == null) return null;
        Class<?> then = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(older);
        return (then == boolean.class ? value instanceof Boolean : then.isPrimitive() ? value instanceof Number || value instanceof Character : then.isInstance(value)) ? older : null;
    }

    /** The type the field had in the game of the mod that asks; {@code now} for a mod of 1.7.10 and later, or when it did not change. */
    static Class<?> typeAsked(Field field, Class<?> now) {
        boolean mode = now == legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType.class;
        Field older = mode || changed(field) ? null : older(field);
        if (!mode && older == null && !changed(field)) return now;
        LegacyModRecord mod = ReflectionCompat.callerRecord();
        if (mod == null) return now;
        if (mode) return NUMBERED_MODES.contains(mod.minecraftVersion()) ? int.class : now;
        return typeAs(field, now, mod.version);
    }

    /** @param version the version the asking mod is hosted as */
    static Class<?> typeAs(Field field, Class<?> now, String version) {
        if (!facadeShapes(version)) return now;
        if (changed(field)) return version.equals("1.6.4") ? now : INTS.contains(name(field)) ? int.class : float.class;
        Field older = older(field);
        return older == null ? now : org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(older);
    }

    private static boolean changed(Field field) {
        if (!field.getDeclaringClass().getName().startsWith(GAME)) return false;
        String name = name(field);
        return INTS.contains(name) || FLOATS.contains(name);
    }

    private static String name(Field field) {
        return field.getDeclaringClass().getSimpleName() + "." + field.getName();
    }
}
