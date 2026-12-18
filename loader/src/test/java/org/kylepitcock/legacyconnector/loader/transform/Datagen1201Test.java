package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Data generation code is emptied; the rest of a jar stays as it was. */
class Datagen1201Test implements Opcodes {
    private static ClassNode cls(String name, String superName) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = superName;
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc, String owner, String call) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        if (owner != null) m.instructions.add(new MethodInsnNode(INVOKESTATIC, owner, call, "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 1;
        m.maxLocals = 4;
        n.methods.add(m);
        return m;
    }

    /** A subclass of another jar's builder-nested parameter class is run-time code; one of its builder's result class is data generation. */
    @Test
    void subclassOfAnotherJarsBuilderParamsIsKept() {
        ClassNode params = cls("m/RollingParams", "o/recipe/ProcessingRecipeBuilder$ProcessingRecipeParams");
        method(params, ACC_PUBLIC, "getID", "()Ljava/lang/Object;", null, null);
        ClassNode result = cls("m/MyResult", "o/recipe/ProcessingRecipeBuilder$DataGenResult");
        method(result, ACC_PUBLIC, "serialize", "()V", null, null);

        Datagen1201.apply(List.of(params, result));

        assertEquals("o/recipe/ProcessingRecipeBuilder$ProcessingRecipeParams", params.superName);
        assertEquals(1, params.methods.size());
        assertEquals("java/lang/Object", result.superName);
        assertTrue(Datagen1201.runtimeClassOfBuilder("o/recipe/ProcessingRecipeBuilder$ProcessingRecipeParams"));
        assertTrue(!Datagen1201.runtimeClassOfBuilder("o/recipe/ShapedRecipeBuilder$Result"));
        assertTrue(!Datagen1201.runtimeClassOfBuilder("net/minecraft/data/recipes/ShapedRecipeBuilder$Params"));
    }

    /** A run-time method taking PropertyDispatch's QuadFunction (a block's sound type computed through one) keeps its body: it is not data generation. */
    @Test
    void aMethodTakingAPropertyDispatchFunctionIsKept() {
        ClassNode block = cls("m/block/TexturedBlock", "java/lang/Object");
        MethodNode m = method(block, ACC_PUBLIC, "soundType", "(Lnet/minecraft/data/models/blockstates/PropertyDispatch$QuadFunction;)Ljava/lang/Object;",
                "m/block/Util", "work");
        Datagen1201.apply(List.of(block));
        boolean callKept = false;
        for (var in : m.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals("m/block/Util")) callKept = true;
        assertTrue(callKept);
        assertTrue(Datagen1201.plainFunctionType("net/minecraft/data/models/blockstates/PropertyDispatch$TriFunction"));
        assertTrue(!Datagen1201.plainFunctionType("net/minecraft/data/models/blockstates/PropertyDispatch"));
    }

    /**
     * A run-time method that fills a generated resource pack with vanilla's JSON model builders (GTCEu's renderer {@code reinitModels}: a
     * {@code DelegatedModel} per item, {@code BlockModelGenerators.createSimpleBlock} per block) keeps its body; a recipe provider still empties a method.
     */
    @Test
    void aMethodBuildingModelJsonAtRunTimeIsKept() {
        ClassNode renderer = cls("m/client/ItemRenderer", "java/lang/Object");
        MethodNode reinit = new MethodNode(ACC_PUBLIC | ACC_STATIC, "reinitModels", "()V", null, null);
        reinit.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "net/minecraft/data/models/model/DelegatedModel"));
        reinit.instructions.add(new InsnNode(POP));
        reinit.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/data/models/BlockModelGenerators", "createSimpleBlock",
                "(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/data/models/blockstates/MultiVariantGenerator;", false));
        reinit.instructions.add(new InsnNode(POP));
        reinit.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/pack/DynamicPack", "addItemModel", "()V", false));
        reinit.instructions.add(new InsnNode(RETURN));
        renderer.methods.add(reinit);
        MethodNode recipes = method(renderer, ACC_PUBLIC | ACC_STATIC, "recipes", "()V", "net/minecraft/data/recipes/RecipeProvider", "has");

        Datagen1201.apply(List.of(renderer));

        assertEquals(6, reinit.instructions.size(), "kept");
        assertEquals(1, recipes.instructions.size(), "a recipe provider is still data generation");
        assertTrue(Datagen1201.runtimeJsonBuilder("net/minecraft/data/models/blockstates/Variant"));
        assertTrue(!Datagen1201.runtimeJsonBuilder("net/minecraft/data/models/BlockModelGenerators"));
    }

    @Test
    void providerClassBecomesShellKeepingStaticConstants() {
        ClassNode provider = cls("m/data/MyRecipes", "net/minecraft/data/recipes/RecipeProvider");
        provider.fields.add(new FieldNode(ACC_PRIVATE, "output", "Ljava/lang/Object;", null, null));
        provider.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "TAG", "Ljava/lang/String;", null, null));
        method(provider, ACC_PUBLIC, "<init>", "(Lnet/minecraft/data/PackOutput;)V", "net/minecraft/data/recipes/RecipeProvider", "<init>");
        method(provider, ACC_PUBLIC, "<init>", "()V", "net/minecraft/data/recipes/RecipeProvider", "<init>");
        method(provider, ACC_PUBLIC, "buildRecipes", "(Ljava/util/function/Consumer;)V", "net/minecraft/data/recipes/RecipeProvider", "has");
        method(provider, ACC_PUBLIC | ACC_STATIC, "<clinit>", "()V", null, null);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider));

        assertEquals(1, stats.classes);
        assertEquals("java/lang/Object", provider.superName);
        assertEquals(1, provider.fields.size());
        assertEquals("TAG", provider.fields.get(0).name);
        List<String> names = new ArrayList<>();
        for (MethodNode m : provider.methods) names.add(m.name);
        assertEquals(List.of("<init>", "<clinit>"), names); // the constructor taking a PackOutput is gone, the plain one does nothing
        assertEquals(RETURN, provider.methods.get(0).instructions.getLast().getOpcode());
    }

    /** A lambda typed with the jar's provider interface that returns a shell links only if the shell still implements it (Registrate's ProviderType). */
    @Test
    void shellKeepsTheJarsOwnInterfacesOnly() {
        ClassNode api = cls("m/data/ModProvider", "java/lang/Object");
        api.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        api.interfaces = new ArrayList<>(List.of("net/minecraft/data/DataProvider"));
        ClassNode provider = cls("m/data/ModItemModels", "net/neoforged/neoforge/client/model/generators/ItemModelProvider");
        provider.interfaces = new ArrayList<>(List.of("m/data/ModProvider", "net/minecraft/data/DataProvider"));
        method(provider, ACC_PUBLIC, "<init>", "()V", null, null);

        Datagen1201.apply(List.of(api, provider));

        assertEquals("java/lang/Object", provider.superName);
        assertEquals(List.of("m/data/ModProvider"), provider.interfaces);
        assertEquals(List.of(), api.interfaces);
    }

    @Test
    void aClassImplementingAFactoryNestedInAnotherJarsBuilderIsRunTimeCode() {
        // Create's ProcessingRecipeBuilder$ProcessingRecipeFactory is what its recipe serializers take at run time: an add-on's factory implementing it, and the
        // registration that builds the add-on's serializer with it, are not data generation (the serializer's supplier returned null)
        String factoryApi = "lib/recipe/ProcessingRecipeBuilder$ProcessingRecipeFactory";
        ClassNode factory = cls("a/recipe/RollingFactory", "java/lang/Object");
        factory.interfaces.add(factoryApi);
        MethodNode create = method(factory, ACC_PUBLIC, "create", "(Llib/recipe/ProcessingRecipeBuilder$ProcessingRecipeParams;)Ljava/lang/Object;", null, null);
        ClassNode registry = cls("a/Registry", "java/lang/Object");
        MethodNode supplier = new MethodNode(ACC_PRIVATE | ACC_STATIC, "lambda$static$1", "()Ljava/lang/Object;", null, null);
        supplier.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "a/recipe/RollingFactory"));
        supplier.instructions.add(new InsnNode(DUP));
        supplier.instructions.add(new MethodInsnNode(INVOKESPECIAL, "a/recipe/RollingFactory", "<init>", "()V", false));
        supplier.instructions.add(new InsnNode(ARETURN));
        registry.methods.add(supplier);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(factory, registry));

        assertEquals(0, stats.classes, "nothing is data generation");
        assertEquals(List.of(factoryApi), factory.interfaces);
        assertTrue(factory.methods.contains(create));
        assertEquals(NEW, supplier.instructions.getFirst().getOpcode(), "the supplier still builds the factory");
    }

    @Test
    void aShellKeepsASuperClassOfAnotherModJar() {
        // GTCEu's GTBlockstateProvider extends Registrate's RegistrateBlockstateProvider (a shell in Registrate's own jar that still implements
        // RegistrateProvider); a lambda in GregTechDatagen, run at run time, returns it as a RegistrateProvider
        String registrateBase = "lib/providers/RegistrateBlockstateProvider";
        ClassNode provider = cls("a/provider/ModBlockstateProvider", registrateBase);
        provider.methods.add(new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null));
        ClassNode other = cls("a/provider/ModLangProvider", "net/minecraft/data/DataProvider$Thing");
        other.interfaces.add("net/minecraft/data/DataProvider");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider, other), registrateBase::equals);
        assertEquals(2, stats.classes, "both are providers");

        assertEquals(registrateBase, provider.superName, "another mod jar's class stays the super class");
        assertEquals("java/lang/Object", other.superName, "a game class is still dropped");
    }

    @Test
    void aRunTimeClassImplementingAnotherJarsRecipeProviderInterfaceIsKept() {
        // Industrial Foregoing's ConveyorUpgradeFactory implements Titanium's IRecipeProvider (it contributes the upgrade's recipe) and is the run-time factory
        // of every conveyor upgrade; its subclasses are constructed in a static initializer
        String recipes = "lib/api/IRecipeProvider";
        ClassNode base = cls("a/api/UpgradeFactory", "java/lang/Object");
        base.access |= ACC_ABSTRACT;
        base.interfaces.add(recipes);
        MethodNode create = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "create", "(Ljava/lang/Object;Lnet/minecraft/core/Direction;)Ljava/lang/Object;", null, null);
        base.methods.add(create);
        method(base, ACC_PUBLIC, "getUpgradeItem", "()Lnet/minecraft/world/item/Item;", null, null);
        method(base, ACC_PUBLIC, "registerRecipe", "(Ljava/util/function/Consumer;)V", null, null);
        ClassNode sub = cls("a/upgrade/Extraction$Factory", "a/api/UpgradeFactory");
        MethodNode ctor = method(sub, ACC_PUBLIC, "<init>", "()V", null, null);
        // a class implementing only that interface is not judged by the interface's name either (another jar's interface never is)
        ClassNode provider = cls("a/data/Recipes", "java/lang/Object");
        provider.interfaces.add(recipes);
        method(provider, ACC_PUBLIC, "registerRecipe", "(Ljava/util/function/Consumer;)V", null, null);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(base, sub, provider));

        assertEquals(0, stats.classes, "another jar's interface makes no data generator");
        assertEquals(List.of(recipes), base.interfaces);
        assertTrue(base.methods.contains(create));
        assertEquals(RETURN, ctor.instructions.getFirst().getOpcode(), "the factory's constructor still runs");
    }

    @Test
    void nestedRuntimeClassOfProviderIsKept() {
        ClassNode provider = cls("m/data/MyLootModifiers", "net/neoforged/neoforge/common/data/GlobalLootModifierProvider");
        ClassNode modifier = cls("m/data/MyLootModifiers$Inject", "net/neoforged/neoforge/common/loot/LootModifier");
        ClassNode helper = cls("m/data/MyLootModifiers$Helper", "java/lang/Object");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider, modifier, helper));

        assertEquals(2, stats.classes);
        assertEquals("net/neoforged/neoforge/common/loot/LootModifier", modifier.superName);
    }

    @Test
    void runtimeRecipeInDatagenPackageIsKept() {
        ClassNode recipe = cls("m/datagen/custom/ClearRecipe", "net/minecraft/world/item/crafting/ShapelessRecipe");
        ClassNode serializer = cls("m/datagen/custom/ClearRecipe$Serializer", "net/minecraft/world/item/crafting/ShapelessRecipe$Serializer");
        ClassNode provider = cls("m/datagen/MyRecipes", "net/minecraft/data/recipes/RecipeProvider");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(recipe, serializer, provider));

        assertEquals(1, stats.classes);
        assertEquals("net/minecraft/world/item/crafting/ShapelessRecipe", recipe.superName);
        assertEquals("net/minecraft/world/item/crafting/ShapelessRecipe$Serializer", serializer.superName);
    }

    @Test
    void gatherDataHandlerAndDatagenOnlyHelpersReturnImmediately() {
        ClassNode mod = cls("m/Mod", "java/lang/Object");
        MethodNode gather = method(mod, ACC_PUBLIC | ACC_STATIC, "gather", "(Lnet/neoforged/neoforge/data/event/GatherDataEvent;)V", "m/Foo", "bar");
        MethodNode helper = method(mod, ACC_PUBLIC | ACC_STATIC, "helper", "()V", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode normal = method(mod, ACC_PUBLIC | ACC_STATIC, "normal", "()V", "m/Foo", "bar");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(mod));

        assertEquals(0, stats.classes);
        assertEquals(2, stats.methods);
        assertEquals(1, gather.instructions.size());
        assertEquals(1, helper.instructions.size());
        assertEquals(2, normal.instructions.size());
        assertTrue(mod.methods.contains(normal));
    }

    /**
     * Registrate's {@code FluidBuilder.defaultLang()} only queues a data generation entry, but {@code create} chains {@code .defaultLang().defaultSource()} at
     * run time: an emptied builder step returns the builder, not null (an NPE failed every fluid of the mods using it). Other emptied methods return null.
     */
    @Test
    void anEmptiedBuilderStepReturnsItsBuilder() {
        ClassNode base = cls("m/AbstractBuilder", "java/lang/Object");
        ClassNode builder = cls("m/FluidBuilder", "m/AbstractBuilder");
        MethodNode own = method(builder, ACC_PUBLIC, "defaultLang", "()Lm/FluidBuilder;", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode inherited = method(builder, ACC_PUBLIC, "lang", "()Lm/AbstractBuilder;", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode other = method(builder, ACC_PUBLIC, "name", "()Ljava/lang/String;", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode factory = method(builder, ACC_PUBLIC | ACC_STATIC, "make", "()Lm/FluidBuilder;", "net/minecraft/data/recipes/RecipeProvider", "has");

        Datagen1201.apply(List.of(base, builder));

        assertEquals(ALOAD, own.instructions.getFirst().getOpcode());
        assertEquals(ALOAD, inherited.instructions.getFirst().getOpcode());
        assertEquals(ACONST_NULL, other.instructions.getFirst().getOpcode());
        assertEquals(ACONST_NULL, factory.instructions.getFirst().getOpcode(), "a static method has no receiver");
    }

    @Test
    void anEmptiedFluentBuilderStepReturnsItsBuilder() {
        ClassNode base = cls("m/AbstractBuilder", "java/lang/Object");
        base.interfaces.add("m/Builder");
        ClassNode fluid = cls("m/FluidBuilder", "m/AbstractBuilder");
        // lang(...) records a lang provider callback: datagen only, but the chain continues on its result
        MethodNode lang = method(base, ACC_PUBLIC, "lang", "(Ljava/lang/String;)Lm/AbstractBuilder;", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode setData = method(fluid, ACC_PUBLIC, "setData", "(Ljava/lang/String;)Lm/Builder;", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode other = method(fluid, ACC_PUBLIC, "provider", "()Ljava/lang/String;", "net/minecraft/data/recipes/RecipeProvider", "has");
        MethodNode stat = method(fluid, ACC_PUBLIC | ACC_STATIC, "make", "()Lm/FluidBuilder;", "net/minecraft/data/recipes/RecipeProvider", "has");

        Datagen1201.apply(List.of(base, fluid));

        assertEquals(ALOAD, lang.instructions.getFirst().getOpcode());
        assertEquals(ALOAD, setData.instructions.getFirst().getOpcode());   // an interface of its super class
        assertEquals(ACONST_NULL, other.instructions.getFirst().getOpcode());
        assertEquals(ACONST_NULL, stat.instructions.getFirst().getOpcode()); // no receiver
    }

    @Test
    void queryingDatagenModeDoesNotEmptyRuntimeFactory() {
        ClassNode mod = cls("m/RegistryFactory", "java/lang/Object");
        MethodNode factory = new MethodNode(ACC_PUBLIC | ACC_STATIC, "create", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        MethodInsnNode query = new MethodInsnNode(INVOKESTATIC, "net/neoforged/neoforge/data/loading/DatagenModLoader", "isRunningDataGen", "()Z", false);
        factory.instructions.add(query);
        factory.instructions.add(new InsnNode(POP));
        factory.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        factory.instructions.add(new InsnNode(ARETURN));
        mod.methods.add(factory);

        assertEquals(0, Datagen1201.apply(List.of(mod)).methods);
        assertEquals(4, factory.instructions.size());
        assertTrue(factory.instructions.contains(query));
    }

    /**
     * Vanilla's recipe builders are run-time API (a dynamic pack building a recipe per wood type keeps that code), but a static helper of a recipe provider
     * that builds recipes is data generation: it calls the provider's own helpers, which the shell no longer has.
     */
    @Test
    void recipeBuildersAreDatagenOnlyInsideAProvider() {
        ClassNode provider = cls("m/gen/Recipes", "net/minecraft/data/recipes/RecipeProvider");
        MethodNode planks = method(provider, ACC_PROTECTED | ACC_STATIC, "planksFromLogs", "(Ljava/util/function/Consumer;)V",
                "net/minecraft/data/recipes/ShapelessRecipeBuilder", "shapeless");
        ClassNode dynamic = cls("m/pack/WoodRecipes", "java/lang/Object");
        MethodNode similar = method(dynamic, ACC_PUBLIC | ACC_STATIC, "createSimilar", "(Ljava/util/function/Consumer;)V",
                "net/minecraft/data/recipes/ShapelessRecipeBuilder", "shapeless");

        Datagen1201.apply(List.of(provider, dynamic));

        assertEquals(RETURN, planks.instructions.getFirst().getOpcode());
        assertEquals(1, planks.instructions.size());
        assertEquals(2, similar.instructions.size(), "kept");
    }

    /**
     * The advancement builder is run-time API (guide books sync advancements as builders), but a provider's static helper that writes advancements with
     * it is data generation; a 1.19 advancement tab ({@code Consumer<Consumer<Advancement>>}) is a data generation class.
     */
    @Test
    void advancementsWrittenByAProviderOrATabAreDatagen() {
        ClassNode provider = cls("m/gen/Advancements", "net/minecraft/data/advancements/AdvancementProvider");
        MethodNode main = method(provider, ACC_PRIVATE | ACC_STATIC, "mainAdvancements", "(Ljava/util/function/Consumer;)V",
                "net/minecraft/advancements/Advancement$Builder", "advancement");
        ClassNode sync = cls("m/book/Sync", "java/lang/Object");
        MethodNode read = method(sync, ACC_PUBLIC | ACC_STATIC, "read", "()V", "net/minecraft/advancements/Advancement$Builder", "advancement");
        ClassNode tab = cls("m/data/Tab", "java/lang/Object");
        tab.interfaces = new ArrayList<>(List.of("java/util/function/Consumer"));
        tab.signature = "Ljava/lang/Object;Ljava/util/function/Consumer<Ljava/util/function/Consumer<Lnet/minecraft/advancements/AdvancementHolder;>;>;";
        ClassNode plain = cls("m/misc/Listener", "java/lang/Object");
        plain.interfaces = new ArrayList<>(List.of("java/util/function/Consumer"));
        plain.signature = "Ljava/lang/Object;Ljava/util/function/Consumer<Ljava/lang/String;>;";

        Datagen1201.apply(List.of(provider, sync));

        assertEquals(1, main.instructions.size());
        assertEquals(2, read.instructions.size(), "kept outside a provider");
        assertTrue(Datagen1201.advancementTab(tab));
        assertFalse(Datagen1201.advancementTab(plain));
    }

    /** A static accessor or lambda of a provider shell that calls one of the shell's instance methods (gone with the shell) is emptied too. */
    @Test
    void aShellsStaticAccessorToItsRemovedMethodsIsEmptied() {
        ClassNode provider = cls("m/gen/Recipes", "net/minecraft/data/recipes/RecipeProvider");
        method(provider, ACC_PRIVATE, "smithing", "()V", "m/Foo", "bar");
        MethodNode access = new MethodNode(ACC_STATIC | ACC_SYNTHETIC, "access$000", "(Lm/gen/Recipes;)V", null, null);
        access.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        access.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "m/gen/Recipes", "smithing", "()V", false));
        access.instructions.add(new InsnNode(RETURN));
        provider.methods.add(access);
        MethodNode constant = method(provider, ACC_PUBLIC | ACC_STATIC, "tag", "()V", "m/Foo", "bar");

        Datagen1201.apply(List.of(provider));

        assertEquals(1, access.instructions.size());
        assertEquals(2, constant.instructions.size(), "a static helper that calls nothing of the shell is kept");
    }

    /**
     * A vanilla recipe result (the layer's stand-in) is held and returned at run time (a dynamic pack), but a class extending one, or code making one with
     * 1.20.1's constructor, is data generation.
     */
    @Test
    void makingOrExtendingAVanillaRecipeResultIsDatagen() {
        String result = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyRecipeResult";
        ClassNode own = cls("m/recipes/ClearRecipeBuilder$Result", result);
        ClassNode wrapper = cls("m/recipes/Wrapper", "java/lang/Object");
        MethodNode make = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "()Ljava/lang/Object;", null, null);
        make.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, result));
        make.instructions.add(new InsnNode(ARETURN));
        wrapper.methods.add(make);
        MethodNode hold = new MethodNode(ACC_PUBLIC | ACC_STATIC, "hold", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        hold.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        hold.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, result));
        hold.instructions.add(new InsnNode(ARETURN));
        wrapper.methods.add(hold);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(own, wrapper));

        assertTrue(stats.shells.contains("m/recipes/ClearRecipeBuilder$Result"));
        assertEquals(2, make.instructions.size(), "emptied: null returned");
        assertEquals(ACONST_NULL, make.instructions.getFirst().getOpcode());
        assertEquals(3, hold.instructions.size(), "kept");
    }

    /** A loot viewer reads which MISC entities still have a loot table from {@code EntityLootSubProvider.SPECIAL_LOOT_TABLE_TYPES}: kept. */
    @Test
    void readingTheSpecialLootEntityTypesIsKept() {
        ClassNode mod = cls("m/MobTables", "java/lang/Object");
        MethodNode check = new MethodNode(ACC_PRIVATE | ACC_STATIC, "isNonLiving", "(Lnet/minecraft/world/entity/EntityType;)Z", null, null);
        check.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "net/minecraft/data/loot/EntityLootSubProvider", "SPECIAL_LOOT_TABLE_TYPES", "Ljava/util/Set;"));
        check.instructions.add(new InsnNode(POP));
        check.instructions.add(new InsnNode(ICONST_0));
        check.instructions.add(new InsnNode(IRETURN));
        mod.methods.add(check);

        assertEquals(0, Datagen1201.apply(List.of(mod)).methods);
        assertEquals(4, check.instructions.size());
    }

    /** 1.20.1's loot data key {@code LootDataId} is run-time API (the layer's stand-in): a helper using it is kept. */
    @Test
    void helpersUsingLootDataIdAreKept() {
        ClassNode mod = cls("m/LootDataHelper", "java/lang/Object");
        MethodNode helper = method(mod, ACC_PUBLIC | ACC_STATIC, "validateLoot",
                "(Ljava/lang/Object;)V", "net/minecraft/world/level/storage/loot/LootDataId", "toString");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(mod));

        assertEquals(0, stats.methods);
        assertEquals(2, helper.instructions.size());
    }

    @Test
    void nestedClassesOfAShellAreShellsToo() {
        ClassNode outer = cls("m/gen/LootProvider", "net/minecraft/data/loot/LootTableProvider");
        ClassNode inner = cls("m/gen/LootProvider$Blocks", "java/lang/Object");
        inner.interfaces = new ArrayList<>(List.of("java/lang/Runnable"));

        Datagen1201.Stats stats = Datagen1201.apply(List.of(outer, inner));

        assertEquals(2, stats.classes);
        assertTrue(inner.interfaces.isEmpty());
    }
    /** {@code builder.blockstate(new Gen()::generate)} at registration (generate inherited from a library class): the shell can be built, and the reference points to a stub of the registering class. */
    @Test
    void methodReferenceToAShellMethodGetsAStubOfTheReferringClass() {
        ClassNode gen = cls("m/datagen/HalfGen", "other/lib/SpecialBlockStateGen");
        method(gen, ACC_PUBLIC, "<init>", "()V", null, null);
        ClassNode blocks = cls("m/registry/Blocks", "java/lang/Object");
        MethodNode clinit = new MethodNode(ACC_STATIC, "<clinit>", "()V", null, null);
        org.objectweb.asm.Handle bootstrap = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.Type sam = org.objectweb.asm.Type.getMethodType("(Ljava/lang/Object;Ljava/lang/Object;)V");
        org.objectweb.asm.Type inst = org.objectweb.asm.Type.getMethodType("(Lother/lib/Ctx;Lother/lib/Prov;)V");
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "(Lm/datagen/HalfGen;)Lother/lib/BiConsumer;", bootstrap,
                sam, new org.objectweb.asm.Handle(H_INVOKEVIRTUAL, "other/lib/SpecialBlockStateGen", "generate", "(Lother/lib/Ctx;Lother/lib/Prov;)V", false), inst);
        clinit.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "m/datagen/HalfGen"));
        clinit.instructions.add(new InsnNode(DUP));
        clinit.instructions.add(new MethodInsnNode(INVOKESPECIAL, "m/datagen/HalfGen", "<init>", "()V", false));
        clinit.instructions.add(indy);
        clinit.instructions.add(new InsnNode(POP));
        clinit.instructions.add(new InsnNode(RETURN));
        blocks.methods.add(clinit);

        Datagen1201.apply(List.of(gen, blocks));

        assertEquals("java/lang/Object", gen.superName);
        assertEquals(RETURN, gen.methods.get(0).instructions.getLast().getOpcode());
        org.objectweb.asm.Handle impl = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, impl.getTag());
        assertEquals("m/registry/Blocks", impl.getOwner());
        assertEquals("(Lm/datagen/HalfGen;Lother/lib/Ctx;Lother/lib/Prov;)V", impl.getDesc());
        assertTrue(blocks.methods.stream().anyMatch(m -> m.name.equals(impl.getName()) && m.desc.equals(impl.getDesc())));
    }
    /** {@code handler.addProvider(Provider::new)} with a constructor of data generation types, which the shell drops: the reference points to a stub. */
    @Test
    void constructorReferenceToADroppedShellConstructorGetsAStub() {
        ClassNode gen = cls("m/data/TextureProvider", "net/minecraft/data/models/ModelProvider");
        method(gen, ACC_PUBLIC, "<init>", "(Lnet/minecraft/data/DataGenerator;)V", null, null);
        ClassNode main = cls("m/Main", "java/lang/Object");
        MethodNode init = new MethodNode(ACC_STATIC, "registerGenerators", "()V", null, null);
        org.objectweb.asm.Handle bootstrap = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("apply", "()Ljava/util/function/Function;", bootstrap,
                org.objectweb.asm.Type.getMethodType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                new org.objectweb.asm.Handle(H_NEWINVOKESPECIAL, "m/data/TextureProvider", "<init>", "(Lnet/minecraft/data/DataGenerator;)V", false),
                org.objectweb.asm.Type.getMethodType("(Lnet/minecraft/data/DataGenerator;)Lm/data/TextureProvider;"));
        init.instructions.add(indy);
        init.instructions.add(new InsnNode(POP));
        init.instructions.add(new InsnNode(RETURN));
        main.methods.add(init);

        Datagen1201.apply(List.of(gen, main));

        assertTrue(gen.methods.isEmpty(), "the constructor of data generation types is dropped");
        org.objectweb.asm.Handle impl = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, impl.getTag());
        assertEquals("m/Main", impl.getOwner());
        assertEquals("(Lnet/minecraft/data/DataGenerator;)Lm/data/TextureProvider;", impl.getDesc());
        assertTrue(!impl.getName().contains("<") && !impl.getName().contains(">"), "a legal method name: " + impl.getName());
        assertTrue(main.methods.stream().anyMatch(m -> m.name.equals(impl.getName()) && m.desc.equals(impl.getDesc())));
    }

    /**
     * A library's interface named like a provider (Titanium's IRecipeProvider) does not make the game classes implementing it data generators; the
     * game's DataProvider and an interface in a datagen package still do.
     */
    @Test
    void anotherJarsInterfaceNamedLikeAProviderKeepsItsImplementors() {
        ClassNode factory = cls("m/conveyor/UpgradeFactory", "java/lang/Object");
        factory.interfaces = new java.util.ArrayList<>(List.of("lib/api/IRecipeProvider"));
        ClassNode upgrade = cls("m/conveyor/Upgrade$Factory", "m/conveyor/UpgradeFactory");
        ClassNode provider = cls("m/gen/Things", "java/lang/Object");
        provider.interfaces = new java.util.ArrayList<>(List.of("net/minecraft/data/DataProvider"));
        ClassNode libDatagen = cls("m/gen/More", "java/lang/Object");
        libDatagen.interfaces = new java.util.ArrayList<>(List.of("lib/datagen/IGenerator"));

        Datagen1201.Stats stats = Datagen1201.apply(List.of(factory, upgrade, provider, libDatagen));

        assertEquals(2, stats.classes);
        assertEquals(List.of("lib/api/IRecipeProvider"), factory.interfaces);
        assertEquals("m/conveyor/UpgradeFactory", upgrade.superName);
        assertTrue(provider.interfaces.isEmpty());
        assertTrue(libDatagen.interfaces.isEmpty());
    }

    /** A global loot modifier kept in a package called datagen extends a run time class: it stays code (its codec is read when the data packs load). */
    @Test
    void runtimeClassInADatagenPackageStays() {
        ClassNode modifier = cls("m/datagen/helpers/MergeTablesModifier", "net/neoforged/neoforge/common/loot/LootModifier");
        ClassNode provider = cls("m/datagen/ModLootModifiers", "net/neoforged/neoforge/common/data/GlobalLootModifierProvider");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(modifier, provider));

        assertEquals(1, stats.classes);
        assertEquals("net/neoforged/neoforge/common/loot/LootModifier", modifier.superName);
        assertEquals("java/lang/Object", provider.superName);
    }

    /** Registrate 1.19's {@code defaultLoot()} is {@code loot(RegistrateBlockLootTables::dropSelf)}: an unbound reference to a method of 1.19.2's BlockLoot, gone in 1.19.3. */
    @Test
    void unboundReferenceToAVanillaDatagenMethodGetsAStub() {
        ClassNode builder = cls("m/builders/BlockBuilder", "java/lang/Object");
        MethodNode loot = new MethodNode(ACC_PUBLIC, "defaultLoot", "()Ljava/lang/Object;", null, null);
        org.objectweb.asm.Handle bootstrap = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "()Lm/util/NonNullBiConsumer;", bootstrap,
                org.objectweb.asm.Type.getMethodType("(Ljava/lang/Object;Ljava/lang/Object;)V"),
                new org.objectweb.asm.Handle(H_INVOKEVIRTUAL, "net/minecraft/data/loot/BlockLoot", "dropSelf", "(Lnet/minecraft/world/level/block/Block;)V", false),
                org.objectweb.asm.Type.getMethodType("(Lm/providers/RegistrateBlockLootTables;Lnet/minecraft/world/level/block/Block;)V"));
        loot.instructions.add(indy);
        loot.instructions.add(new InsnNode(ARETURN));
        builder.methods.add(loot);

        Datagen1201.apply(List.of(builder));

        org.objectweb.asm.Handle impl = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, impl.getTag());
        assertEquals("m/builders/BlockBuilder", impl.getOwner());
        assertEquals("(Lm/providers/RegistrateBlockLootTables;Lnet/minecraft/world/level/block/Block;)V", impl.getDesc());
    }

    @Test
    void aShellKeepsTheJarsOwnShellInterfaces() {
        // Registrate: interface RegistrateProvider extends DataProvider; class RegistrateItemModelProvider extends ItemModelProvider implements RegistrateProvider
        ClassNode api = cls("r/RegistrateProvider", "java/lang/Object");
        api.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        api.interfaces.add("net/minecraft/data/DataProvider");
        method(api, ACC_PUBLIC | ACC_ABSTRACT, "getSide", "()Ljava/lang/Object;", null, null).instructions.clear();
        ClassNode provider = cls("r/RegistrateItemModelProvider", "net/neoforged/neoforge/client/model/generators/ItemModelProvider");
        provider.interfaces.add("r/RegistrateProvider");
        provider.interfaces.add("net/minecraft/data/DataProvider");

        Datagen1201.apply(List.of(api, provider));

        assertEquals(List.of("r/RegistrateProvider"), provider.interfaces); // a lambda typed as the interface still accepts the shell
        assertTrue(api.interfaces.isEmpty());
        assertTrue(api.methods.isEmpty(), "the shell interface has nothing left to implement");
    }

    /**
     * {@code generators.addProvider(TextureProvider::new)} in a mod's constructor: a BiFunction of the data generator and the file helper. The shell lost that
     * constructor, so the reference points to a stub of the registering class (it links, and builds nothing).
     */
    @Test
    void constructorReferenceHandedToAGeneratorRegistryGetsAStub() {
        String gen = "net/minecraft/data/DataGenerator";
        String helper = "net/neoforged/neoforge/common/data/ExistingFileHelper";
        ClassNode provider = cls("m/datagen/ModTextureProvider", "other/lib/TextureProvider");
        method(provider, ACC_PUBLIC, "<init>", "(L" + gen + ";L" + helper + ";)V", null, null);
        ClassNode main = cls("m/ModMain", "java/lang/Object");
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        org.objectweb.asm.Handle bootstrap = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        org.objectweb.asm.Type sam = org.objectweb.asm.Type.getMethodType("(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
        org.objectweb.asm.Type inst = org.objectweb.asm.Type.getMethodType("(L" + gen + ";L" + helper + ";)Lm/datagen/ModTextureProvider;");
        org.objectweb.asm.tree.InvokeDynamicInsnNode indy = new org.objectweb.asm.tree.InvokeDynamicInsnNode("apply", "()Ljava/util/function/BiFunction;", bootstrap,
                sam, new org.objectweb.asm.Handle(H_NEWINVOKESPECIAL, "m/datagen/ModTextureProvider", "<init>", "(L" + gen + ";L" + helper + ";)V", false), inst);
        init.instructions.add(indy);
        init.instructions.add(new InsnNode(POP));
        init.instructions.add(new InsnNode(RETURN));
        main.methods.add(init);

        Datagen1201.apply(List.of(provider, main));

        assertTrue(provider.methods.stream().noneMatch(m -> m.name.equals("<init>")), "the provider's data generation constructor is gone");
        org.objectweb.asm.Handle impl = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, impl.getTag());
        assertEquals("m/ModMain", impl.getOwner());
        assertTrue(impl.getName().indexOf('<') < 0 && impl.getName().indexOf('>') < 0, "a legal method name: " + impl.getName());
        assertEquals("(L" + gen + ";L" + helper + ";)Lm/datagen/ModTextureProvider;", impl.getDesc());
        assertTrue(main.methods.stream().anyMatch(m -> m.name.equals(impl.getName()) && m.desc.equals(impl.getDesc())));
    }

    /**
     * A feature block state provider of an addon whose super class is its parent mod's abstract provider (another jar, over the game's
     * {@code BlockStateProvider}): run-time world generation, so neither the class nor the supplier that builds a tree with it is emptied.
     */
    @Test
    void levelgenProviderOverAnotherJarsSuperIsKept() {
        ClassNode provider = cls("m/util/SupplierBlockStateProviderX", "o/world/AbstractSupplierBlockStateProvider");
        method(provider, ACC_PUBLIC, "<init>", "(Ljava/lang/String;)V", "o/world/AbstractSupplierBlockStateProvider", "<init>");
        ClassNode worldgen = cls("m/world/ModWorldgen", "java/lang/Object");
        MethodNode tree = new MethodNode(ACC_PRIVATE | ACC_STATIC, "lambda$static$0", "()Ljava/lang/Object;", null, null);
        tree.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "m/util/SupplierBlockStateProviderX"));
        tree.instructions.add(new InsnNode(ARETURN));
        tree.maxStack = 1;
        worldgen.methods.add(tree);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider, worldgen), name -> false, name -> false, name -> name.equals("o/world/AbstractSupplierBlockStateProvider"));

        assertEquals(0, stats.classes);
        assertEquals(0, stats.methods);
        assertEquals("o/world/AbstractSupplierBlockStateProvider", provider.superName);
        assertEquals(NEW, tree.instructions.getFirst().getOpcode());
        // without the hierarchy the name decides, as before
        ClassNode again = cls("m/util/SupplierBlockStateProviderX", "o/world/AbstractSupplierBlockStateProvider");
        assertEquals(1, Datagen1201.apply(List.of(again)).classes);
    }

    /** ATM9: Registrate's creative tab supplier names the tab through its lang provider's static string helper; the supplier is run-time code. */
    @Test
    void aStaticStringHelperOfAProviderShellDoesNotMakeItsCallerDatagen() {
        ClassNode lang = cls("m/providers/ModLangProvider", "net/neoforged/neoforge/common/data/LanguageProvider");
        MethodNode helper = new MethodNode(ACC_PUBLIC | ACC_STATIC, "toEnglishName", "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        helper.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        helper.instructions.add(new InsnNode(ARETURN));
        helper.maxStack = 1;
        helper.maxLocals = 1;
        lang.methods.add(helper);
        ClassNode registrate = cls("m/Registrate", "java/lang/Object");
        MethodNode supplier = new MethodNode(ACC_PRIVATE, "lambda$tab$0", "(Ljava/lang/String;)Ljava/lang/Object;", null, null);
        supplier.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        supplier.instructions.add(new MethodInsnNode(INVOKESTATIC, lang.name, "toEnglishName", "(Ljava/lang/String;)Ljava/lang/String;", false));
        supplier.instructions.add(new InsnNode(ARETURN));
        supplier.maxStack = 1;
        supplier.maxLocals = 2;
        registrate.methods.add(supplier);
        // a method that hands the provider itself around is still data generation
        MethodNode gen = new MethodNode(ACC_PRIVATE, "lambda$gen$1", "(Ljava/lang/Object;)V", null, null);
        gen.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        gen.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, lang.name));
        gen.instructions.add(new InsnNode(POP));
        gen.instructions.add(new InsnNode(RETURN));
        gen.maxStack = 1;
        gen.maxLocals = 2;
        registrate.methods.add(gen);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(lang, registrate));

        assertTrue(stats.shells.contains(lang.name));
        assertEquals(INVOKESTATIC, supplier.instructions.get(1).getOpcode(), "the run-time supplier keeps its code");
        assertTrue(stats.emptied.contains("m/Registrate.lambda$gen$1(Ljava/lang/Object;)V"));
    }

    /** Every method the pass takes away is recorded by class (each becomes a loss note): a shell's methods and a method emptied in a run-time class. */
    @Test
    void everyMethodTakenAwayIsRecordedForTheLossNotes() {
        ClassNode provider = cls("m/data/Recipes", "net/minecraft/data/recipes/RecipeProvider");
        method(provider, ACC_PUBLIC, "buildRecipes", "(Ljava/util/function/Consumer;)V", null, null);
        ClassNode main = cls("m/Main", "java/lang/Object");
        method(main, ACC_PUBLIC, "gather", "(Lnet/neoforged/neoforge/data/event/GatherDataEvent;)V", "m/Other", "run");
        method(main, ACC_PUBLIC, "tick", "()V", "m/Other", "run");

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider, main));

        assertTrue(stats.shelled.contains("m/data/Recipes"));
        assertEquals(java.util.Set.of("buildRecipes"), stats.lost.get("m/data/Recipes"), "the shell's dropped method is recorded");
        assertEquals(java.util.Set.of("gather [GatherDataEvent]"), stats.lost.get("m/Main"), "the emptied method is recorded with its cause, the run-time one is not");
    }

    /**
     * Run-time uses of data generation packages keep their code: a value type (a renderer's model face rotation, a recipe book category), a constant of
     * another mod's class in a datagen package (a block reading a tag key), the SNBT writer with the cache-less output.
     */
    @Test
    void runTimeUsesOfDatagenPackagesAreKept() {
        ClassNode renderer = cls("m/client/DigitRenderer", "java/lang/Object");
        MethodNode render = method(renderer, ACC_PUBLIC | ACC_STATIC, "render", "()V", null, null);
        render.instructions.insert(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "net/neoforged/neoforge/client/model/generators/ModelBuilder$FaceRotation",
                "ZERO", "Lnet/neoforged/neoforge/client/model/generators/ModelBuilder$FaceRotation;"));
        ClassNode block = cls("m/ChannelBlock", "java/lang/Object");
        MethodNode use = method(block, ACC_PUBLIC, "use", "()V", null, null);
        use.instructions.insert(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "o/lib/datagen/LibTags$Blocks", "CHANNELS", "Lnet/minecraft/tags/TagKey;"));
        ClassNode export = cls("m/Templates", "java/lang/Object");
        MethodNode write = method(export, ACC_PUBLIC, "exportTemplate", "()V", null, null);
        write.instructions.insert(new MethodInsnNode(INVOKESTATIC, "net/minecraft/data/structures/NbtToSnbt", "writeSnbt",
                "(Lnet/minecraft/data/CachedOutput;Ljava/nio/file/Path;Ljava/lang/String;)V", false));
        write.instructions.insert(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "net/minecraft/data/CachedOutput", "NO_CACHE", "Lnet/minecraft/data/CachedOutput;"));
        ClassNode recipes = cls("m/Recipes", "java/lang/Object");
        MethodNode category = method(recipes, ACC_PUBLIC | ACC_STATIC, "category", "()Lnet/minecraft/data/recipes/RecipeCategory;", null, null);
        category.instructions.clear();
        category.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "net/minecraft/data/recipes/RecipeCategory", "MISC", "Lnet/minecraft/data/recipes/RecipeCategory;"));
        category.instructions.add(new InsnNode(ARETURN));

        Datagen1201.Stats stats = Datagen1201.apply(List.of(renderer, block, export, recipes));

        assertTrue(stats.lost.isEmpty(), "nothing taken away: " + stats.lost);
        assertEquals(3, write.instructions.size());
        assertEquals(2, category.instructions.size());
    }

    /** A builder's build() that also fills a vanilla advancement builder but makes and returns the jar's own run-time object keeps its code. */
    @Test
    void aBuildMethodReturningTheJarsRunTimeObjectIsKept() {
        ClassNode holder = cls("m/adv/Holder", "java/lang/Object");
        method(holder, ACC_PUBLIC, "<init>", "()V", null, null);
        ClassNode builder = cls("m/adv/Holder$Builder", "java/lang/Object");
        MethodNode build = new MethodNode(ACC_PUBLIC, "build", "()Lm/adv/Holder;", null, null);
        build.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "m/adv/Holder"));
        build.instructions.add(new InsnNode(DUP));
        build.instructions.add(new MethodInsnNode(INVOKESPECIAL, "m/adv/Holder", "<init>", "()V", false));
        build.instructions.add(new InsnNode(ACONST_NULL));
        build.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "net/minecraft/advancements/Advancement$Builder"));
        build.instructions.add(new InsnNode(POP));
        build.instructions.add(new InsnNode(ARETURN));
        build.maxStack = 3;
        build.maxLocals = 1;
        builder.methods.add(build);
        ClassNode gen = cls("m/adv/Gen", "java/lang/Object");
        MethodNode save = new MethodNode(ACC_PUBLIC, "save", "()Ljava/lang/Object;", null, null);
        save.instructions.add(new InsnNode(ACONST_NULL));
        save.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "net/minecraft/advancements/Advancement$Builder"));
        save.instructions.add(new InsnNode(ARETURN));
        save.maxStack = 1;
        save.maxLocals = 1;
        gen.methods.add(save);

        Datagen1201.apply(List.of(holder, builder, gen));

        assertTrue(build.instructions.size() > 2, "build() keeps its code");
        assertEquals(3, save.instructions.size(), "a method that only touches the advancement builder keeps its code: the builder is run-time API too (network form)");
    }

    /**
     * A run-time method that uses a data generation value only after a null check (a mod's template lookup: the file helper when set, else the
     * server's resources) keeps its body; one that uses it unguarded is still emptied (pack client run 37).
     */
    @Test
    void aNullGuardedDataGenerationBranchKeepsTheMethod() {
        String helper = "net/neoforged/neoforge/common/data/ExistingFileHelper";
        ClassNode mgr = cls("m/TemplateManager", "java/lang/Object");
        mgr.fields.add(new FieldNode(ACC_STATIC, "HELPER", "L" + helper + ";", null, null));
        MethodNode guarded = new MethodNode(ACC_STATIC, "find", "()Ljava/lang/Object;", null, null);
        org.objectweb.asm.tree.LabelNode server = new org.objectweb.asm.tree.LabelNode();
        guarded.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "m/TemplateManager", "HELPER", "L" + helper + ";"));
        guarded.instructions.add(new org.objectweb.asm.tree.JumpInsnNode(IFNULL, server));
        guarded.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "m/TemplateManager", "HELPER", "L" + helper + ";"));
        guarded.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, helper, "getResource", "()Ljava/lang/Object;", false));
        guarded.instructions.add(new InsnNode(ARETURN));
        guarded.instructions.add(server);
        guarded.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/Server", "resources", "()Ljava/lang/Object;", false));
        guarded.instructions.add(new InsnNode(ARETURN));
        mgr.methods.add(guarded);
        MethodNode unguarded = new MethodNode(ACC_STATIC, "gen", "()Ljava/lang/Object;", null, null);
        unguarded.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "m/TemplateManager", "HELPER", "L" + helper + ";"));
        unguarded.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, helper, "getResource", "()Ljava/lang/Object;", false));
        unguarded.instructions.add(new InsnNode(ARETURN));
        mgr.methods.add(unguarded);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(mgr));

        assertFalse(stats.emptied.contains("m/TemplateManager.find()Ljava/lang/Object;"), "the guarded run-time lookup stays");
        boolean serverKept = false;
        for (var in : guarded.instructions) if (in instanceof MethodInsnNode c && c.owner.equals("m/Server")) serverKept = true;
        assertTrue(serverKept);
        assertTrue(stats.emptied.contains("m/TemplateManager.gen()Ljava/lang/Object;"), "an unguarded use is still data generation");
    }
}
