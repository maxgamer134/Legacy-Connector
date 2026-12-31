package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import net.minecraft.world.item.crafting.RecipeManager;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * {@code ObfuscationReflectionHelper.getPrivateValue/setPrivateValue} of a translated mod (stage D rows, 1.20.1 and older) on a game field that 1.21.1
 * no longer has in that shape. The same fields read or written directly go through the virtual field rows of {@code mc-calls.tsv}
 * ({@code $get$name}/{@code $set$name}); a reflective access by name answers with those same views here, every other name goes to NeoForge's helper.
 * <ul>
 *   <li>{@code RecipeManager.recipes}: recipes by type, then id (1.21.1 keeps a multimap of holders, {@code byType}), {@link LegacyRecipeMaps}.</li>
 *   <li>{@code RecipeManager.byName}: recipes by id as bare recipes (1.21.1 holds {@code RecipeHolder}s).</li>
 *   <li>{@code Item.maxDamage}, {@code Item.maxStackSize}: the item's default data components ({@link ItemComponentFields1201}).</li>
 *   <li>{@code RegistryObject.value} (Forge, now NeoForge's {@code DeferredHolder}): the bound entry or null.</li>
 *   <li>{@code PoiType.TYPE_BY_STATE} (1.16-1.18): a live view of the state-to-POI map in the old value type ({@link PoiStates1201}).</li>
 *   <li>{@code holders} of a registry (Forge 1.18.2's wrapper, then its holder helper): the registry's unregistered intrusive holders
 *   ({@link org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryHolders1182}).</li>
 *   <li>{@code ModContainer.configs} (Forge): the mod's configs by type, from FML's config tracker.</li>
 *   <li>Any other field 1.21.1 lacks that an access row answers: that row's helper ({@link FieldAccessRows1201}).</li>
 * </ul>
 */
public final class ReflectiveFields1201 {
    private ReflectiveFields1201() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object getPrivateValue(Class cls, Object instance, String name) {
        instance = receiver(instance);
        cls = declaring(cls, instance, name);
        Object view = view(cls, instance, name);
        if (view != null) return view;
        // a Forge field NeoForge has no counterpart for (Item.toolClasses, ItemStack.capNBT): its stand-in's value, as findField then get gives. Asked
        // first, since NeoForge's helper logs an error for each missing name before it throws (a mod reading one per item logged thousands)
        if (cls != null && name != null && !hasField(cls, name)) {
            java.lang.reflect.Field standIn = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(cls, name);
            if (standIn != null && standIn.getDeclaringClass() == org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.class
                    && standIn.getName().equals(name))
                return org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(standIn, instance);
            // a removed game field with an access row (a 1.18.2 carver's replaceableBlocks): its helper, before NeoForge's lookup logs the missing name
            // as an error the layer then reports as the mod's failure, although the row answers it
            FieldAccessRows1201.Accessor accessor = FieldAccessRows1201.find(cls, name);
            if (accessor != null) return accessor.get(instance);
        }
        FieldAccessRows1201.Accessor retyped = retyped(cls, name);
        if (retyped != null) return retyped.get(instance);
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(cls, instance, name);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException e) {
            // a field 1.21.1 no longer has: the helper of its access row, as a direct read gets (FieldAccessRows1201)
            FieldAccessRows1201.Accessor accessor = FieldAccessRows1201.find(cls, name);
            if (accessor != null) return accessor.get(instance);
            // a Forge field NeoForge has no counterpart for (Item.toolClasses, ItemStack.capNBT): its stand-in's value, as findField then get gives
            java.lang.reflect.Field standIn = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(cls, name);
            if (standIn != null && standIn.getDeclaringClass() == org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.class)
                return org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(standIn, instance);
            throw e;
        }
    }

    /**
     * The class to look a field up on: {@code cls}, unless the game has since moved the field down to the class the object really is (a player's
     * respawn position is {@code ServerPlayer}'s now), or up into a super class ({@code ReflectedFields1165.movedUp}), then that one.
     */
    static Class<?> declaring(Class<?> cls, Object instance, String name) {
        if (cls == null || name == null) return cls;
        if (hasField(cls, name)) {
            Class<?> up = cls;
            while (!declares(up, name)) up = up.getSuperclass();
            return up == cls || org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.movedUp(cls, name) == null ? cls : up;
        }
        if (instance == null || !cls.isInstance(instance)) return cls;
        for (Class<?> c = instance.getClass(); c != null && c != cls; c = c.getSuperclass()) {
            if (!c.getName().startsWith("net.minecraft.")) continue;
            for (java.lang.reflect.Field f : Declared.fields(c)) if (f.getName().equals(name)) return c;
        }
        return cls;
    }

    /** The access row of a field 1.21.1 kept by name but not by type ({@link FieldAccessRows1201#retyped}), or null. */
    private static FieldAccessRows1201.Accessor retyped(Class<?> cls, String name) {
        if (cls == null || name == null) return null;
        for (java.lang.reflect.Field f : Declared.fields(cls)) if (f.getName().equals(name)) return FieldAccessRows1201.retyped(f);
        return null;
    }

    /** Whether {@code cls} or a super class declares a field {@code name}. */
    static boolean hasField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) if (declares(c, name)) return true;
        return false;
    }

    private static boolean declares(Class<?> cls, String name) {
        for (java.lang.reflect.Field f : Declared.fields(cls)) if (f.getName().equals(name)) return true;
        return false;
    }

    private static final String FORGE_MODEL_BAKERY = "legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery";

    /**
     * The object a reflective access by name reads or writes: Forge 37 to 40's model bakery (the stand-in {@code ModelBakeEvent.getModelLoader()} hands
     * out, a subclass of {@code ModelBakery} there) stands for the game's bakery behind it (CTM reads {@code ModelBakery.unbakedCache} of it).
     */
    public static Object receiver(Object instance) {
        if (instance != null && instance.getClass().getName().equals(FORGE_MODEL_BAKERY)) {
            return legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery.toBakery(instance);
        }
        return instance;
    }

    /** True when the write was taken by a virtual field; false sends it to NeoForge's helper. */
    @SuppressWarnings("rawtypes")
    static boolean setVirtual(Class cls, Object instance, Object value, String name) {
        java.lang.reflect.Field component = legacyconnector.v1_20_1.ComponentFields1201.find(cls, name);
        if (component != null) {
            ItemComponentFields1201.set(component, instance, value);
            return true;
        }
        if (instance instanceof RecipeManager manager && RecipeManager.class.isAssignableFrom(cls) && "recipes".equals(name) && value instanceof Map map) {
            Round6Compat.setRecipes(manager, map);
            return true;
        }
        // a retyped field with a setter row: the write in the old type goes through it, as a direct one does
        FieldAccessRows1201.Accessor retyped = retyped(cls, name);
        if (retyped != null && retyped.setter() != null) {
            retyped.set(instance, value);
            return true;
        }
        return false;
    }

    /** The mod's configs by type, the last registered of a type as in Forge's {@code ModContainer.addConfig}. */
    static java.util.EnumMap<net.neoforged.fml.config.ModConfig.Type, net.neoforged.fml.config.ModConfig> byType(Iterable<net.neoforged.fml.config.ModConfig> configs) {
        java.util.EnumMap<net.neoforged.fml.config.ModConfig.Type, net.neoforged.fml.config.ModConfig> out = new java.util.EnumMap<>(net.neoforged.fml.config.ModConfig.Type.class);
        for (net.neoforged.fml.config.ModConfig config : configs) out.put(config.getType(), config);
        return out;
    }

    private static Object view(Class<?> cls, Object instance, String name) {
        java.lang.reflect.Field component = legacyconnector.v1_20_1.ComponentFields1201.find(cls, name);
        if (component != null) return ItemComponentFields1201.get(component, instance);
        if (instance instanceof RecipeManager manager && cls != null && RecipeManager.class.isAssignableFrom(cls)) {
            if ("recipes".equals(name)) return LegacyRecipeMaps.recipes(manager);
            if ("byName".equals(name)) return LegacyRecipeMaps.byName(manager);
        }
        // Forge's RegistryObject.value (the bound entry, null before registration): the layer's RegistryObject is NeoForge's DeferredHolder, which keeps a
        // holder instead; null-safe, as the field was
        if ("value".equals(name) && instance instanceof net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder && cls != null
                && cls.isAssignableFrom(net.neoforged.neoforge.registries.DeferredHolder.class)) {
            return holder.isBound() ? holder.get() : null;
        }
        // Forge's ModContainer.configs (type -> config): FML's tracker keeps them by mod id now; config screens list every mod's configs from it
        if ("configs".equals(name) && instance instanceof net.neoforged.fml.ModContainer container && !hasField(instance.getClass(), name)) {
            return byType(net.neoforged.fml.config.ModConfigs.getModConfigs(container.getModId()));
        }
        // Forge 1.18.2's registry wrapper field holders (a helper whose own holders field mapped objects to their holders)
        if ("holders".equals(name) && instance instanceof net.minecraft.core.MappedRegistry<?> registry && !hasField(instance.getClass(), name)) {
            return org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryHolders1182.of(registry);
        }
        if ("holders".equals(name) && instance instanceof org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryHolders1182 view) return view.holders;
        // PackRepository.sources: the live set, where a 1.16 client pack finder a mod adds replaces the game's finder (PackSources1165)
        if ("sources".equals(name) && instance instanceof net.minecraft.server.packs.repository.PackRepository repository) {
            return org.kylebeep.legacyconnector.v1_16_5.migrate.PackSources1165.view(repository);
        }
        // 1.16-1.18's PoiType.TYPE_BY_STATE (BlockState -> PoiType): a live view of 1.21.1's state map in PoiTypes
        if ("TYPE_BY_STATE".equals(name) && cls == net.minecraft.world.entity.ai.village.poi.PoiType.class) return PoiStates1201.VIEW;
        // ModelBakery.unbakedCache (1.20.1 and older): it held the block state variants too, now in topLevelModels
        if ("unbakedCache".equals(name) && instance instanceof net.minecraft.client.resources.model.ModelBakery bakery) return ModelLocationCompat.unbakedView(bakery);
        // loot fields that were arrays in 1.20.1 and are lists now: the array form the direct field reads already get (mc-calls.tsv rows)
        if (instance instanceof net.minecraft.world.level.storage.loot.LootPool pool) {
            if ("entries".equals(name)) return Round6Compat.poolEntries(pool);
            if ("conditions".equals(name)) return Round11Compat.poolConditions(pool);
        }
        if (instance instanceof net.minecraft.world.level.storage.loot.LootTable table && "functions".equals(name)) return Round11Compat.tableFunctions(table);
        if (instance instanceof net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer single && "functions".equals(name)) {
            return Round11Compat.entryFunctions(single);
        }
        if (instance instanceof net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer entry && "conditions".equals(name)) {
            return Round11Compat.entryConditions(entry);
        }
        return null;
    }
}
