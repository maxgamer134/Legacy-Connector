package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.ConfigFormat;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

/**
 * Stand-ins for Forge 1.20.1 members that translated mods look up by REFLECTION ({@code ObfuscationReflectionHelper.findMethod}) and that NeoForge 1.21.1
 * no longer has. The lookup ({@link Round7Compat#findMethod}) hands out one of these static methods; the mod's {@code Method.invoke(receiver, args)} (routed
 * to {@code Reflect1201.methodInvoke}) calls it with the receiver as the first argument. A stand-in of an instance method takes the receiver
 * first, one of a static method takes the old parameters only, and every type is the old declared one: a mod that turns the {@code Method} into a
 * {@code MethodHandle} ({@code Lookup.unreflect}) and calls {@code invokeExact} needs the very types of the original.
 *
 * <p>Known use: libraries that load their common config during mod construction, before FML 4 loads common configs ({@code ModConfig.setConfigData} and
 * {@code ConfigFileTypeHandler.setupConfigFile}, read reflectively by Zeta and similar config helpers).
 */
public final class ReflectiveAdapters1201 {
    private ReflectiveAdapters1201() {}

    /** The stand-in for a reflective lookup, or null when the member has none (the normal lookup runs). */
    public static Method find(Class<?> owner, String name, Class<?>... params) {
        try {
            if (owner == ModConfig.class && "setConfigData".equals(name) && params.length == 1 && params[0] == CommentedConfig.class)
                return ReflectiveAdapters1201.class.getMethod("setConfigData", ModConfig.class, CommentedConfig.class);
            // Forge's private ModConfig.fireEvent(IConfigEvent) (Configured fires a config's loading/reloading event through it); up to Forge 36 it took
            // the event itself, ModConfig.ModConfigEvent
            if (owner == ModConfig.class && "fireEvent".equals(name) && params.length == 1
                    && (params[0] == legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.class
                    || params[0] == net.neoforged.fml.event.config.ModConfigEvent.class))
                return ReflectiveAdapters1201.class.getMethod("fireEvent", ModConfig.class, params[0]);
            // Forge's private ConfigTracker.openConfig(config, basePath): a mod that resets a server config deletes its file and opens it again
            // through it (FML 4's takes a third path, the default configs)
            if (owner == net.neoforged.fml.config.ConfigTracker.class && "openConfig".equals(name) && params.length == 2 && params[0] == ModConfig.class
                    && params[1] == Path.class)
                return ReflectiveAdapters1201.class.getMethod("openConfig", owner, ModConfig.class, Path.class);
            if (owner == legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class && "setupConfigFile".equals(name) && params.length == 3
                    && params[0] == ModConfig.class && params[1] == Path.class && params[2] == ConfigFormat.class)
                return ReflectiveAdapters1201.class.getMethod("setupConfigFile", legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class,
                        ModConfig.class, Path.class, ConfigFormat.class);
            // Forge's RegistryObject is NeoForge's DeferredHolder: its private empty() and updateReference(registry | event) (Registrate reads all three in
            // RegistryEntry's static initializer; one missing lookup fails every Registrate mod)
            if (owner == net.neoforged.neoforge.registries.DeferredHolder.class && "empty".equals(name) && params.length == 0)
                return ReflectiveAdapters1201.class.getMethod("emptyHolder");
            if (owner == net.neoforged.neoforge.registries.DeferredHolder.class && "updateReference".equals(name) && params.length == 1)
                return ReflectiveAdapters1201.class.getMethod("updateReference", owner, updateReferenceArgument(params[0]));
            // Forge 36's private GameData.makeRegistry(key, type, defaultKey), called by reflection to make a defaulted registry of a mod's own
            if (owner == net.neoforged.neoforge.registries.GameData.class && "makeRegistry".equals(name) && params.length == 3
                    && params[0] == net.minecraft.resources.ResourceKey.class && params[1] == Class.class && params[2] == String.class)
                return ReflectiveAdapters1201.class.getMethod("gameDataMakeRegistry", net.minecraft.resources.ResourceKey.class, Class.class,
                        String.class);
            // 1.20.1's static JSON helpers of ShapedRecipe (keyFromJson, patternFromJson, shrink, dissolvePattern, itemFromJson, itemStackFromJson), looked
            // up by reflection by mods that parse a shaped pattern of their own; a direct call reaches the same stand-ins through mc-calls.tsv
            // RecipeManager.byType(type) up to 1.20.1 (Forge 36's func_215366_a): a map of the type's recipes by id; 1.21.1's returns a collection of
            // RecipeHolders, which the caller's cast to Map fails on (Patchouli 1.16 reads recipe pages through it). The view a direct call gets
            // (mc-calls.tsv of 1.20.1, RoundCompat.byType)
            if (owner == net.minecraft.world.item.crafting.RecipeManager.class && "byType".equals(name) && params.length == 1
                    && params[0] == net.minecraft.world.item.crafting.RecipeType.class)
                return ReflectiveAdapters1201.class.getMethod("recipeManagerByType", owner, net.minecraft.world.item.crafting.RecipeType.class);
            // ChunkGenerator.codec() / BiomeSource.codec() up to 1.20.1 answered a Codec; 1.21.1's answer a MapCodec, which the caller's cast to Codec fails on
            // (a mod asks a generator's codec to find its registry name). The Codec view of the map codec, as a direct call gets (mc-bridges.tsv, EntityCompat.toMapCodec)
            if (owner == net.minecraft.world.level.chunk.ChunkGenerator.class && "codec".equals(name) && params.length == 0)
                return ReflectiveAdapters1201.class.getMethod("chunkGeneratorCodec", owner);
            if (owner == net.minecraft.world.level.biome.BiomeSource.class && "codec".equals(name) && params.length == 0)
                return ReflectiveAdapters1201.class.getMethod("biomeSourceCodec", owner);
            // ChunkGenerator.getPlacementsForFeature(structure) of 1.18.2-1.19.2 (Forge m_208090_): 1.19.3 moved a structure's placements to
            // ChunkGeneratorStructureState. A lookup that only "succeeds" fails when called (Structure Gel reads it for its own placements); the
            // answer a direct call gets (mc-calls.tsv of 1.18.2, Generators1182.getPlacementsForFeature)
            if (owner != null && net.minecraft.world.level.chunk.ChunkGenerator.class.isAssignableFrom(owner) && "getPlacementsForFeature".equals(name)
                    && params.length == 1 && params[0] == net.minecraft.core.Holder.class)
                return ReflectiveAdapters1201.class.getMethod("chunkGeneratorPlacementsForFeature",
                        net.minecraft.world.level.chunk.ChunkGenerator.class, net.minecraft.core.Holder.class);
            // Forge's MobBucketItem.getFishType() (up to 1.20.1; NeoForge keeps the type in a private field): a mod that reads a bucket's mob type by
            // reflection got a lookup that failed when called; the answer a direct call gets (mc-calls.tsv of 1.20.1, RoundCompat.fishType)
            if (owner != null && net.minecraft.world.item.MobBucketItem.class.isAssignableFrom(owner) && "getFishType".equals(name) && params.length == 0)
                return ReflectiveAdapters1201.class.getMethod("mobBucketFishType", net.minecraft.world.item.MobBucketItem.class);
            // members of entities that 1.21.1 reshaped, looked up by reflection (a direct call gets the same through mc-calls.tsv / mc-bridges.tsv): a lookup
            // that only "succeeds" would fail when the mod calls it
            if (name.equals("onEffectUpdated") && params.length == 2 && params[0] == net.minecraft.world.effect.MobEffectInstance.class && params[1] == boolean.class
                    && owner != null && net.minecraft.world.entity.LivingEntity.class.isAssignableFrom(owner))
                return ReflectiveAdapters1201.class.getMethod("livingOnEffectUpdated", net.minecraft.world.entity.LivingEntity.class,
                        net.minecraft.world.effect.MobEffectInstance.class, boolean.class);
            if (name.equals("dropAllDeathLoot") && params.length == 1 && params[0] == net.minecraft.world.damagesource.DamageSource.class
                    && owner != null && net.minecraft.world.entity.LivingEntity.class.isAssignableFrom(owner))
                return ReflectiveAdapters1201.class.getMethod("livingDropAllDeathLoot", net.minecraft.world.entity.LivingEntity.class,
                        net.minecraft.world.damagesource.DamageSource.class);
            if (name.equals("getItemRaw") && params.length == 0 && owner == net.minecraft.world.entity.projectile.ThrowableItemProjectile.class)
                return ReflectiveAdapters1201.class.getMethod("throwableItemRaw", owner);
            // BuiltInLootTables.register(id), private static up to 1.20.1 (1.21.1's takes a ResourceKey): how mods without an access transformer registered
            // a loot table of their own, often in a static initialiser. A direct call gets the same (mc-calls.tsv of 1.20.1, LootTableCompat.lootTableId)
            if (owner == net.minecraft.world.level.storage.loot.BuiltInLootTables.class && "register".equals(name) && params.length == 1
                    && params[0] == net.minecraft.resources.ResourceLocation.class)
                return ReflectiveAdapters1201.class.getMethod("lootTableRegister", net.minecraft.resources.ResourceLocation.class);
            // CriteriaTriggers.register(trigger), private up to 1.13 and in every version called through reflection by mods without an access transformer
            // (1.21.1's takes a name): what a direct call gets (mc-calls.tsv of 1.20.1, MiscCompat.registerTrigger), under the id the trigger gives itself
            if (owner == net.minecraft.advancements.CriteriaTriggers.class && "register".equals(name) && params.length == 1
                    && params[0] == net.minecraft.advancements.CriterionTrigger.class)
                return ReflectiveAdapters1201.class.getMethod("criteriaRegister", net.minecraft.advancements.CriterionTrigger.class);
            // PoiType's private register(name, states, maxTickets, validRange) and registerBlockStates(type) of 1.14 to 1.16, which MCreator's villager
            // professions and dimension portals call in their register event (NeoForge maps a type's states when the type is registered)
            if (owner == net.minecraft.world.entity.ai.village.poi.PoiType.class && "register".equals(name) && params.length == 4
                    && params[0] == String.class && params[1] == java.util.Set.class && params[2] == int.class && params[3] == int.class)
                return ReflectiveAdapters1201.class.getMethod("poiRegister", String.class, java.util.Set.class, int.class, int.class);
            if (owner == net.minecraft.world.entity.ai.village.poi.PoiType.class && "registerBlockStates".equals(name) && params.length == 1
                    && params[0] == owner)
                return ReflectiveAdapters1201.class.getMethod("poiRegisterBlockStates", owner);
            if (owner == net.minecraft.world.item.crafting.ShapedRecipe.class) {
                Method shaped = shapedStatic(name, params);
                if (shaped != null) return shaped;
            }
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        return null;
    }

    /** 1.16's {@code LivingEntity.onEffectUpdated(effect, reapply)}: 1.21.1's takes the entity that caused it too (none). */
    public static void livingOnEffectUpdated(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.effect.MobEffectInstance effect, boolean reapply) {
        try {
            Method m = net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("onEffectUpdated", net.minecraft.world.effect.MobEffectInstance.class,
                    boolean.class, net.minecraft.world.entity.Entity.class);
            m.setAccessible(true);
            m.invoke(entity, effect, reapply, null);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Legacy Connector: LivingEntity.onEffectUpdated is not callable", e);
        }
    }

    /** {@code LivingEntity.dropAllDeathLoot(source)}: 1.21.1's takes the server level first (it only ever ran on the server). */
    public static void livingDropAllDeathLoot(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        try {
            Method m = net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("dropAllDeathLoot", net.minecraft.server.level.ServerLevel.class,
                    net.minecraft.world.damagesource.DamageSource.class);
            m.setAccessible(true);
            m.invoke(entity, level, source);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Legacy Connector: LivingEntity.dropAllDeathLoot is not callable", e);
        }
    }

    /** {@code CriteriaTriggers.register(trigger)} (static). */
    public static net.minecraft.advancements.CriterionTrigger<?> criteriaRegister(net.minecraft.advancements.CriterionTrigger<?> trigger) {
        return MiscCompat.registerTrigger(trigger);
    }

    /** {@code ThrowableItemProjectile.getItemRaw()} ({@link ThrownItems1201#rawItem}). */
    public static net.minecraft.world.item.ItemStack throwableItemRaw(net.minecraft.world.entity.projectile.ThrowableItemProjectile projectile) {
        return ThrownItems1201.rawItem(projectile);
    }

    /** {@code chunkGenerator.codec()} as 1.20.1 and older answered it: a Codec (the receiver comes first, as Method.invoke hands it on). */
    public static com.mojang.serialization.Codec<?> chunkGeneratorCodec(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        return mapCodecOf(net.minecraft.world.level.chunk.ChunkGenerator.class, generator);
    }

    /** {@code mobBucketItem.getFishType()} as Forge answered it up to 1.20.1 (the receiver comes first, as Method.invoke hands it on). */
    public static net.minecraft.world.entity.EntityType<?> mobBucketFishType(net.minecraft.world.item.MobBucketItem item) {
        return RoundCompat.fishType(item);
    }

    /** {@code chunkGenerator.getPlacementsForFeature(structure)} as 1.18.2-1.19.2 answered it (the receiver comes first, as Method.invoke hands it on). */
    @SuppressWarnings("rawtypes")
    public static java.util.List<?> chunkGeneratorPlacementsForFeature(net.minecraft.world.level.chunk.ChunkGenerator generator,
            net.minecraft.core.Holder structure) {
        return org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182.getPlacementsForFeature(generator, structure);
    }

    public static com.mojang.serialization.Codec<?> biomeSourceCodec(net.minecraft.world.level.biome.BiomeSource source) {
        return mapCodecOf(net.minecraft.world.level.biome.BiomeSource.class, source);
    }

    /** The protected {@code codec()} of a generator or biome source, as the Codec view of its map codec. */
    private static com.mojang.serialization.Codec<?> mapCodecOf(Class<?> owner, Object receiver) {
        try {
            java.lang.reflect.Method codec = owner.getDeclaredMethod("codec");
            codec.setAccessible(true);
            return ((com.mojang.serialization.MapCodec<?>) codec.invoke(receiver)).codec();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Legacy Connector: " + owner.getSimpleName() + ".codec() is not callable", e);
        }
    }

    private static Method shapedStatic(String name, Class<?>[] params) throws NoSuchMethodException {
        String key = name + java.util.Arrays.toString(params);
        return switch (key) {
            case "keyFromJson[class com.google.gson.JsonObject]" -> ReflectiveAdapters1201.class.getMethod("shapedKeyFromJson", com.google.gson.JsonObject.class);
            case "patternFromJson[class com.google.gson.JsonArray]" -> ReflectiveAdapters1201.class.getMethod("shapedPatternFromJson", com.google.gson.JsonArray.class);
            case "shrink[class [Ljava.lang.String;]" -> ReflectiveAdapters1201.class.getMethod("shapedShrink", String[].class);
            case "dissolvePattern[class [Ljava.lang.String;, interface java.util.Map, int, int]" ->
                    ReflectiveAdapters1201.class.getMethod("shapedDissolvePattern", String[].class, java.util.Map.class, int.class, int.class);
            case "itemFromJson[class com.google.gson.JsonObject]" -> ReflectiveAdapters1201.class.getMethod("shapedItemFromJson", com.google.gson.JsonObject.class);
            case "itemStackFromJson[class com.google.gson.JsonObject]" ->
                    ReflectiveAdapters1201.class.getMethod("shapedItemStackFromJson", com.google.gson.JsonObject.class);
            default -> null;
        };
    }

    /** {@code RecipeManager.byType(type)} as it was up to 1.20.1: the type's recipes by id (the receiver comes first, as Method.invoke hands it on).
     * Its declared type is the old one: a mod that unreflects the method calls the handle with invokeExact. */
    public static java.util.Map<net.minecraft.resources.ResourceLocation, net.minecraft.world.item.crafting.Recipe> recipeManagerByType(net.minecraft.world.item.crafting.RecipeManager manager,
            net.minecraft.world.item.crafting.RecipeType<?> type) {
        return RoundCompat.byType(manager, type);
    }

    /** {@code BuiltInLootTables.register(id)} as it was up to 1.20.1 (static). */
    public static net.minecraft.resources.ResourceLocation lootTableRegister(net.minecraft.resources.ResourceLocation id) {
        return LootTableCompat.lootTableId(id);
    }

    // ShapedRecipe statics

    public static java.util.Map<String, net.minecraft.world.item.crafting.Ingredient> shapedKeyFromJson(com.google.gson.JsonObject json) {
        return RecipeSerializerCompat.keyFromJson(json);
    }

    public static String[] shapedPatternFromJson(com.google.gson.JsonArray array) {
        return RecipeSerializerCompat.patternFromJson(array);
    }

    public static String[] shapedShrink(String[] pattern) {
        return RecipeSerializerCompat.shrink(pattern);
    }

    public static net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> shapedDissolvePattern(String[] pattern,
            java.util.Map<String, net.minecraft.world.item.crafting.Ingredient> keys, int width, int height) {
        return RecipeSerializerCompat.dissolvePattern(pattern, keys, width, height);
    }

    public static net.minecraft.world.item.Item shapedItemFromJson(com.google.gson.JsonObject json) {
        return RecipeSerializerCompat.itemFromJson(json);
    }

    public static net.minecraft.world.item.ItemStack shapedItemStackFromJson(com.google.gson.JsonObject json) {
        return legacyconnector.v1_20_1.ForgeApi1201.itemStackFromJson(json);
    }

    /**
     * {@code ModConfig.fireEvent(event)} (Forge 1.20.1, private): the config's loading, reloading or unloading event goes to the listeners of the mod that
     * owns the config, as {@code ModContainer.dispatchConfigEvent} does. Forge's {@code IConfigEvent} is unwrapped to the NeoForge event it stands for.
     */
    public static void fireEvent(ModConfig config, legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent event) {
        if (config == null) return;
        net.neoforged.fml.ModList.get().getModContainerById(config.getModId()).ifPresent(c -> FacadeCompat.dispatchConfigEvent(c, event));
    }

    /** {@code ModConfig.fireEvent(ModConfigEvent)} of Forge 32 to 36: the event itself, to the same listeners. */
    public static void fireEvent(ModConfig config, net.neoforged.fml.event.config.ModConfigEvent event) {
        if (config == null) return;
        net.neoforged.fml.ModList.get().getModContainerById(config.getModId()).ifPresent(c -> FacadeCompat.dispatchConfigEvent(c, event));
    }

    /**
     * {@code ConfigTracker.openConfig(config, basePath)} (Forge 1.16.5-1.20.1, private; the tracker is not used, FML 4's method is static): opens the config's file under the base path, made from the default configs or the spec's defaults when it is missing. Forge kept server
     * configs in the world's {@code serverconfig} folder, the path such a caller passes; FML 4 keeps them where it opened them (the config folder), so a
     * config that was open before is opened in its own folder again, and the default configs folder is offered as FML 4's server load does.
     */
    public static void openConfig(net.neoforged.fml.config.ConfigTracker tracker, ModConfig config, Path basePath) throws ReflectiveOperationException {
        Path base = basePath;
        try {
            Path open = config.getLoadedConfig() == null ? null : config.getFullPath().getParent();
            if (open != null) base = open;
        } catch (IllegalStateException inMemory) {
            // the defaults NeoForge gives before a world loads have no file: the caller's folder
        }
        Method open = net.neoforged.fml.config.ConfigTracker.class.getDeclaredMethod("openConfig", ModConfig.class, Path.class, Path.class);
        open.setAccessible(true);
        Path defaults = config.getType() == ModConfig.Type.SERVER
                ? net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(net.neoforged.fml.loading.FMLConfig.defaultConfigPath()) : null;
        try {
            open.invoke(null, config, base, defaults);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw e;
        }
    }

    /** The members a marker handed out by {@link #missing} stands for (weak identity keys: each lookup gets its own copy of the marker). */
    private static final java.util.Map<Method, String> MISSING = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final java.util.Set<String> MISSING_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The marker method: never called ({@code Early1201.methodInvoke} throws for it first). */
    public static void missingMember() {
        throw new IllegalStateException("missing member marker called directly");
    }

    /**
     * A reflective lookup of a Minecraft or NeoForge member 1.21.1 no longer has: like a direct call to such a member (soft-linked), the lookup
     * succeeds and the call fails. On Forge the lookup found the member; a mod that looks up several members in one static initializer (and calls
     * only some, guarded) failed whole on the first missing one. The answer is a marker; {@code Method.invoke} of it throws
     * {@link SoftLinkException} wrapped in an {@code InvocationTargetException}, as a failing call would.
     */
    public static Method missing(Class<?> owner, String name, Class<?>... params) {
        StringBuilder symbol = new StringBuilder(owner.getName()).append('.').append(name).append('(');
        for (int i = 0; params != null && i < params.length; i++) symbol.append(i == 0 ? "" : ",").append(params[i].getName());
        symbol.append(')');
        Method marker;
        try {
            marker = ReflectiveAdapters1201.class.getMethod("missingMember");
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        String s = symbol.toString();
        MISSING.put(marker, s);
        if (MISSING_LOGGED.add(s)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/SoftLink").warn(
                "Reflective lookup of {}: missing in 1.21.1, the lookup succeeds and a call fails", s);
        return marker;
    }

    /** The member a marker from {@link #missing} stands for, or null when {@code m} is not one. */
    public static String missingSymbol(Method m) {
        return m.getDeclaringClass() == ReflectiveAdapters1201.class && m.getName().equals("missingMember") ? MISSING.getOrDefault(m, "?") : null;
    }

    /** Made on first use: a holder tries to bind when it is built, which reads the registries (this class also serves the early config lookups). */
    private static final class EmptyHolder {
        static final net.neoforged.neoforge.registries.DeferredHolder<Object, Object> INSTANCE = net.neoforged.neoforge.registries.DeferredHolder.create(
                net.minecraft.resources.ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "empty")),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "empty"));
    }

    /**
     * {@code RegistryObject.empty()} (Forge 1.20.1, static): the one holder of nothing. It never binds (its registry does not exist), so as on Forge
     * {@code isPresent()} is false and {@code get()} throws.
     */
    public static net.neoforged.neoforge.registries.DeferredHolder<Object, Object> emptyHolder() {
        return EmptyHolder.INSTANCE;
    }

    /**
     * {@code RegistryObject.updateReference(IForgeRegistry | RegisterEvent)} (Forge 1.20.1, package-private): Forge pushed the registered value into the
     * object. A {@code DeferredHolder} looks its value up itself when first read, so there is nothing to push.
     */
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder, Object registryOrEvent) {
        // bound on access
    }

    /** {@code updateReference(IForgeRegistry)}, see {@link #updateReference(net.neoforged.neoforge.registries.DeferredHolder, Object)}. */
    @SuppressWarnings("rawtypes")
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder holder, legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry registry) {
        // bound on access
    }

    /** {@code updateReference(Registry)}, see {@link #updateReference(net.neoforged.neoforge.registries.DeferredHolder, Object)}. */
    @SuppressWarnings("rawtypes")
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder holder, net.minecraft.core.Registry registry) {
        // bound on access
    }

    /** {@code updateReference(ResourceLocation)}, see {@link #updateReference(net.neoforged.neoforge.registries.DeferredHolder, Object)}. */
    @SuppressWarnings("rawtypes")
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder holder, net.minecraft.resources.ResourceLocation registryName) {
        // bound on access
    }

    /** {@code updateReference(RegisterEvent)}, see {@link #updateReference(net.neoforged.neoforge.registries.DeferredHolder, Object)}. */
    @SuppressWarnings("rawtypes")
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder holder, net.neoforged.neoforge.registries.RegisterEvent event) {
        // bound on access
    }

    /** The declared parameter of the {@code updateReference} overload a lookup asked for (Object when Forge had none like it). */
    private static Class<?> updateReferenceArgument(Class<?> asked) {
        return asked == legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry.class || asked == net.minecraft.core.Registry.class
                || asked == net.minecraft.resources.ResourceLocation.class || asked == net.neoforged.neoforge.registries.RegisterEvent.class ? asked : Object.class;
    }

    /**
     * Forge 36's {@code GameData.makeRegistry(key, type, defaultKey)}: a builder with that name, type and default key (Forge also set the largest id
     * and the wrapper, which every NeoForge registry has). The mod creates it with {@code builder.create()} as usual.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder gameDataMakeRegistry(net.minecraft.resources.ResourceKey<?> key, Class<?> type, String defaultKey) {
        return legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder.of(key.location()).setType((Class) type)
                .setDefaultKey(net.minecraft.resources.ResourceLocation.parse(defaultKey));
    }

    /** Whether a method came from {@link #find}: see {@code Reflect1201.adapterArguments} for how it is called. */
    public static boolean isAdapter(Method method) {
        return method.getDeclaringClass() == ReflectiveAdapters1201.class;
    }

    /**
     * {@code ModConfig.setConfigData(CommentedConfig)} (Forge 1.20.1, package-private): the data a mod read itself becomes the spec's loaded config, so its
     * values can be read at once; FML 4 replaces it with its own copy when it loads the config type later. Values the spec does not accept are corrected
     * and saved, as Forge's {@code ModConfig.setConfigData} did through the spec.
     */
    public static void setConfigData(ModConfig config, CommentedConfig data) {
        if (config == null || data == null) return;
        setConfigData(config, data, data instanceof FileConfig file ? file.getNioPath()
                : net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(config.getFileName()));
    }

    /** {@link #setConfigData(ModConfig, CommentedConfig)} with the file the data is saved to ({@code null}: saving only fires the reloading event). */
    public static void setConfigData(ModConfig config, CommentedConfig data, Path path) {
        if (config == null || data == null) return;
        IConfigSpec spec = config.getSpec();
        IConfigSpec.ILoadedConfig loaded = storeConfigData(config, data, path);
        if (!spec.isCorrect(data)) {
            spec.correct(data);
            loaded.save();
        }
        spec.acceptConfig(loaded);
    }

    /**
     * A write of Forge's private {@code ModConfig.configData} field (a library that loads a config file itself, then hands it to the spec on its own):
     * the data becomes the config's loaded data, which {@code getConfigData()} answers. Nothing else: Forge's field held the data only.
     */
    public static void storeConfigData(ModConfig config, CommentedConfig data) {
        if (config == null || data == null) return;
        storeConfigData(config, data, data instanceof FileConfig file ? file.getNioPath()
                : net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(config.getFileName()));
    }

    private static IConfigSpec.ILoadedConfig storeConfigData(ModConfig config, CommentedConfig data, Path path) {
        IConfigSpec.ILoadedConfig loaded;
        try {
            loaded = (IConfigSpec.ILoadedConfig) loadedConfig().invoke(data, path, config);
        } catch (Throwable t) {
            throw new IllegalStateException("Cannot hand the config data of " + config.getFileName() + " to its spec", t);
        }
        try {
            // Forge's setConfigData replaced the config's data: getConfigData()/getLoadedConfig() answer the new data, as with FML's own loading
            loadedConfigSetter().invoke(config, loaded);
        } catch (Throwable t) {
            throw new IllegalStateException("Cannot hand the config data of " + config.getFileName() + " to its config", t);
        }
        return loaded;
    }

    private static volatile java.lang.invoke.MethodHandle loadedConfig;
    private static volatile java.lang.invoke.MethodHandle loadedConfigSetter;

    /** FML 4's package-private {@code ModConfig.loadedConfig} field (set by its tracker when it loads a file). */
    private static java.lang.invoke.MethodHandle loadedConfigSetter() throws ReflectiveOperationException {
        java.lang.invoke.MethodHandle handle = loadedConfigSetter;
        if (handle != null) return handle;
        Class<?> type = Class.forName("net.neoforged.fml.config.LoadedConfig", false, ModConfig.class.getClassLoader());
        handle = trustedLookup().findSetter(ModConfig.class, "loadedConfig", type);
        loadedConfigSetter = handle;
        return handle;
    }

    @SuppressWarnings({"deprecation", "removal"})
    private static java.lang.invoke.MethodHandles.Lookup trustedLookup() throws ReflectiveOperationException {
        java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        java.lang.reflect.Field implField = java.lang.invoke.MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
        return (java.lang.invoke.MethodHandles.Lookup) unsafe.getObject(unsafe.staticFieldBase(implField), unsafe.staticFieldOffset(implField));
    }

    /** FML 4's {@code LoadedConfig(CommentedConfig, Path, ModConfig)} (package-private; the only {@code ILoadedConfig} a spec accepts: the interface is sealed). */
    private static java.lang.invoke.MethodHandle loadedConfig() throws ReflectiveOperationException {
        java.lang.invoke.MethodHandle handle = loadedConfig;
        if (handle != null) return handle;
        java.lang.invoke.MethodHandles.Lookup trusted = trustedLookup();
        Class<?> type = Class.forName("net.neoforged.fml.config.LoadedConfig", false, ModConfig.class.getClassLoader());
        handle = trusted.findConstructor(type, java.lang.invoke.MethodType.methodType(void.class, CommentedConfig.class, Path.class, ModConfig.class));
        loadedConfig = handle;
        return handle;
    }

    /**
     * {@code ConfigFileTypeHandler.setupConfigFile(ModConfig, Path, ConfigFormat)} (Forge 1.20.1, the file-not-found action of a config file): writes the
     * spec's defaults to the missing file and answers true (the file exists now).
     */
    public static boolean setupConfigFile(legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler handler, ModConfig config, Path file,
            ConfigFormat<?> format) throws java.io.IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        CommentedConfig defaults = (CommentedConfig) format.createConfig();
        config.getSpec().correct(defaults);
        format.createWriter().write(defaults, file, WritingMode.REPLACE);
        return true;
    }

    /**
     * {@code PoiType.register(name, states, maxTickets, validRange)}: the type under that name, registered at once as the game did it. The mod's
     * following {@code event.getRegistry().register(type)} finds the same object under the same name, which the layer's registry ignores.
     */
    public static net.minecraft.world.entity.ai.village.poi.PoiType poiRegister(String name,
            java.util.Set<net.minecraft.world.level.block.state.BlockState> states, int maxTickets, int validRange) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE;
        var id = net.minecraft.resources.ResourceLocation.parse(name);
        if (registry.containsKey(id)) return registry.get(id);
        var type = new net.minecraft.world.entity.ai.village.poi.PoiType(java.util.Set.copyOf(states), maxTickets, validRange);
        org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.setRegistryName(type, id);
        return net.minecraft.core.Registry.register(registry, id, type);
    }

    public static net.minecraft.world.entity.ai.village.poi.PoiType poiRegisterBlockStates(net.minecraft.world.entity.ai.village.poi.PoiType type) {
        return type;
    }
}
