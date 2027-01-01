package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Vanilla entities whose 1.12 class carries a translated mod's mixins (Wolf Armor and Storage makes EntityWolf an armoured wolf with an
 * inventory). The mixin is applied to the shim class (see the loader's {@code LegacyMixinConfigs}), but a vanilla wolf is a modern wolf
 * with a view object, and the game never calls the view's {@code onUpdate}, {@code processInteract} or NBT methods the mixin injects into.
 * For views of such classes (only those) this class does what 1.12 did:
 *
 * <ul>
 *     <li>each tick the view's {@code onUpdate} and {@code onLivingUpdate} run (their shim bodies do nothing for a view; the injected code runs);</li>
 *     <li>a right click on the entity first runs the view's {@code processInteract}; when the mod's code takes the click, the modern
 *     interaction is cancelled with a success;</li>
 *     <li>what the view writes in {@code writeEntityToNBT} is kept in the entity's persistent data (saved with it) and read back when the
 *     view is made after loading;</li>
 *     <li>methods a mod's mixin adds to the mob's own class and the game would call run too: {@code onDeath} before the modern drops (a wolf's
 *     chest and what is in it), {@code damageArmor} after a hit the armour counts against, and a sit order given while a click is taken;</li>
 *     <li>values the mod keeps in the view's data manager (armour stack, chest flag) travel to the clients as those of every other view do
 *     ({@link org.kylebeep.legacyconnector.core.ForeignData}).</li>
 * </ul>
 *
 * The entity's own behaviour is untouched: the modern entity still ticks, interacts and saves as vanilla does.
 */
public final class MixedViews1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");
    private static final String FAMILY = "1.12.2-viewdata";
    /** Where a mixed view's own NBT is kept in the modern entity's persistent data. */
    public static final String NBT_KEY = "LegacyConnector1122View";
    private static final String MIXIN_MERGED = "org.spongepowered.asm.mixin.transformer.meta.MixinMerged";
    private static final ThreadLocal<Boolean> FORWARDING = new ThreadLocal<>();
    /** The view whose death is being forwarded: its {@code onDeath} runs for what the mod adds, the modern entity is dying already. */
    private static final ThreadLocal<Entity> DYING = new ThreadLocal<>();
    /** While a click is forwarded: the sit order the mod's code gave, if it gave one. */
    private static final ThreadLocal<Boolean[]> SIT_ORDER = new ThreadLocal<>();
    private static final AtomicInteger FAILURES = new AtomicInteger();

    /** Whether a shim class (or a shim superclass) got methods from a mixin that is not this layer's own. */
    private static final ClassValue<Boolean> MIXED = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                try {
                    for (var m : Declared.methods(c)) {
                        // only injector callbacks count (a parameter of Mixin's CallbackInfo types): code that runs inside the class's
                        // own methods; merged accessors or shadow stubs (on EntityLiving, so on every mob) need no forwarding
                        boolean callback = false;
                        for (Class<?> p : m.getParameterTypes()) callback |= p.getName().startsWith("org.spongepowered.asm.mixin.injection.callback.");
                        if (!callback) continue;
                        for (var a : m.getDeclaredAnnotations()) {
                            if (!a.annotationType().getName().equals(MIXIN_MERGED)) continue;
                            String mixin = mixinOf(a);
                            if (mixin != null && !mixin.startsWith("org.kylebeep.") && !LivingSteps1122.covers(c, mixin)) return true;
                        }
                    }
                } catch (RuntimeException | LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    /** Modern type -> whether its vanilla legacy class is mixed (absent: not looked up yet). */
    private static final Map<EntityType<?>, Boolean> TYPES = new ConcurrentHashMap<>();
    /** Whether any type found so far is mixed (the per-tick check is this one read for everyone else). */
    private static volatile boolean any;
    /** The mixed views alive now (weak), for saving. */
    private static final Map<net.minecraft.world.entity.Entity, Entity> VIEWS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    static {
        // a view holds its entity. Not ViewLiveness.entityGone: an entity that waits for its chunk would lose what the mixins read from its NBT
        org.kylebeep.legacyconnector.core.ViewSweeper.register("1.12.2 mixed entity", VIEWS, e -> org.kylebeep.legacyconnector.core.LevelReleases.isDead(e.level())
                || (e instanceof net.minecraft.world.entity.player.Player ? org.kylebeep.legacyconnector.core.ViewLiveness.entityGone(e) : e.isRemoved()));
    }

    private MixedViews1122() {}

    private static String mixinOf(java.lang.annotation.Annotation a) {
        try {
            Object v = a.annotationType().getMethod("mixin").invoke(a);
            return v instanceof String s ? s : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** True while a modern call is being forwarded to a view (the view's shim body leaves the work to the modern entity). */
    public static boolean forwarding() {
        return FORWARDING.get() != null;
    }

    /** True inside the forwarded {@code onDeath} of this view: the shim's base body leaves the death to the modern entity. */
    public static boolean dying(Entity view) {
        return DYING.get() == view;
    }

    /**
     * A mod ordered a view of one of the game's tameable animals to sit or to stand ({@code getAISit().setSitting}). The order goes to the modern
     * animal. Given while a click is forwarded, it counts only when the mod takes the click: otherwise the game's own click follows and toggles
     * the order itself, as the code the mod's injection sits in front of did.
     */
    public static void sitOrder(Entity view, boolean sitting) {
        if (view.mcc$hosted() || !(view.mcc$modern() instanceof net.minecraft.world.entity.TamableAnimal t) || t.level().isClientSide()) return;
        Boolean[] clicked = SIT_ORDER.get();
        if (clicked != null) clicked[0] = sitting;
        else t.setOrderedToSit(sitting);
    }

    /** Whether a mod's mixin gave the mob's own class (not the living base classes, which the shim runs itself) this method. */
    static boolean addedByMixin(Class<?> viewClass, String name, Class<?>... parameters) {
        for (Class<?> c = viewClass; c != null && c != EntityLiving.class && c != EntityLivingBase.class && c != Entity.class; c = c.getSuperclass()) {
            try {
                for (var m : Declared.methods(c)) {
                    if (!m.getName().equals(name) || !java.util.Arrays.equals(m.getParameterTypes(), parameters)) continue;
                    for (var a : m.getDeclaredAnnotations()) {
                        if (!a.annotationType().getName().equals(MIXIN_MERGED)) continue;
                        String mixin = mixinOf(a);
                        if (mixin != null && !mixin.startsWith("org.kylebeep.")) return true;
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }
        return false;
    }

    public static boolean isMixed(Class<?> viewClass) {
        return viewClass != null && MIXED.get(viewClass);
    }

    private static boolean mixedType(EntityType<?> type) {
        Boolean known = TYPES.get(type);
        if (known != null) return known;
        boolean mixed = false;
        try {
            String name = VanillaEntities1122.mcc$legacyNameOf(type);
            Class<?> cls = name == null ? null : VanillaEntities1122.mcc$legacyClass(name);
            mixed = cls != null && isMixed(cls);
        } catch (RuntimeException | LinkageError e) {
            // not a vanilla legacy class
        }
        TYPES.put(type, mixed);
        if (mixed) any = true;
        if (mixed) LOG.info("1.12.2 mods' mixins on the legacy class of {}: its views get ticks, clicks, NBT and data sync", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type));
        return mixed;
    }

    /** The mixed view of a modern entity, or null when the entity has none (made on demand for mixed types). */
    private static Entity view(net.minecraft.world.entity.Entity modern, boolean create) {
        if (modern == null || !any && !create) return null;
        Entity v = VIEWS.get(modern);
        if (v != null) return v;
        if (!mixedType(modern.getType())) return null;
        v = create ? EntityBridge1122.wrap(modern) : EntityBridge1122.existing(modern);
        if (v == null || v.mcc$hosted() || !isMixed(v.getClass())) return null;
        VIEWS.put(modern, v);
        return v;
    }

    /** Called by {@link EntityBridge1122#wrap} for a new view: reads back what a mixed view saved. */
    public static void restore(Entity view, net.minecraft.world.entity.Entity modern) {
        if (view == null || modern == null || view.mcc$hosted() || !isMixed(view.getClass())) return;
        mixedType(modern.getType());
        any = true;
        VIEWS.put(modern, view);
        CompoundTag saved = modern.getPersistentData().getCompound(NBT_KEY);
        if (saved.isEmpty()) return;
        // what it could not read stays as saved: the half-read view is not written over it
        if (!forward(view, "reading the NBT of", () -> view.mcc$readEntityFromNBT(new NBTTagCompound(
                org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.entity(saved, view).copy())))) UNREAD.add(view);
        else KNOWN.add(view);
    }

    static void save(net.minecraft.world.entity.Entity modern, Entity view) {
        if (modern.level().isClientSide() || UNREAD.contains(view)) return;
        NBTTagCompound tag = new NBTTagCompound();
        boolean written = forward(view, "writing the NBT of", () -> view.mcc$writeEntityToNBT(tag));
        if (!tag.mcc$modern().isEmpty()) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(tag.mcc$modern(), view);
            modern.getPersistentData().put(NBT_KEY, tag.mcc$modern());
            KNOWN.add(view);
        } else if (written && KNOWN.contains(view)) {
            modern.getPersistentData().remove(NBT_KEY); // the mixins have nothing left to save
        }
    }

    private static void saveAll() {
        for (var e : new java.util.ArrayList<>(VIEWS.entrySet())) save(e.getKey(), e.getValue());
    }

    /** The views whose saved data could not be read. */
    private static final java.util.Set<Entity> UNREAD = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    /** The views that have read what is saved, or wrote it. */
    private static final java.util.Set<Entity> KNOWN = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    private static boolean forward(Entity view, String what, Runnable call) {
        Boolean previous = FORWARDING.get();
        FORWARDING.set(Boolean.TRUE);
        try {
            call.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            int n = FAILURES.incrementAndGet();
            if (n <= 5) LOG.warn("1.12.2 mixed view: {} {} failed", what, view.getClass().getName(), e);
            else if (n == 6) LOG.warn("1.12.2 mixed view: further failures are not logged");
        } finally {
            if (previous == null) FORWARDING.remove();
        }
        return false;
    }

    public static void register(net.neoforged.bus.api.IEventBus game) {
        LegacyNetwork.registerReceiver(FAMILY, MixedViews1122::receive);
        org.kylebeep.legacyconnector.core.ForeignData.add(new org.kylebeep.legacyconnector.core.ForeignData.Kind() {
            @Override
            public LegacyPayload changed(net.minecraft.world.entity.Entity modern) {
                Entity v = EntityBridge1122.existing(modern);
                return v == null || v.mcc$hosted() ? null : payload(modern, DataSync1122.changed(v));
            }

            @Override
            public LegacyPayload all(net.minecraft.world.entity.Entity modern) {
                Entity v = EntityBridge1122.existing(modern);
                if (v == null || v.mcc$hosted() || !isMixed(v.getClass()) && (v.getDataManager() == null || !v.getDataManager().mcc$foreign())) return null;
                return payload(modern, DataSync1122.encode(v));
            }
        });
        game.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) -> view(e.getEntity(), true));
        game.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (!any) return;
            var modern = e.getEntity();
            Entity v = view(modern, false);
            if (v == null) return;
            forward(v, "ticking", () -> {
                v.onUpdate();
                if (v instanceof EntityLivingBase l) l.onLivingUpdate();
            });
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) -> {
            Entity v = view(e.getTarget(), false);
            if (v == null || !(v instanceof EntityLiving living)) return;
            if (!(EntityBridge1122.wrap(e.getEntity()) instanceof EntityPlayer player)) return;
            boolean[] used = new boolean[1];
            Boolean[] sit = new Boolean[1];
            SIT_ORDER.set(sit);
            try {
                forward(v, "a click on", () -> used[0] = living.mcc$processInteract(player, EnumHand.mcc$of(e.getHand())));
            } finally {
                SIT_ORDER.remove();
            }
            if (used[0]) {
                if (sit[0] != null) sitOrder(v, sit[0]);
                e.setCancellationResult(InteractionResult.SUCCESS);
                e.setCanceled(true);
            }
        });
        // 1.12 ran the class's own onDeath and damageArmor; LOWEST: a death another mod cancels is none
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            var modern = e.getEntity();
            if (!any || modern.level().isClientSide()) return;
            if (!(view(modern, false) instanceof EntityLivingBase v) || !addedByMixin(v.getClass(), "onDeath", legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class)) return;
            DYING.set(v);
            try {
                forward(v, "the death of", () -> v.onDeath(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(e.getSource())));
            } finally {
                DYING.remove();
            }
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> {
            var modern = e.getEntity();
            // a player's armour is worn down by the modern step (LivingSteps1122)
            if (!any || modern.level().isClientSide() || modern instanceof net.minecraft.world.entity.player.Player
                    || e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) return;
            if (!(view(modern, false) instanceof EntityLivingBase v) || !addedByMixin(v.getClass(), "damageArmor", float.class)) return;
            forward(v, "damaging the armour of", () -> v.mcc$damageArmor(e.getOriginalDamage()));
        });
        game.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> saveAll());
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> saveAll());
        game.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> saveExisting(e.getEntity()));
    }

    /** Before an entity is written: what its mixed view, if it has one, wants kept. */
    public static void saveExisting(net.minecraft.world.entity.Entity modern) {
        if (!any) return;
        Entity v = VIEWS.get(modern);
        if (v != null) save(modern, v);
    }

    /** The client's new player (another dimension, a new life) starts with the values of the one before, as 1.12.2's did. */
    public static void takeOver(net.minecraft.world.entity.Entity before, net.minecraft.world.entity.Entity now) {
        Entity old = EntityBridge1122.existing(before);
        if (old == null || old.getDataManager() == null || !old.getDataManager().mcc$foreign()) return;
        var values = old.getDataManager().getAll();
        if (values != null && EntityBridge1122.wrap(now) instanceof Entity next && next.getDataManager() != null) next.getDataManager().setEntryValues(values);
    }

    private static LegacyPayload payload(net.minecraft.world.entity.Entity modern, CompoundTag data) {
        if (data == null) return null;
        // the revisions (id, revision pairs) go as text in the channel field, which this family does not use for routing
        StringBuilder revisions = new StringBuilder();
        for (int r : data.getIntArray("r")) revisions.append(revisions.isEmpty() ? "" : ",").append(r);
        return new LegacyPayload(FAMILY, revisions.toString(), modern.getId(), data.getByteArray("d"));
    }

    /** Client: data manager values of a view, from the server. */
    private static void receive(LegacyPayload payload, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> {
            var level = context.player() == null ? null : context.player().level();
            if (level == null || !level.isClientSide()) return;
            var modern = level.getEntity(payload.discriminator());
            Entity v = EntityBridge1122.wrap(modern);
            if (v == null || v.mcc$hosted()) return;
            CompoundTag tag = new CompoundTag();
            tag.putByteArray("d", payload.data());
            if (!payload.channel().isEmpty()) {
                try {
                    tag.putIntArray("r", java.util.Arrays.stream(payload.channel().split(",")).mapToInt(Integer::parseInt).toArray());
                } catch (NumberFormatException e) {
                    // every value counts as changed
                }
            }
            DataSync1122.apply(v, tag);
        });
    }
}
