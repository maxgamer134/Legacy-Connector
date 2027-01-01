package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.ConfigFormat;
import java.lang.reflect.Method;
import java.nio.file.Path;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.neoforged.fml.config.ModConfig;
import org.junit.jupiter.api.Test;

/** Reflective lookups of Forge 1.20.1 config members (Zeta's early config load) get stand-ins with the types of the originals. */
class ReflectiveAdapters1201Test {
    @Test
    void forgeConfigMembersHaveStandIns() {
        Method set = Round7Compat.findMethod(ModConfig.class, "setConfigData", CommentedConfig.class);
        assertNotNull(set);
        assertTrue(ReflectiveAdapters1201.isAdapter(set));
        assertEquals(2, set.getParameterCount());
        Method setup = ReflectiveAdapters1201.find(legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class, "setupConfigFile",
                ModConfig.class, Path.class, ConfigFormat.class);
        assertNotNull(setup);
        assertEquals(boolean.class, setup.getReturnType());
        assertNull(ReflectiveAdapters1201.find(ModConfig.class, "getSpec"));
        // Forge's private ModConfig.fireEvent(IConfigEvent) (Configured's ConfigHelper reads it in its static initializer)
        Method fire = Round7Compat.findMethod(ModConfig.class, "fireEvent", legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.class);
        assertNotNull(fire);
        assertTrue(ReflectiveAdapters1201.isAdapter(fire));
        assertEquals(2, fire.getParameterCount());
    }

    /** An original as javap prints it: static or not, the class it was declared in, name, result, parameters. */
    private record Original(boolean isStatic, Class<?> owner, String name, Class<?> result, Class<?>... parameters) {
        java.lang.invoke.MethodType handleType() {
            var type = java.lang.invoke.MethodType.methodType(result, parameters);
            return isStatic ? type : type.insertParameterTypes(0, owner);
        }
    }

    /**
     * Read with {@code javap -p -s} from Minecraft 1.18.2, 1.19.2 and 1.20.1 (SRG names in the comments) and Forge 40.2.10, 43.3.13 and 47.4.0; the
     * two marked rows from 1.16.5 with Forge 36.2.39.
     */
    private static java.util.List<Original> originals() {
        var holder = net.neoforged.neoforge.registries.DeferredHolder.class; // Forge's RegistryObject
        var shaped = net.minecraft.world.item.crafting.ShapedRecipe.class;
        var id = net.minecraft.resources.ResourceLocation.class;
        var generator = net.minecraft.world.level.chunk.ChunkGenerator.class;
        var living = net.minecraft.world.entity.LivingEntity.class;
        var json = com.google.gson.JsonObject.class;
        var codec = com.mojang.serialization.Codec.class;
        var stack = net.minecraft.world.item.ItemStack.class;
        var trigger = net.minecraft.advancements.CriterionTrigger.class;
        var poi = net.minecraft.world.entity.ai.village.poi.PoiType.class;
        Class<?> map = java.util.Map.class, v = void.class, i = int.class;
        return java.util.List.of(
                new Original(false, ModConfig.class, "setConfigData", v, CommentedConfig.class),
                new Original(false, ModConfig.class, "fireEvent", v, legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.class),
                new Original(false, ModConfig.class, "fireEvent", v, net.neoforged.fml.event.config.ModConfigEvent.class), // 1.16.5
                new Original(false, net.neoforged.fml.config.ConfigTracker.class, "openConfig", v, ModConfig.class, Path.class),
                new Original(false, legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class, "setupConfigFile", boolean.class,
                        ModConfig.class, Path.class, ConfigFormat.class),
                new Original(true, holder, "empty", holder),
                new Original(false, holder, "updateReference", v, legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry.class),
                new Original(false, holder, "updateReference", v, net.minecraft.core.Registry.class),
                new Original(false, holder, "updateReference", v, id),
                new Original(false, holder, "updateReference", v, net.neoforged.neoforge.registries.RegisterEvent.class),
                new Original(true, net.neoforged.neoforge.registries.GameData.class, "makeRegistry", // 1.16.5
                        legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder.class, net.minecraft.resources.ResourceKey.class, Class.class,
                        String.class),
                new Original(false, net.minecraft.world.item.crafting.RecipeManager.class, "byType", map, // m_44054_
                        net.minecraft.world.item.crafting.RecipeType.class),
                new Original(false, generator, "codec", codec), // m_6909_
                new Original(false, net.minecraft.world.level.biome.BiomeSource.class, "codec", codec), // m_5820_
                new Original(false, generator, "getPlacementsForFeature", java.util.List.class, net.minecraft.core.Holder.class), // m_208090_ (1.18.2)
                new Original(false, net.minecraft.world.item.MobBucketItem.class, "getFishType", net.minecraft.world.entity.EntityType.class),
                new Original(false, living, "onEffectUpdated", v, net.minecraft.world.effect.MobEffectInstance.class, boolean.class), // func_70695_b (1.16.5)
                new Original(false, living, "dropAllDeathLoot", v, net.minecraft.world.damagesource.DamageSource.class), // m_6668_
                new Original(false, net.minecraft.world.entity.projectile.ThrowableItemProjectile.class, "getItemRaw", stack), // m_37454_
                new Original(true, net.minecraft.world.level.storage.loot.BuiltInLootTables.class, "register", id, id), // m_78769_
                new Original(true, net.minecraft.advancements.CriteriaTriggers.class, "register", trigger, trigger), // m_10595_
                new Original(true, poi, "register", poi, String.class, java.util.Set.class, i, i), // 1.14 to 1.16
                new Original(true, poi, "registerBlockStates", poi, poi),
                new Original(true, shaped, "keyFromJson", map, json), // m_44210_
                new Original(true, shaped, "patternFromJson", String[].class, com.google.gson.JsonArray.class), // m_44196_
                new Original(true, shaped, "shrink", String[].class, String[].class), // m_44186_
                new Original(true, shaped, "dissolvePattern", net.minecraft.core.NonNullList.class, String[].class, map, i, i), // m_44202_
                new Original(true, shaped, "itemFromJson", net.minecraft.world.item.Item.class, json), // m_151278_
                new Original(true, shaped, "itemStackFromJson", stack, json)); // m_151274_
    }

