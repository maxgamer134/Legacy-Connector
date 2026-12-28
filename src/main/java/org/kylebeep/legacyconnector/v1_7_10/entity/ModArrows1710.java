package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A mod's own plain arrow is a vanilla arrow. Mods that shoot arrows from their own weapons often wrote their own arrow entity (an
 * {@code Entity} implementing {@code IProjectile}, not an {@code EntityArrow}) instead of the vanilla one; such an entity whose registered
 * name, without the prefix all of its mod's entity names share, is just "arrow" spawns as a real vanilla arrow: shields, impact events,
 * other mods' hit checks, rendering and pickup are vanilla's. What the mod set on its arrow carries over through the names 1.7.10's own
 * {@code EntityArrow} used: {@code shootingEntity} (owner), {@code damage} (the damage it deals at the speed it was launched with),
 * {@code knockbackStrength}, {@code canBePickedUp}, plus a burning arrow ({@code fireDuration} or the entity on fire). Arrows with other
 * names (a mod's explosive or splitting arrows) stay the mod's entities. {@code EntityArrow} itself is converted by {@link VanillaEntities}.
 */
public final class ModArrows1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");
    private static final Map<Class<?>, Boolean> ARROW = new ConcurrentHashMap<>();
    private static final Map<String, String> PREFIX = new ConcurrentHashMap<>();

    private ModArrows1710() {}

    /**
     * Called before a legacy entity is added to {@code level}: spawns a vanilla arrow in its place when it is a mod's plain arrow and
     * marks the legacy one dead. Returns whether it did (the legacy entity is then not added). Never throws.
     */
    public static boolean replace(Entity legacy, Level level) {
        if (level == null || level.isClientSide()) return false;
        try {
            if (!ARROW.computeIfAbsent(legacy.getClass(), ModArrows1710::isPlainArrow)) return false;
            Arrow arrow = new Arrow(EntityType.ARROW, level);
            double x = Entity.mcc$get$posX(legacy), y = Entity.mcc$get$posY(legacy), z = Entity.mcc$get$posZ(legacy);
            Vec3 motion = new Vec3(Entity.mcc$get$motionX(legacy), Entity.mcc$get$motionY(legacy), Entity.mcc$get$motionZ(legacy));
            arrow.setPos(x, y, z);
            arrow.setDeltaMovement(motion);
            // the modern arrow faces its motion as vanilla's shoot() sets it (1.7.10 yaw had the opposite sign convention for arrows)
            double h = motion.horizontalDistance();
            if (motion.lengthSqr() > 1.0E-7D) {
                arrow.setYRot((float) (Math.atan2(motion.x, motion.z) * 180.0D / Math.PI));
                arrow.setXRot((float) (Math.atan2(motion.y, h) * 180.0D / Math.PI));
                arrow.yRotO = arrow.getYRot();
                arrow.xRotO = arrow.getXRot();
            }
            Object owner = field(legacy, "shootingEntity");
            if (owner instanceof Entity o && o.mcc$entity != null) arrow.setOwner(o.mcc$entity);
            Object damage = field(legacy, "damage");
            double speed = motion.length();
            // vanilla deals ceil(speed * base damage): the mod's damage at the launch speed
            if (damage instanceof Number n && n.doubleValue() > 0.0D && speed > 0.1D) arrow.setBaseDamage(n.doubleValue() / speed);
            Object knockback = field(legacy, "knockbackStrength");
            if (knockback instanceof Number n && n.intValue() > 0) {
                org.kylebeep.legacyconnector.core.LegacyArrowKnockback.set(arrow, n.intValue());
            }
            Object fire = field(legacy, "fireDuration");
            if (fire instanceof Number n && n.intValue() > 0 || legacy.isBurning()) arrow.igniteForSeconds(100.0F);
            Object pickup = field(legacy, "canBePickedUp");
            arrow.pickup = pickup instanceof Boolean b ? (b ? AbstractArrow.Pickup.ALLOWED : AbstractArrow.Pickup.DISALLOWED)
                    : pickup instanceof Number n ? AbstractArrow.Pickup.byOrdinal(Math.max(0, Math.min(2, n.intValue())))
                    : AbstractArrow.Pickup.DISALLOWED; // nothing said: no arrow item to pick up (a mod arrow may not drop one)
            if (!level.addFreshEntity(arrow)) return false;
            legacy.setDead();
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (ARROW.put(legacy.getClass(), false) != Boolean.FALSE) {
                LOG.warn("Could not shoot {} as a vanilla arrow; it stays the mod's entity: {}", legacy.getClass().getName(), e.toString());
            }
            return false;
        }
    }

    /** A mod's projectile class (not the layer's, not an EntityArrow, not a mob) whose registered name is its mod's "arrow". */
    private static boolean isPlainArrow(Class<?> cls) {
        if (cls.getName().startsWith("legacyconnector.")) return false;
        if (!legacyconnector.v1_7_10.net.minecraft.entity.IProjectile.class.isAssignableFrom(cls)) return false;
        if (legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow.class.isAssignableFrom(cls)) return false;
        if (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class.isAssignableFrom(cls)) return false;
        LegacyHosts.Info info = LegacyHosts.info(cls);
        if (info == null || info.legacyClass() != cls || info.fallbackName() == null) return false; // its own registration, not a parent's
        String ns = info.id().getNamespace();
        String name = info.fallbackName();
        String prefix = PREFIX.computeIfAbsent(ns, ModArrows1710::sharedPrefix);
        if (name.length() >= prefix.length() && name.regionMatches(true, 0, prefix, 0, prefix.length())) name = name.substring(prefix.length());
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith(ns + "_") || lower.startsWith(ns + ".")) lower = lower.substring(ns.length() + 1);
        boolean arrow = lower.replaceAll("[^a-z0-9]", "").equals("arrow") || groupArrow(ns, info.fallbackName());
        if (arrow) LOG.info("{} ({}) is a plain arrow: it is shot as a vanilla arrow", info.fallbackName(), cls.getName());
        return arrow;
    }

    /**
     * A name whose last part is "arrow" ("projectilechevsky_arrow") under a prefix that is the mod's id or that another of the mod's entity names
     * shares ("projectilechevsky_bolt"): the mod's projectiles named as a group, beside entities named otherwise (a turret), so that
     * {@link #sharedPrefix} over all of them is empty.
     */
    private static boolean groupArrow(String ns, String name) {
        int cut = -1;
        for (int k = name.length() - 1; k >= 0 && cut < 0; k--) if ("_.:-".indexOf(name.charAt(k)) >= 0) cut = k;
        if (cut <= 0 || !name.substring(cut + 1).replaceAll("[^A-Za-z0-9]", "").equalsIgnoreCase("arrow")) return false;
        String head = name.substring(0, cut + 1);
        if (head.substring(0, head.length() - 1).equalsIgnoreCase(ns)) return true;
        for (LegacyHosts.Info i : LegacyHosts.all()) {
            String other = i.fallbackName();
            if (other == null || other.equals(name) || !i.id().getNamespace().equals(ns)) continue;
            if (other.length() > head.length() && other.regionMatches(true, 0, head, 0, head.length())) return true;
        }
        return false;
    }

    /** The prefix all entity names of a mod share, up to a separator ("projectile_" of "projectile_Arrow", "projectile_Bolt"). */
    private static String sharedPrefix(String namespace) {
        List<String> names = new ArrayList<>();
        for (LegacyHosts.Info i : LegacyHosts.all()) {
            if (i.id().getNamespace().equals(namespace) && i.fallbackName() != null) names.add(i.fallbackName());
        }
        if (names.size() < 2) return "";
        String p = names.get(0);
        for (String n : names) {
            int k = 0;
            while (k < p.length() && k < n.length() && Character.toLowerCase(p.charAt(k)) == Character.toLowerCase(n.charAt(k))) k++;
            p = p.substring(0, k);
        }
        int cut = -1;
        for (int k = p.length() - 1; k >= 0 && cut < 0; k--) if ("_.:-".indexOf(p.charAt(k)) >= 0) cut = k;
        return cut < 0 ? "" : p.substring(0, cut + 1);
    }

    /** A field the mod's own classes declare (the layer's legacy classes are not searched), or null. */
    private static Object field(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) return null;
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException e) {
                // the superclass may declare it
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }
}
