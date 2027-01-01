package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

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

    private static final String BOOTSTRAP = "(Lnet/minecraft/data/worldgen/BootstrapContext;)V";

    /** A class with one method that hands its own bootstrap to a builder and, if {@code builds}, builds it. */
    private static MethodNode bootstrapOf(ClassNode n, boolean builds) {
        MethodNode run = new MethodNode(ACC_PUBLIC, "run", "()V", null, null);
        run.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("run", "()Lnet/minecraft/core/RegistrySetBuilder$RegistryBootstrap;",
                new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false),
                org.objectweb.asm.Type.getType(BOOTSTRAP), new org.objectweb.asm.Handle(H_INVOKESTATIC, n.name, "lambda$run$0", BOOTSTRAP, false),
                org.objectweb.asm.Type.getType(BOOTSTRAP)));
        if (builds) {
            run.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/core/RegistrySetBuilder", "build",
                    "(Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/core/HolderLookup$Provider;", false));
        }
        run.instructions.add(new InsnNode(RETURN));
        n.methods.add(run);
        method(n, ACC_STATIC | ACC_SYNTHETIC, "lambda$run$0", BOOTSTRAP, "m/Util", "register");
        return n.methods.get(n.methods.size() - 1);
    }

    private static boolean calls(MethodNode m) {
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.owner.equals("m/Util")) return true;
        return false;
    }

    /** A mod that builds a registry while playing runs its bootstrap; a builder only data generation builds keeps its bootstrap emptied. */
    @Test
    void aBootstrapBuiltInPlayKeepsItsBody() {
        ClassNode playing = cls("m/Playing", "java/lang/Object");
        MethodNode kept = bootstrapOf(playing, true);
        ClassNode generating = cls("m/Generating", "java/lang/Object");
        MethodNode emptied = bootstrapOf(generating, false);

        Datagen1201.apply(List.of(playing, generating));

        assertTrue(calls(kept));
        assertFalse(calls(emptied));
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

    /** An enum in a package called datagen is a type of the mod used at run time (Supplementaries' wood types): its values() casts an array of the enum and stays. */
    @Test
    void enumValuesInDatagenPackageIsKept() {
        ClassNode wood = cls("m/datagen/types/WoodTypes", "java/lang/Enum");
        wood.access |= ACC_ENUM | ACC_FINAL;
        MethodNode values = method(wood, ACC_PUBLIC | ACC_STATIC, "values", "()[Lm/datagen/types/WoodTypes;", null, null);
        values.instructions.insert(new MethodInsnNode(INVOKEVIRTUAL, "[Lm/datagen/types/WoodTypes;", "clone", "()Ljava/lang/Object;", false));
        ClassNode provider = cls("m/datagen/MyRecipes", "net/minecraft/data/recipes/RecipeProvider");
        int before = values.instructions.size();

        Datagen1201.apply(List.of(wood, provider));

        assertEquals(before, values.instructions.size());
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
        String result = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRecipeResult";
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

    /** Paladin's Furniture writes its beds' loot tables at run time: the method was emptied, answered null and its whole loot table run failed. */
    @Test
    void aRunTimeLootTableOfOneStateValueIsKept() {
        ClassNode tables = cls("m/runtime/Tables", "java/lang/Object");
        String desc = "(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/properties/Property;Ljava/lang/Comparable;)"
                + "Lnet/minecraft/world/level/storage/loot/LootTable$Builder;";
        MethodNode bed = new MethodNode(ACC_PUBLIC | ACC_STATIC, "bed", desc, null, null);
        for (int i = 0; i < 3; i++) bed.instructions.add(new VarInsnNode(ALOAD, i));
        MethodInsnNode call = new MethodInsnNode(INVOKESTATIC, "net/minecraft/data/loot/BlockLoot", "createSinglePropConditionTable", desc, false);
        bed.instructions.add(call);
        bed.instructions.add(new InsnNode(ARETURN));
        tables.methods.add(bed);
        Datagen1201.apply(List.of(tables));
        assertTrue(bed.instructions.contains(call));
    }

    /** Each helper the forward tables send to the layer is kept here, and each one kept here has its row (kept without one it would not link). */
    @Test
    void everyBlockLootHelperWithARowIsKept() throws Exception {
        java.util.Set<String> rows = new java.util.TreeSet<>();
        for (String stage : List.of("1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1")) {
            try (var in = Datagen1201.class.getResourceAsStream("/legacyconnector/forward/" + stage + "/mc-calls.tsv")) {
                for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                    String[] f = l.split("\t");
                    if (f[0].equals("net/minecraft/data/loot/BlockLoot")) rows.add(f[1] + f[2]);
                }
            }
        }
        assertEquals(rows, new java.util.TreeSet<>(Datagen1201.BLOCK_LOOT_HELPERS));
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

    /** Registrate inside a mod's jar: the list of its providers is made in a run-time class's initializer, the providers only by the generator's event. */
    @Test
    void aFactoryForTheGeneratorIsNoRunTimeCode() {
        String event = "Lnet/neoforged/neoforge/data/event/GatherDataEvent;";
        ClassNode provider = cls("m/providers/ThingStateProvider", "net/neoforged/neoforge/client/model/generators/BlockStateProvider");
        method(provider, ACC_PUBLIC, "<init>", "(" + event + ")V", null, null);
        ClassNode list = cls("m/Kinds", "java/lang/Object");
        MethodNode make = method(list, ACC_PRIVATE | ACC_STATIC, "lambda$make$0", "(" + event + ")Ljava/lang/Object;", null, null);
        make.instructions.clear();
        make.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, "m/providers/ThingStateProvider"));
        make.instructions.add(new InsnNode(ARETURN));
        MethodNode init = method(list, ACC_STATIC, "<clinit>", "()V", null, null);
        init.instructions.insert(new InsnNode(org.objectweb.asm.Opcodes.POP));
        init.instructions.insert(new org.objectweb.asm.tree.InvokeDynamicInsnNode("apply", "()Ljava/util/function/Function;",
                new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false),
                org.objectweb.asm.Type.getMethodType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC, "m/Kinds", "lambda$make$0", "(" + event + ")Ljava/lang/Object;", false),
                org.objectweb.asm.Type.getMethodType("(" + event + ")Ljava/lang/Object;")));

        Datagen1201.Stats stats = Datagen1201.apply(List.of(provider, list));

        assertTrue(stats.kept.isEmpty(), "kept: " + stats.kept);
    }

    /** An advancement list that is a provider too: a block entity reads its static field, so its initializer runs in the game and builds the triggers. */
    @Test
    void whatAProvidersStaticFieldsHoldIsKept() {
        ClassNode trigger = cls("m/datagen/adv/ThingTrigger", "net/minecraft/advancements/critereon/SimpleCriterionTrigger");
        method(trigger, ACC_PUBLIC, "<init>", "()V", null, null);
        method(trigger, ACC_PUBLIC, "trigger", "()V", null, null);
        ClassNode list = cls("m/datagen/adv/ThingAdvancements", "java/lang/Object");
        list.interfaces.add("net/minecraft/data/DataProvider");
        list.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC | ACC_STATIC, "BROKEN", "Ljava/lang/Object;", null, null));
        method(list, ACC_PUBLIC, "<init>", "(Lnet/minecraft/data/PackOutput;)V", null, null);
        MethodNode init = method(list, ACC_STATIC, "<clinit>", "()V", null, null);
        init.instructions.insert(new org.objectweb.asm.tree.FieldInsnNode(PUTSTATIC, list.name, "BROKEN", "Ljava/lang/Object;"));
        init.instructions.insert(new MethodInsnNode(INVOKESTATIC, "m/datagen/adv/Triggers", "add", "()Lm/datagen/adv/ThingTrigger;", false));
        ClassNode helper = cls("m/datagen/adv/Triggers", "java/lang/Object");
        MethodNode add = method(helper, ACC_PUBLIC | ACC_STATIC, "add", "()Lm/datagen/adv/ThingTrigger;", null, null);
        add.instructions.clear();
        add.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, trigger.name));
        add.instructions.add(new InsnNode(DUP));
        add.instructions.add(new MethodInsnNode(INVOKESPECIAL, trigger.name, "<init>", "()V", false));
        add.instructions.add(new InsnNode(ARETURN));
        ClassNode brake = cls("m/content/BrakeBlockEntity", "java/lang/Object");
        MethodNode tick = method(brake, ACC_PUBLIC, "tick", "()V", null, null);
        tick.instructions.insert(new InsnNode(POP));
        tick.instructions.insert(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, list.name, "BROKEN", "Ljava/lang/Object;"));

        Datagen1201.Stats stats = Datagen1201.apply(List.of(trigger, list, helper, brake));

        assertTrue(stats.kept.contains(trigger.name), "kept: " + stats.kept + ", lost: " + stats.lost);
        assertEquals(4, add.instructions.size(), "the helper keeps its code");
    }

    /** A kept class that cannot be built here keeps its place under the game's class: the callbacks kept with it hand it on as that. */
    @Test
    void aFallenProviderKeepsItsParent() {
        String parent = "net/neoforged/neoforge/client/model/generators/BlockStateProvider";
        ClassNode provider = cls("m/ThingStateProvider", parent);
        method(provider, ACC_PUBLIC, "<init>", "()V", null, null);
        Datagen1201.fallback(provider, java.util.Set.of("m/ThingStateProvider"), java.util.Set.of("m/ThingStateProvider"), n -> false, parent::equals);
        assertEquals(parent, provider.superName);
        ClassNode gone = cls("m/OtherProvider", "x/Gone");
        Datagen1201.fallback(gone, java.util.Set.of("m/OtherProvider"), java.util.Set.of("m/OtherProvider"), n -> false, parent::equals);
        assertEquals("java/lang/Object", gone.superName);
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

    private static boolean calls(MethodNode m, String owner) {
        for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.owner.equals(owner)) return true;
        return false;
    }

    /**
     * A family of plain builders the jar wrote for itself (HammerLib's run-time recipe adapters: SmeltingRecipeBuilder extends its CookingRecipeBuilder
     * extends its RecipeBuilder, up to Object) is run-time code: no class of it is shelled, and the recipe event's method that makes one keeps its body.
     * The same family in a datagen package is still data generation.
     */
    @Test
    void aPlainBuilderFamilyOfTheJarIsKept() {
        ClassNode root = cls("a/recipe/RecipeBuilder", "java/lang/Object");
        ClassNode cooking = cls("a/recipe/CookingRecipeBuilder", "a/recipe/RecipeBuilder");
        ClassNode smelting = cls("a/recipe/SmeltingRecipeBuilder", "a/recipe/CookingRecipeBuilder");
        MethodNode register = method(smelting, ACC_PUBLIC, "register", "()V", "a/Registry", "add");
        ClassNode event = cls("a/event/RegisterRecipesEvent", "java/lang/Object");
        MethodNode make = method(event, ACC_PUBLIC, "smelting", "()V", "a/recipe/SmeltingRecipeBuilder", "of");
        Datagen1201.Stats stats = Datagen1201.apply(List.of(root, cooking, smelting, event));
        assertTrue(stats.shells.isEmpty(), "no shell: " + stats.shells);
        assertTrue(calls(register, "a/Registry"));
        assertTrue(calls(make, "a/recipe/SmeltingRecipeBuilder"));
        assertFalse(stats.emptied.contains("a/event/RegisterRecipesEvent.smelting()V"));

        ClassNode dRoot = cls("b/datagen/RecipeBuilder", "java/lang/Object");
        ClassNode dSmelting = cls("b/datagen/SmeltingRecipeBuilder", "b/datagen/RecipeBuilder");
        method(dSmelting, ACC_PUBLIC, "register", "()V", "b/Registry", "add");
        Datagen1201.Stats datagen = Datagen1201.apply(List.of(dRoot, dSmelting));
        assertTrue(datagen.shells.contains("b/datagen/SmeltingRecipeBuilder"), "a datagen package stays data generation");
    }

    /** A builder of another jar that is a plain builder family there (Solar Flux calling HammerLib's ShapedRecipeBuilder) does not empty the caller. */
    @Test
    void aCallOfAnotherJarsPlainBuilderIsKept() {
        ClassNode recipes = cls("s/RecipesSF", "java/lang/Object");
        MethodNode add = method(recipes, ACC_PUBLIC, "addRecipes", "()V", "h/recipe/ShapedRecipeBuilder", "shaped");
        Datagen1201.apply(List.of(recipes), name -> false, name -> false, name -> false, name -> name.equals("h/recipe/ShapedRecipeBuilder"));
        assertTrue(calls(add, "h/recipe/ShapedRecipeBuilder"));

        ClassNode other = cls("s/OtherRecipes", "java/lang/Object");
        MethodNode gen = method(other, ACC_PUBLIC, "addRecipes", "()V", "h/recipe/ShapedRecipeBuilder", "shaped");
        Datagen1201.Stats stats = Datagen1201.apply(List.of(other), name -> false, name -> false, name -> false);
        assertFalse(calls(gen, "h/recipe/ShapedRecipeBuilder"), "unknown to the set: judged by its name as before");
        assertTrue(stats.emptied.contains("s/OtherRecipes.addRecipes()V"));
    }

    /**
     * A run-time init method that registers a JSON deserializer and then hands a callback to the jar's texture generator (a data provider) keeps the
     * registration: only the void call of the data generation class goes, its argument popped. Emptied whole, the deserializer was never registered.
     */
    @Test
    void aRunTimeInitDropsOnlyItsDataGenerationCall() {
        ClassNode gen = cls("m/data/PartTextureGenerator", "java/lang/Object");
        gen.interfaces = new ArrayList<>(List.of("net/minecraft/data/DataProvider"));
        MethodNode register = new MethodNode(ACC_PUBLIC | ACC_STATIC, "registerCallback", "(Lm/data/PartTextureGenerator$Callback;)V", null, null);
        register.instructions.add(new InsnNode(RETURN));
        gen.methods.add(register);
        ClassNode callbackType = cls("m/data/PartTextureGenerator$Callback", "java/lang/Object");
        callbackType.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        ClassNode transformer = cls("m/sprite/GreyTransformer", "java/lang/Object");
        MethodNode init = new MethodNode(ACC_PUBLIC | ACC_STATIC, "init", "()V", null, null);
        init.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/util/Serializers", "registerDeserializer", "()V", false));
        init.instructions.add(new InsnNode(ACONST_NULL));
        init.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/data/PartTextureGenerator", "registerCallback", "(Lm/data/PartTextureGenerator$Callback;)V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxStack = 1;
        transformer.methods.add(init);

        var stats = Datagen1201.apply(List.of(gen, callbackType, transformer));

        boolean registered = false, callback = false, popped = false;
        for (var in : init.instructions) {
            if (in instanceof MethodInsnNode c && c.name.equals("registerDeserializer")) registered = true;
            if (in instanceof MethodInsnNode c && c.name.equals("registerCallback")) callback = true;
            if (in.getOpcode() == POP) popped = true;
        }
        assertTrue(registered, "the run-time registration stays");
        assertFalse(callback, "the data generation call goes");
        assertTrue(popped, "its argument is popped");
        assertFalse(stats.emptied.contains("m/sprite/GreyTransformer.init()V"));
    }

    /** A method whose only call is to data generation code is still emptied. */
    @Test
    void aMethodOnlyFeedingDataGenerationIsStillEmptied() {
        ClassNode gen = cls("m/data/PartTextureGenerator", "java/lang/Object");
        gen.interfaces = new ArrayList<>(List.of("net/minecraft/data/DataProvider"));
        MethodNode register = new MethodNode(ACC_PUBLIC | ACC_STATIC, "registerCallback", "(Lm/data/PartTextureGenerator$Callback;)V", null, null);
        register.instructions.add(new InsnNode(RETURN));
        gen.methods.add(register);
        ClassNode callbackType = cls("m/data/PartTextureGenerator$Callback", "java/lang/Object");
        callbackType.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        ClassNode user = cls("m/sprite/Other", "java/lang/Object");
        MethodNode hook = new MethodNode(ACC_PUBLIC | ACC_STATIC, "hook", "()V", null, null);
        hook.instructions.add(new InsnNode(ACONST_NULL));
        hook.instructions.add(new MethodInsnNode(INVOKESTATIC, "m/data/PartTextureGenerator", "registerCallback", "(Lm/data/PartTextureGenerator$Callback;)V", false));
        hook.instructions.add(new InsnNode(RETURN));
        user.methods.add(hook);

        var stats = Datagen1201.apply(List.of(gen, callbackType, user));

        assertTrue(stats.emptied.contains("m/sprite/Other.hook()V"));
    }

    @Test
    void aShellsStaticInitializerNoLongerBuildsAShellWhoseConstructorThrows() {
        // Immersive Petroleum: the distillation builder (under Immersive Engineering's builder, another jar) keeps a static dummy instance; its serializers
        // call the builder's static deserializeItemStackWithChance, which first initializes the class
        String self = "m/ip/TowerBuilder";
        MethodNode clinit = new MethodNode(ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, self));
        clinit.instructions.add(new InsnNode(DUP));
        clinit.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("x"));
        clinit.instructions.add(new MethodInsnNode(INVOKESPECIAL, self, "<init>", "(Ljava/lang/String;)V", false));
        clinit.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(PUTSTATIC, self, "dummy", "L" + self + ";"));
        clinit.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "java/lang/Object"));
        clinit.instructions.add(new InsnNode(DUP));
        clinit.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        clinit.instructions.add(new InsnNode(POP));
        clinit.instructions.add(new InsnNode(RETURN));

        assertEquals(1, Datagen1201.nullShellConstructions(clinit, java.util.Set.of(self)));
        List<Integer> ops = new ArrayList<>();
        for (var in : clinit.instructions) ops.add(in.getOpcode());
        assertEquals(List.of(ACONST_NULL, DUP, LDC, POP, POP, PUTSTATIC, NEW, DUP, INVOKESPECIAL, POP, RETURN), ops);
    }

    /**
     * The pass runs after the class remap: a class extending a Forge run-time class extends its NeoForge successor or the layer's facade by then. Such a
     * class implementing a mod interface that only looks like data generation by name is still a run-time class (it was shelled when the guard knew only
     * Forge's own package).
     */
    @Test
    void aClassExtendingARemappedForgeClassIsNotShelledForAnInterfaceName() {
        for (String sup : List.of("net/neoforged/neoforge/client/model/BakedModelWrapper", "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityProvider")) {
            ClassNode n = cls("m/client/WrappedModel", sup);
            n.interfaces = new java.util.ArrayList<>(List.of("m/datagen/ModelStateProvider"));
            method(n, ACC_PUBLIC, "quads", "()Ljava/lang/Object;", null, null);
            Datagen1201.apply(List.of(n));
            assertEquals(sup, n.superName, sup);
            assertEquals(1L, n.methods.stream().filter(x -> x.name.equals("quads")).count(), sup);
        }
    }

    /**
     * An abstract method whose descriptor names a data generation type (valhelsia_core's {@code DatapackRegistryClass.bootstrap(BootstapContext)}) is removed,
     * and so is the jar's own call to it (the class's constructor called it): the arguments and receiver are popped, nothing is left that does not link.
     * A call through a subclass that implements the method still links and stays.
     */
    @Test
    void callsToARemovedAbstractDatagenMethodAreTakenOutWithIt() {
        String ctx = "Lnet/minecraft/data/worldgen/BootstrapContext;";
        ClassNode base = cls("m/reg/DatapackRegistryClass", "java/lang/Object");
        base.access |= ACC_ABSTRACT;
        MethodNode bootstrap = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "bootstrap", "(" + ctx + ")V", null, null);
        base.methods.add(bootstrap);
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(" + ctx + ")V", null, null);
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        init.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        init.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, base.name, "bootstrap", "(" + ctx + ")V", false));
        init.instructions.add(new InsnNode(RETURN));
        init.maxStack = 2;
        init.maxLocals = 2;
        base.methods.add(init);

        ClassNode impl = cls("m/reg/Features", base.name);
        MethodNode concrete = new MethodNode(ACC_PUBLIC, "bootstrap", "(" + ctx + ")V", null, null);
        concrete.instructions.add(new InsnNode(RETURN));
        impl.methods.add(concrete);
        MethodNode use = new MethodNode(ACC_PUBLIC, "again", "(" + ctx + ")V", null, null);
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        use.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 1));
        use.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, impl.name, "bootstrap", "(" + ctx + ")V", false));
        use.instructions.add(new InsnNode(RETURN));
        impl.methods.add(use);

        Datagen1201.Stats stats = Datagen1201.apply(List.of(base, impl));

        assertFalse(base.methods.contains(bootstrap), "the abstract datagen method is removed");
        assertTrue(base.methods.contains(init), "the constructor stays");
        assertFalse(calls(init, base.name), "the constructor no longer calls the removed method");
        List<Integer> ops = new ArrayList<>();
        for (var in : init.instructions) ops.add(in.getOpcode());
        assertEquals(List.of(ALOAD, INVOKESPECIAL, ALOAD, ALOAD, POP, POP, RETURN), ops);
        assertTrue(stats.lost.getOrDefault(base.name, java.util.Set.of()).stream().anyMatch(s -> s.contains("call to removed DatapackRegistryClass.bootstrap")),
                String.valueOf(stats.lost));
        // a call the subclass's own (concrete) declaration answers links and stays; a call through the declaring class is taken out
        ClassNode sub = cls("m/reg/Other", base.name);
        MethodNode own = new MethodNode(ACC_PUBLIC, "bootstrap", "(" + ctx + ")V", null, null);
        own.instructions.add(new InsnNode(RETURN));
        sub.methods.add(own);
        MethodNode viaSub = new MethodNode(ACC_PUBLIC, "viaSub", "(Ljava/lang/Object;)V", null, null);
        viaSub.instructions.add(new InsnNode(ACONST_NULL));
        viaSub.instructions.add(new InsnNode(ACONST_NULL));
        viaSub.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, sub.name, "bootstrap", "(" + ctx + ")V", false));
        viaSub.instructions.add(new InsnNode(ACONST_NULL));
        viaSub.instructions.add(new InsnNode(ACONST_NULL));
        viaSub.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, base.name, "bootstrap", "(" + ctx + ")V", false));
        viaSub.instructions.add(new InsnNode(RETURN));
        sub.methods.add(viaSub);
        int dropped = Datagen1201.dropRemovedAbstractCalls(sub, java.util.Map.of(base.name, base, sub.name, sub),
                java.util.Set.of(base.name + ".bootstrap(" + ctx + ")V"), new Datagen1201.Stats());
        assertEquals(1, dropped);
        assertTrue(calls(viaSub, sub.name));
        assertFalse(calls(viaSub, base.name));
    }

    /**
     * A bound method reference to a removed abstract datagen method (twilightdelight's {@code item.model(type::model)}, the receiver an interface of the
     * jar) points at a generated method of the referring class that does nothing, with the captured receiver as its first parameter.
     */
    @Test
    void aMethodReferenceToARemovedAbstractDatagenMethodGetsAStub() {
        String desc = "(Lcom/tterrag/registrate/providers/DataGenContext;Lcom/tterrag/registrate/providers/RegistrateItemModelProvider;)V";
        ClassNode type = cls("m/delight/IFoodType", "java/lang/Object");
        type.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode model = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "model", desc, null, null);
        type.methods.add(model);
        ClassNode items = cls("m/TDItems", "java/lang/Object");
        MethodNode reg = new MethodNode(ACC_PUBLIC | ACC_STATIC, "register", "(Lm/delight/IFoodType;)Ljava/lang/Object;", null, null);
        reg.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        reg.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "(Lm/delight/IFoodType;)Lcom/tterrag/registrate/util/nullness/NonNullBiConsumer;",
                new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                org.objectweb.asm.Type.getType("(Ljava/lang/Object;Ljava/lang/Object;)V"),
                new org.objectweb.asm.Handle(H_INVOKEINTERFACE, type.name, "model", desc, true),
                org.objectweb.asm.Type.getType(desc)));
        reg.instructions.add(new InsnNode(ARETURN));
        items.methods.add(reg);

        Datagen1201.apply(List.of(type, items));

        assertFalse(type.methods.contains(model));
        var indy = (org.objectweb.asm.tree.InvokeDynamicInsnNode) reg.instructions.get(1);
        var impl = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, impl.getTag());
        assertEquals(items.name, impl.getOwner());
        MethodNode stub = items.methods.stream().filter(x -> x.name.equals(impl.getName())).findFirst().orElseThrow();
        assertEquals("(Lm/delight/IFoodType;Lcom/tterrag/registrate/providers/DataGenContext;Lcom/tterrag/registrate/providers/RegistrateItemModelProvider;)V", stub.desc);
        assertEquals(impl.getDesc(), stub.desc);
    }

    private static final String HELPER = "Lnet/neoforged/neoforge/common/data/ExistingFileHelper;";
    private static final String CALLBACK = "(" + HELPER + "Ljava/lang/Object;)V";

    /** {@code invokestatic owner.name(helper, Object)} with {@code helper} pushed by {@code push}. */
    private static MethodNode caller(ClassNode n, String name, String desc, AbstractInsnNode push, String owner, String called) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, name, desc, null, null);
        m.instructions.add(push);
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, owner, called, CALLBACK, false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        n.methods.add(m);
        return m;
    }

    private static boolean callsAny(MethodNode m, String name) {
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.name.equals(name)) return true;
        return false;
    }

    /** Tinkers' Construct's texture command: callbacks taking a file helper (data generation) or the game's resource manager, run with a null helper. */
    @Test
    void callbacksTheGameRunsWithoutAFileHelperKeepTheirCode() {
        ClassNode callback = cls("m/Textures$Callback", "java/lang/Object");
        callback.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode accept = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "accept", CALLBACK, null, null);
        callback.methods.add(accept);

        ClassNode textures = cls("m/Textures", "java/lang/Object");
        MethodNode run = new MethodNode(ACC_PUBLIC | ACC_STATIC, "runCallbacks", CALLBACK, null, null);
        run.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "m/Textures", "callback", "Lm/Textures$Callback;"));
        run.instructions.add(new VarInsnNode(ALOAD, 0));
        run.instructions.add(new VarInsnNode(ALOAD, 1));
        run.instructions.add(new MethodInsnNode(INVOKEINTERFACE, "m/Textures$Callback", "accept", CALLBACK, true));
        run.instructions.add(new InsnNode(RETURN));
        run.maxStack = 3;
        run.maxLocals = 2;
        textures.methods.add(run);
        MethodNode generatorOnly = method(textures, ACC_PUBLIC | ACC_STATIC, "onlyInDataGeneration", CALLBACK, "m/Work", "generate");

        ClassNode sprites = cls("m/Sprites", "java/lang/Object");
        MethodNode body = method(sprites, ACC_PRIVATE | ACC_STATIC, "textureCallback", CALLBACK, "m/Work", "openReader");
        MethodNode init = new MethodNode(ACC_PUBLIC | ACC_STATIC, "init", "()Lm/Textures$Callback;", null, null);
        init.instructions.add(new org.objectweb.asm.tree.InvokeDynamicInsnNode("accept", "()Lm/Textures$Callback;",
                new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                org.objectweb.asm.Type.getType(CALLBACK), new org.objectweb.asm.Handle(H_INVOKESTATIC, "m/Sprites", "textureCallback", CALLBACK, false),
                org.objectweb.asm.Type.getType(CALLBACK)));
        init.instructions.add(new InsnNode(ARETURN));
        init.maxStack = 1;
        sprites.methods.add(init);

        ClassNode command = cls("m/Command", "java/lang/Object");
        caller(command, "draw", "()V", new InsnNode(ACONST_NULL), "m/Textures", "runCallbacks");
        // a real helper read from a field: data generation as before
        caller(command, "other", "()V", new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "m/Command", "helper", HELPER), "m/Textures", "onlyInDataGeneration");

        Datagen1201.apply(List.of(callback, textures, sprites, command));

        assertTrue(callback.methods.contains(accept), "the interface keeps its method");
        assertTrue(callsAny(run, "accept"), "the callbacks are still run");
        assertTrue(callsAny(body, "openReader"), "the lambda's code is kept");
        assertFalse(callsAny(generatorOnly, "generate"), "a method only handed a real helper is data generation as before");
    }

    /** GTCEu's machine models: the callback interface takes the block state provider the jar builds at run time and keeps. */
    @Test
    void theCallbackInterfaceOfAKeptProviderKeepsItsMethod() {
        String kept = "m/data/GTBlockstateProvider";
        ClassNode initializer = cls("m/ModelInitializer", "java/lang/Object");
        initializer.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode ofKept = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "configureModel", "(Lcom/tterrag/registrate/providers/DataGenContext;L" + kept + ";)V", null, null);
        MethodNode ofShell = new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "configureOther", "(Lm/data/ShellProvider;L" + kept + ";)V", null, null);
        initializer.methods.addAll(List.of(ofKept, ofShell));

        assertEquals(java.util.Set.of("m/ModelInitializer.configureModel" + ofKept.desc),
                DatagenReached1201.ofKeptProviders(List.of(initializer), java.util.Set.of(kept), java.util.Set.of("m/data/ShellProvider")));
    }
}
