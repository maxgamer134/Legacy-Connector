package org.kylebeep.legacyconnector.v1_20_1;

import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.objectweb.asm.Type;

/**
 * The events a listener of an abstract parent event gets. Forge delivered every child of the class a listener named, whoever declared the child; NeoForge
 * refuses a listener on an abstract event, so the layer registers it for the children instead. They are found in the scan data of all loaded mods:
 * NeoForge's own, the layer's Forge events ({@code LivingHurtEvent}, {@code LivingTickEvent}) and events mods declare below a Forge one.
 */
public final class ParentEvents1201 {
    private ParentEvents1201() {}

    /**
     * NeoForge events a Forge listener of a parent never got. The first group is posted by the layer in its Forge shape, which is below the same parent, so
     * the listener would get both; the second has no counterpart in Forge 1.20.1.
     */
    static final Set<String> NOT_IN_FORGE = Set.of(
            "net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent",
            "net.neoforged.neoforge.event.entity.living.LivingDamageEvent$Pre",
            "net.neoforged.neoforge.event.entity.living.LivingDamageEvent$Post",
            "net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent",
            "net.neoforged.neoforge.event.entity.living.EffectParticleModificationEvent",
            "net.neoforged.neoforge.event.entity.living.MobDespawnEvent",
            "net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent",
            "net.neoforged.neoforge.event.entity.player.PlayerEvent$LoadFromFile",
            "net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent",
            "net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent",
            "net.neoforged.neoforge.event.level.BlockGrowFeatureEvent",
            "net.neoforged.neoforge.event.tick.EntityTickEvent$Pre",
            "net.neoforged.neoforge.event.tick.EntityTickEvent$Post",
            "net.neoforged.neoforge.event.tick.PlayerTickEvent$Pre",
            "net.neoforged.neoforge.event.tick.PlayerTickEvent$Post",

            "net.neoforged.neoforge.event.enchanting.EnchantedBlockLootEvent",
            "net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent",
            "net.neoforged.neoforge.event.entity.living.ArmorHurtEvent",
            "net.neoforged.neoforge.event.entity.living.GetEquipmentDropChanceEvent",
            "net.neoforged.neoforge.event.entity.player.ClientInformationUpdatedEvent",
            "net.neoforged.neoforge.event.entity.player.PlayerEnchantItemEvent",
            "net.neoforged.neoforge.event.entity.player.PlayerHeartTypeEvent",
            "net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent",
            "net.neoforged.neoforge.event.StatAwardEvent",
            "net.neoforged.neoforge.event.entity.player.SweepAttackEvent",
            "net.neoforged.neoforge.event.level.BlockDropsEvent",
            "net.neoforged.neoforge.event.level.ExplosionKnockbackEvent");

    /** Event class to its direct children, internal names, of all loaded mods; null until the mods are scanned. */
    private static volatile Map<String, List<String>> children;

    /** The names of all classes below {@code base} in the loaded mods, or null when the scan does not know the class (an FML event, a unit test). */
    public static Collection<String> below(Class<?> base) {
        Map<String, List<String>> known = children;
        if (known == null) {
            ModList mods = ModList.get();
            if (mods == null) return null;
            Map<Type, List<Type>> all = new HashMap<>();
            for (var scan : mods.getAllScanData())
                for (var c : scan.getClasses()) if (c.parent() != null) all.computeIfAbsent(c.parent(), k -> new ArrayList<>(2)).add(c.clazz());
            children = known = events(all);
        }
        String root = base.getName().replace('.', '/');
        if (!known.containsKey(root)) return null;
        Set<String> out = new LinkedHashSet<>();
        ArrayDeque<String> open = new ArrayDeque<>(List.of(root));
        while (!open.isEmpty()) for (String c : known.getOrDefault(open.poll(), List.of())) if (out.add(c)) open.add(c);
        return out;
    }

    /** The part of a class tree that hangs on the bus's {@code Event}; the rest (every class of every mod) is not kept. */
    static Map<String, List<String>> events(Map<Type, List<Type>> all) {
        Map<String, List<String>> out = new HashMap<>();
        Set<Type> seen = new LinkedHashSet<>();
        ArrayDeque<Type> open = new ArrayDeque<>(List.of(Type.getType(Event.class)));
        while (!open.isEmpty()) {
            Type t = open.poll();
            List<Type> below = all.get(t);
            if (below == null || !seen.add(t)) continue;
            out.put(t.getInternalName(), below.stream().map(Type::getInternalName).toList());
            open.addAll(below);
        }
        return out;
    }

    /** Whether the bus takes the class: it refuses, for listeners and for posting alike, one with an abstract parent below a concrete event. */
    private static boolean accepted(Class<?> type) {
        boolean abstractBelow = false;
        for (Class<?> p = type.getSuperclass(); p != null && p != Object.class; p = p.getSuperclass()) {
            // read upwards: once a parent is abstract, everything above it has to be
            if (!Modifier.isAbstract(p.getModifiers())) {
                if (abstractBelow) return false;
            } else abstractBelow = true;
        }
        return true;
    }

    /**
     * The classes of {@code candidates} to register for a listener of {@code base}: concrete, and none that has a concrete parent below the base, as NeoForge
     * passes such an event on to its parent's listeners itself (a listener of {@code BlockEvent} got {@code EntityMultiPlaceEvent} twice).
     */
    @SuppressWarnings("unchecked")
    public static List<Class<? extends Event>> registered(Class<? extends Event> base, Collection<Class<?>> candidates) {
        Set<Class<? extends Event>> out = new LinkedHashSet<>();
        for (Class<?> c : candidates) {
            if (c == base || c.isInterface() || !base.isAssignableFrom(c) || Modifier.isAbstract(c.getModifiers())) continue;
            // a mod bus event is never posted on the bus of a game bus parent, and that bus refuses it
            if (IModBusEvent.class.isAssignableFrom(c) && !IModBusEvent.class.isAssignableFrom(base)) continue;
            // a listener of the NeoForge event's own two-part parent (LivingDamageEvent of 1.21.1) names it and gets it; PlayerEvent is Forge's parent too
            if (NOT_IN_FORGE.contains(c.getName()) && (c.getDeclaringClass() != base || base == PlayerEvent.class)) continue;
            if (!accepted(c)) continue;
            boolean passedOn = false;
            for (Class<?> p = c.getSuperclass(); p != null && p != base; p = p.getSuperclass()) passedOn |= !Modifier.isAbstract(p.getModifiers());
            if (!passedOn) out.add((Class<? extends Event>) c);
        }
        return List.copyOf(out);
    }
}
