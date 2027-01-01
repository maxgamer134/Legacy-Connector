package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36-47 registry overrides on NeoForge 1.21.1. On Forge a mod could register its own object under a name the registry already held, and
 * overrides were on by default. Forge reused the old entry's id, bound the name to the new object (the last registration wins), moved the block's
 * item form and, for POI types, the state map; Forge 43/47 also pointed the {@code Blocks}/{@code Items} statics at the replacement. NeoForge has no overrides ("Adding duplicate key"), so the layer takes the
 * slot over itself while the registry is still open:
 * <ul>
 *   <li>registries without intrusive holders (mob effects, POI types, the legacy enchantments): the existing holder is bound to the replacement, so
 *       {@code MobEffects.POISON} and every tag answer it;</li>
 *   <li>intrusive registries (blocks, items, block entity types): the replacement's own holder takes the name and the id; the old object's holder
 *       stays bound to the key and gets the same tags ({@code MappedRegistryOverrideMixin}), as Forge left it orphaned;</li>
 *   <li>blocks: the replacement must have the vanilla block's state properties in the same order (Forge's rule), else the override is refused;</li>
 *   <li>the old object still answers its key and id ({@link #oldKey}), so vanilla code holding a static of it (a block entity of
 *       {@code BlockEntityType.ENCHANTING_TABLE}) saves and syncs under the same name.</li>
 * </ul>
 * Several overrides of one name: the last wins, as on Forge. Ids and keys do not change, so saves and registry sync are unaffected.
 */
public final class RegistryOverrides1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");

    /** Replaced objects (by identity) to their key: they keep answering it. */
    private static final Map<Object, ResourceKey<?>> OLD = new IdentityHashMap<>();
    /** Holders of replaced intrusive entries, per registry: they get the tags of the entry that took their name. */
    private static final Map<Registry<?>, Map<ResourceKey<?>, Holder.Reference<?>>> OLD_HOLDERS = new IdentityHashMap<>();
    private static volatile boolean any;

    private RegistryOverrides1201() {}

    /** Whether any override was taken (the registry mixin's fast path). */
    public static boolean any() {
        return any;
    }

    /** The key a replaced object kept, or null. */
    public static ResourceKey<?> oldKey(Object value) {
        if (!any || value == null) return null;
        synchronized (OLD) {
            return OLD.get(value);
        }
    }

    /**
     * Takes the slot of {@code id} for {@code value}, as Forge's override did. False when it cannot: a frozen registry, a registry Forge did not let mods
     * override here (criteria triggers: vanilla code fires its own static trigger), a block with other state properties, or an intrusive registry where
     * the replacement has no holder of its own.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean take(MappedRegistry registry, ResourceLocation id, Object value) {
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.registryOverrides() || registry.frozen || registry.key().equals(Registries.TRIGGER_TYPE)) return false;
        ResourceKey key = ResourceKey.create(registry.key(), id);
        try {
            Map byKey = (Map) field("byKey").get(registry);
            Holder.Reference oldRef = (Holder.Reference) byKey.get(key);
            if (oldRef == null || !oldRef.isBound()) return false;
            Object old = oldRef.value();
            if (old == value) return false;
            if (old instanceof Block oldBlock && value instanceof Block newBlock && !sameStates(oldBlock, newBlock)) {
                LOG.warn("A mod overrides the vanilla block {} with {}, whose block states differ (Forge refused that too); the vanilla block stays", id,
                        value.getClass().getName());
                return false;
            }
            it.unimi.dsi.fastutil.objects.Reference2IntMap toId = (it.unimi.dsi.fastutil.objects.Reference2IntMap) field("toId").get(registry);
            int numeric = toId.getInt(old);
            if (numeric < 0) return false;
            Map intrusive = registry.unregisteredIntrusiveHolders;
            Holder.Reference ref;
            if (intrusive != null) {
                ref = (Holder.Reference) intrusive.remove(value);
                if (ref == null) return false;
                bindKey(ref, key);
            } else {
                bindValue(oldRef, value);
                ref = oldRef;
            }
            List byId = (List) field("byId").get(registry);
            byId.set(numeric, ref);
            toId.removeInt(old);
            toId.put(value, numeric);
            ((Map) field("byLocation").get(registry)).put(id, ref);
            byKey.put(key, ref);
            Map byValue = (Map) field("byValue").get(registry);
            byValue.remove(old);
            byValue.put(value, ref);
            synchronized (OLD) {
                OLD.put(old, key);
                if (ref != oldRef) OLD_HOLDERS.computeIfAbsent(registry, r -> new java.util.HashMap<>()).put(key, oldRef);
                any = true;
            }
            moveItemForm(registry, old, value);
            if (registry.key().equals(Registries.POINT_OF_INTEREST_TYPE)) {
                net.neoforged.neoforge.registries.GameData.getBlockStatePointOfInterestTypeMap().values().removeIf(h -> h == oldRef || h == ref);
            }
            addCallbacks(registry, numeric, key, value);
            rebindStatic(registry, old, value);
            LOG.info("A mod overrides the vanilla entry {} of {} with {}: it takes the name and id {}, as a Forge registry override did", id,
                    registry.key().location(), value.getClass().getName(), numeric);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Could not apply the override of {} in {}: {}", id, registry.key().location(), e.toString());
            return false;
        }
    }

    /**
     * Forge 43/47 rebound the public statics of {@code Blocks} and {@code Items} to the registry's current value (their vanilla object holders), so
     * {@code Blocks.CACTUS} answered the replacement. The field of the accepted override that held the vanilla object gets the replacement; a raw write,
     * since the fields are {@code static final} (switch: {@code registry.overrideStatics}).
     */
    private static void rebindStatic(MappedRegistry<?> registry, Object old, Object value) {
        Class<?> holder = registry.key().equals(Registries.BLOCK) ? net.minecraft.world.level.block.Blocks.class
                : registry.key().equals(Registries.ITEM) ? net.minecraft.world.item.Items.class : null;
        if (holder == null || !org.kylebeep.legacyconnector.core.LegacyConfig.registryOverrideStatics()) return;
        for (Field f : Declared.fields(holder)) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInstance(value)) continue;
            try {
                f.setAccessible(true);
                if (f.get(null) != old) continue;
                sun.misc.Unsafe unsafe = unsafe();
                unsafe.putObjectVolatile(unsafe.staticFieldBase(f), unsafe.staticFieldOffset(f), value);
                LOG.info("{}.{} now holds the replacement {}", holder.getSimpleName(), f.getName(), value.getClass().getName());
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("Could not point {}.{} at the replacement: {}", holder.getSimpleName(), f.getName(), e.toString());
            }
        }
    }

    private static sun.misc.Unsafe unsafe() throws ReflectiveOperationException {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }

    /** Forge's rule for vanilla block replacements: the same state properties with the same values, in the same order. */
    static boolean sameStates(Block oldBlock, Block newBlock) {
        if (oldBlock.getStateDefinition() == newBlock.getStateDefinition()) return true;
        List<Property<?>> a = List.copyOf(oldBlock.getStateDefinition().getProperties());
        List<Property<?>> b = List.copyOf(newBlock.getStateDefinition().getProperties());
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).getName().equals(b.get(i).getName()) || !a.get(i).getPossibleValues().equals(b.get(i).getPossibleValues())) return false;
        }
        return true;
    }

    /**
     * Item overrides: the old item leaves the block-to-item map (Forge's {@code removeFromBlockToItemMap}); the new block item is added by the registry's
     * own callback. A block whose item form was the old item and whose name now holds the new item's block maps to the new item, so a vanilla static of
     * the replaced block still has an item form.
     */
    private static void moveItemForm(MappedRegistry<?> registry, Object old, Object value) {
        if (!registry.key().equals(Registries.ITEM) || !(old instanceof Item)) return;
        Map<Block, Item> map = net.neoforged.neoforge.registries.GameData.getBlockItemMap();
        java.util.List<Block> freed = new java.util.ArrayList<>();
        map.entrySet().removeIf(e -> {
            if (e.getValue() != old) return false;
            freed.add(e.getKey());
            return true;
        });
        if (value instanceof BlockItem blockItem) {
            for (Block b : freed) {
                ResourceLocation name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b);
                if (name != null && name.equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()))) map.put(b, blockItem);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addCallbacks(MappedRegistry registry, int id, ResourceKey key, Object value) throws ReflectiveOperationException {
        if (ADD_CALLBACKS == null) {
            ADD_CALLBACKS = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("addCallbacks");
            ADD_CALLBACKS.setAccessible(true);
        }
        for (Object c : (List) ADD_CALLBACKS.get(registry)) {
            try {
                ((net.neoforged.neoforge.registries.callback.AddCallback) c).onAdd(registry, id, key, value);
            } catch (RuntimeException e) {
                LOG.warn("A registry callback refused the override {} of {}: {}", key.location(), registry.key().location(), e.toString());
            }
        }
    }

    /**
     * After the tags of a registry were bound: the holders of replaced intrusive entries get the tags of the entry that took their name (vanilla code
     * asking {@code Blocks.X.builtInRegistryHolder().is(tag)} answers as for the replacement).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void afterBindTags(Registry<?> registry) {
        Map<ResourceKey<?>, Holder.Reference<?>> holders;
        synchronized (OLD) {
            holders = OLD_HOLDERS.get(registry);
            if (holders == null) return;
            holders = Map.copyOf(holders);
        }
        for (Map.Entry<ResourceKey<?>, Holder.Reference<?>> e : holders.entrySet()) {
            Holder.Reference current = (Holder.Reference) ((Registry) registry).getHolder((ResourceKey) e.getKey()).orElse(null);
            if (current == null || current == e.getValue()) continue;
            try {
                bindTags(e.getValue(), current.tags().toList());
            } catch (ReflectiveOperationException | RuntimeException ex) {
                LOG.warn("Could not give the tags of {} to the replaced entry: {}", e.getKey().location(), ex.toString());
            }
        }
    }

    // ---- reflection

    private static final Map<String, Field> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();
    private static Field ADD_CALLBACKS;
    private static Method BIND_KEY, BIND_VALUE, BIND_TAGS;

    private static Field field(String name) {
        return FIELDS.computeIfAbsent(name, n -> ObfuscationReflectionHelper.findField(MappedRegistry.class, n));
    }

    /** Puts {@code value} in the place of the entry {@code key} of a registry that is not frozen: same holder, same id. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void replace(MappedRegistry registry, ResourceKey key, Object value) {
        if (registry.frozen) throw new IllegalStateException("Registry is already frozen (trying to replace " + key + ")");
        try {
            Holder.Reference ref = (Holder.Reference) ((Map) field("byKey").get(registry)).get(key);
            Object old = ref.value();
            if (old == value) return;
            var toId = (it.unimi.dsi.fastutil.objects.Reference2IntMap) field("toId").get(registry);
            Map byValue = (Map) field("byValue").get(registry);
            int numeric = toId.removeInt(old);
            byValue.remove(old);
            bindValue(ref, value);
            toId.put(value, numeric);
            byValue.put(value, ref);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not replace " + key, e);
        }
    }

    /** Holders of removed entries that still keep their place in {@code byId}, where the game allows no hole. */
    private static final java.util.Set<Holder.Reference<?>> REMOVED = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    /** The replaced objects of a registry with the key each had. */
    public static Map<Object, ResourceKey<?>> replaced(ResourceKey<?> registry) {
        if (!any) return Map.of();
        Map<Object, ResourceKey<?>> out = new IdentityHashMap<>();
        synchronized (OLD) {
            OLD.forEach((value, key) -> {
                if (key.registry().equals(registry.location())) out.put(value, key);
            });
        }
        return out;
    }

    /**
     * Takes an entry out of a registry, frozen or not, as a mod did with Forge's maps before it registers other entries. The game counts ids by
     * {@code byId}'s size and reads every place of it, so the holder leaves that list only when no later entry is behind it: entries added last and
     * removed again give their ids back, as Forge's did.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void remove(MappedRegistry registry, ResourceLocation name) {
        try {
            Holder.Reference ref = (Holder.Reference) ((Map) field("byLocation").get(registry)).remove(name);
            if (ref == null) return;
            Object value = ref.value();
            ((Map) field("byKey").get(registry)).remove(ref.key());
            ((Map) field("byValue").get(registry)).remove(value);
            ((it.unimi.dsi.fastutil.objects.Reference2IntMap) field("toId").get(registry)).removeInt(value);
            ((Map) field("registrationInfos").get(registry)).remove(ref.key());
            List byId = (List) field("byId").get(registry);
            synchronized (REMOVED) {
                REMOVED.add(ref);
                while (!byId.isEmpty() && REMOVED.remove(byId.get(byId.size() - 1))) byId.remove(byId.size() - 1);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not remove " + name + " from " + registry.key().location(), e);
        }
    }

    private static void bindKey(Holder.Reference<?> ref, ResourceKey<?> key) throws ReflectiveOperationException {
        if (BIND_KEY == null) {
            Method m = Holder.Reference.class.getDeclaredMethod("bindKey", ResourceKey.class);
            m.setAccessible(true);
            BIND_KEY = m;
        }
        BIND_KEY.invoke(ref, key);
    }

    private static void bindValue(Holder.Reference<?> ref, Object value) throws ReflectiveOperationException {
        if (BIND_VALUE == null) {
            Method m = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
            m.setAccessible(true);
            BIND_VALUE = m;
        }
        BIND_VALUE.invoke(ref, value);
    }

    private static void bindTags(Holder.Reference<?> ref, java.util.Collection<?> tags) throws ReflectiveOperationException {
        if (BIND_TAGS == null) {
            Method m = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            BIND_TAGS = m;
        }
        BIND_TAGS.invoke(ref, tags);
    }
}