    /** A mod may turn the Method it found into a MethodHandle and call invokeExact, which compares every type with the original's. */
    @Test
    void everyStandInHasTheTypesOfItsOriginal() throws Exception {
        java.util.Set<Method> seen = new java.util.HashSet<>();
        for (Original o : originals()) {
            Method m = ReflectiveAdapters1201.find(o.owner(), o.name(), o.parameters());
            assertNotNull(m, o.name());
            assertEquals(o.handleType(), java.lang.invoke.MethodHandles.lookup().unreflect(m).asFixedArity().type(), o.owner().getSimpleName() + "." + o.name());
            seen.add(m);
        }
        // a new stand-in needs a row: the lookups name each one in a string
        String source = java.nio.file.Files.readString(Path.of("src/main/java/org/kylebeep/legacyconnector/v1_20_1/migrate/ReflectiveAdapters1201.java"));
        var names = new java.util.TreeSet<String>();
        var lookup = java.util.regex.Pattern.compile("ReflectiveAdapters1201\\.class\\s*\\.getMethod\\(\"(\\w+)\"").matcher(source);
        while (lookup.find()) names.add(lookup.group(1));
        names.remove("missingMember");
        assertEquals(names, new java.util.TreeSet<>(seen.stream().map(Method::getName).toList()));
        Method of1192 = org.kylebeep.legacyconnector.v1_19_2.migrate.ReflectiveAdapters1192.find(net.minecraft.world.level.chunk.ChunkGenerator.class,
                "getPlacementsForStructure", net.minecraft.core.Holder.class, net.minecraft.world.level.levelgen.RandomState.class);
        assertEquals(java.lang.invoke.MethodType.methodType(java.util.List.class, net.minecraft.world.level.chunk.ChunkGenerator.class,
                net.minecraft.core.Holder.class, net.minecraft.world.level.levelgen.RandomState.class),
                java.lang.invoke.MethodHandles.lookup().unreflect(of1192).type());
    }

    @Test
    void reshapedEntityMethodsHaveStandIns() {
        var living = net.minecraft.world.entity.LivingEntity.class;
        Method updated = Round7Compat.findMethod(living, "onEffectUpdated", net.minecraft.world.effect.MobEffectInstance.class, boolean.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(updated));
        Method loot = Round7Compat.findMethod(living, "dropAllDeathLoot", net.minecraft.world.damagesource.DamageSource.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(loot));
        Method raw = Round7Compat.findMethod(net.minecraft.world.entity.projectile.ThrowableItemProjectile.class, "getItemRaw");
        assertTrue(ReflectiveAdapters1201.isAdapter(raw));
    }

    @Test
    void aLootTableRegisteredByReflectionAnswersItsId() throws Exception {
        // private in 1.14.4 to 1.20.1: a mod without an access transformer calls it this way in a static initialiser
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lctest", "dungeon_loot");
        var tables = net.minecraft.world.level.storage.loot.BuiltInLootTables.class;
        Method byHelper = Round7Compat.findMethod(tables, "register", net.minecraft.resources.ResourceLocation.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(byHelper));
        assertEquals(id, legacyconnector.v1_20_1.Early1201.methodInvoke(byHelper, null, new Object[] {id}));
        Method byClass = legacyconnector.v1_20_1.Early1201.classGetDeclaredMethod(tables, "register", net.minecraft.resources.ResourceLocation.class);
        assertEquals(id, legacyconnector.v1_20_1.Reflect1201.methodInvoke(byClass, null, new Object[] {id}));
    }

    @Test
    void forgesPrivateConfigDataFieldHasAStandIn() throws Exception {
        // Kiwi loads its config files itself and writes them to ModConfig.configData before handing them to the spec
        java.lang.reflect.Field field = legacyconnector.v1_20_1.Early1201.classGetDeclaredField(ModConfig.class, "configData");
        assertTrue(ForgeConfigInternals1201.isStandIn(field));
        assertEquals(field, Round7Compat.findField(ModConfig.class, "configData"));
        // no config: nothing to store or read, and no failure
        legacyconnector.v1_20_1.Early1201.fieldSet(field, null, CommentedConfig.inMemory());
        assertNull(legacyconnector.v1_20_1.Early1201.fieldGet(field, null));
        assertNull(ForgeConfigInternals1201.configData, "the stand-in itself is never written");
        // the childConfig stand-in still answers childConfig
        java.lang.reflect.Field child = ForgeConfigInternals1201.childConfigField();
        assertNull(legacyconnector.v1_20_1.Early1201.fieldGet(child, null));
    }

    @Test
    void invokeHandsTheReceiverToTheStandInFirst() throws Exception {
        Method set = ReflectiveAdapters1201.find(ModConfig.class, "setConfigData", CommentedConfig.class);
        // a null config is ignored by the stand-in; a wrong argument layout would throw IllegalArgumentException
        assertNull(ForgeApi1201.methodInvoke(set, null, CommentedConfig.inMemory()));
    }

    @Test
    void forgeRegistryObjectMembersHaveStandIns() throws Exception {
        // Registrate's RegistryEntry static initializer: RegistryObject.empty() and the two updateReference overloads, looked up by reflection
        Method empty = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "empty");
        assertTrue(ReflectiveAdapters1201.isAdapter(empty));
        assertEquals(net.neoforged.neoforge.registries.DeferredHolder.class, empty.getReturnType());
        assertEquals(0, empty.getParameterCount(), "static: no receiver");
        // building the holder needs the game's registries (it tries to bind); the in-game run covers it
        Method update = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "updateReference",
                net.neoforged.neoforge.registries.RegisterEvent.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(update));
        assertNull(ForgeApi1201.methodInvoke(update, null, (Object) null));
    }

    @Test
    void forgesPrivateOpenConfigHasAStandIn() throws Exception {
        // a server config reset (delete the file, open it again) looks up Forge's ConfigTracker.openConfig(ModConfig, Path); FML 4's takes a third path
        Method open = legacyconnector.v1_20_1.Early1201.classGetDeclaredMethod(net.neoforged.fml.config.ConfigTracker.class, "openConfig", ModConfig.class,
                Path.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(open));
        assertEquals(3, open.getParameterCount(), "an instance method: takes the tracker first");
        // FML 4's own three-argument method, which the stand-in calls, is still there
        assertNotNull(net.neoforged.fml.config.ConfigTracker.class.getDeclaredMethod("openConfig", ModConfig.class, Path.class, Path.class));
    }

    @Test
    void aTriggerRegisteredThroughReflectionHasAStandIn() throws Exception {
        // CriteriaTriggers.register(trigger) was private up to 1.13; 1.21.1's takes the name first
        Method register = Round7Compat.findMethod(net.minecraft.advancements.CriteriaTriggers.class, "register", net.minecraft.advancements.CriterionTrigger.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(register));
        assertEquals(1, register.getParameterCount(), "static: no receiver");
    }

    @Test
    void otherMethodsAreInvokedUnchanged() throws Exception {
        Method length = String.class.getMethod("length");
        assertEquals(3, ForgeApi1201.methodInvoke(length, "abc"));
    }

    @Test
    void aMissingGameMemberIsFoundAndFailsWhenCalled() {
        Method m = Round7Compat.findMethod(net.minecraft.core.BlockPos.class, "noSuchMemberIn1211", net.minecraft.core.BlockPos.class, boolean.class);
        assertTrue(ReflectiveAdapters1201.missingSymbol(m).contains("noSuchMemberIn1211"));
        var thrown = org.junit.jupiter.api.Assertions.assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> legacyconnector.v1_20_1.Early1201.methodInvoke(m, null, null, true));
        assertTrue(thrown.getCause() instanceof SoftLinkException);
        org.junit.jupiter.api.Assertions.assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> legacyconnector.v1_20_1.Reflect1201.methodInvoke(m, null, null, true));
    }

    @Test
    void aMissingMemberOfANonGameClassStillFailsTheLookup() {
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> Round7Compat.findMethod(ReflectiveAdapters1201Test.class, "noSuchMember"));
    }

    @Test
    void registrateHolderLookupsHaveStandIns() throws Exception {
        // Registrate's RegistryEntry.<clinit>: RegistryObject.empty() and the two updateReference overloads, read reflectively
        // (the holder itself looks its registry up when it is made, which needs a bootstrapped game: checked in the client run)
        Method empty = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "empty");
        assertTrue(ReflectiveAdapters1201.isAdapter(empty));
        assertEquals(net.neoforged.neoforge.registries.DeferredHolder.class, empty.getReturnType());
        Method update = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "updateReference",
                net.neoforged.neoforge.registries.RegisterEvent.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(update));
        assertNull(ForgeApi1201.methodInvoke(update, null, (Object) null));
    }
}
