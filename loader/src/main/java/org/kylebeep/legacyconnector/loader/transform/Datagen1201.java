package org.kylebeep.legacyconnector.loader.transform;

import org.kylebeep.legacyconnector.loader.LoaderFlags;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Data generation code of a Forge 1.20.1 mod is dead code in a running pack: {@code runData} never runs there, and the data it would write is already in the jar.
 * 1.21.1 changed the datagen API completely (RecipeOutput instead of FinishedRecipe, Criterion instead of CriterionTriggerInstance, registry lookups in the
 * providers), so keeping the code only produces unresolved references. This pass takes it out of the translated classes:
 * <ul>
 *   <li>a class that is a data provider (extends or implements a {@code net.minecraft.data}, model-generator or NeoForge data class, or a jar class that already is
 *       one, or is nested in one) becomes an empty shell: no fields, no interfaces but the jar's own shells, constructors that do nothing (a registration may build one, as Registrate's
 *       {@code blockstate(new Gen()::generate)} does, and only data generation calls it; a shell under another class of the jar throws, it has no plain super
 *       constructor to call);</li>
 *   <li>a method reference to an instance method of a shell (gone with the shell's methods) points to a generated method of the referring class that does nothing;</li>
 *   <li>a method of any other class that takes a {@code GatherDataEvent}, or whose body uses only-datagen classes (recipe/advancement builders, providers), keeps its
 *       signature and returns the default value. In a run-time class only what 1.21.1 has no counterpart for counts ({@link DatagenCounterparts1201}), and
 *       only the statements that use it go where the rest of the method can do without them ({@link DatagenStatements1201}).</li>
 * </ul>
 * A method the jar's run-time code calls keeps its code when all of it works in 1.21.1, whatever its signature names ({@link DatagenReached1201#calledAtRunTime}):
 * a library builds its sound list with {@code map(...).toArray(SoundDefinition.Sound[]::new)}, and the emptied array generator answered null to the kept caller.
 * An emptied method that answers an array answers an empty one, not null ({@link #emptyArray}).
 * Nothing in a running game calls these; the jar's own resources (data pack JSON) are untouched.
 *
 * <p>Except a provider that run-time code builds: GTCEu's KubeJS plugin constructs a {@code RuntimeBlockStateProvider} in its static initializer and
 * generates block-state JSON into a run-time resource pack with it. Such a class (a {@code NEW} or constructor reference from a method that is not data
 * generation itself: a class initializer or constructor, or a method whose descriptor names no data generation type nor {@code GatherDataEvent}), and its
 * super classes and interfaces, keep their code (see {@link #runtimeConstructed}); the super chain may reach another jar (Registrate's
 * {@code RegistrateBlockstateProvider}), which is asked of the whole mod set ({@code keepAlso}, {@link RuntimeProviders1201}). Nothing else is kept: a pack in
 * which no run-time code builds a provider shells it as before. A kept class that does not link in 1.21.1 falls back to a shell ({@link #fallback}).
 */
final class Datagen1201 {
    private Datagen1201() {}

    /** Result counters. */
    static final class Stats {
        int classes;
        int methods;
        /** Data generation classes kept with their code because run-time code builds them, or a kept class extends them. */
        final Set<String> kept = new java.util.TreeSet<>();
        /** The classes made shells. */
        final Set<String> shells = new HashSet<>();
        /** Methods emptied as data generation code ({@code owner.name+desc}). */
        final Set<String> emptied = new HashSet<>();
        /** Classes with a method some statements were taken out of ({@link DatagenStatements1201}): their frames are computed again. */
        final Set<String> reframed = new HashSet<>();
        /**
         * Every method this pass took away, by class: a shell's dropped or emptied methods, methods emptied in other classes, method references pointed at a
         * stub, abstract methods removed. Each class gets a loss note ({@code Forge1201Transformer}): a method misjudged as data generation code would otherwise
         * stop working without a word in the report.
         */
        final Map<String, Set<String>> lost = new java.util.TreeMap<>();
        /** Classes made shells, for the wording of their loss note. */
        final Set<String> shelled = new java.util.TreeSet<>();

        void lose(String owner, String method) {
            lost.computeIfAbsent(owner, k -> new java.util.TreeSet<>()).add(method);
        }

        @Override
        public String toString() {
            return classes + " datagen class(es) emptied, " + methods + " datagen method(s) emptied";
        }
    }

    private static final String[] DATAGEN_PREFIXES = {
            "net/minecraft/data/recipes/", "net/minecraft/data/loot/", "net/minecraft/data/advancements/", "net/minecraft/data/models/",
            "net/minecraft/data/tags/", "net/minecraft/data/info/", "net/minecraft/data/structures/", "net/minecraft/data/registries/",
            "net/neoforged/neoforge/client/model/generators/", "net/neoforged/neoforge/common/data/", "net/neoforged/neoforge/data/",
    };
    private static final String DATAGEN_LOADER = "net/neoforged/neoforge/data/loading/DatagenModLoader";
    private static final Set<String> DATAGEN_CLASSES = Set.of(
            "net/minecraft/data/DataProvider", "net/minecraft/data/DataGenerator", "net/minecraft/data/CachedOutput", "net/minecraft/data/HashCache",
            "net/minecraft/data/PackOutput", "net/minecraft/data/PackOutput$Target", "net/minecraft/advancements/AdvancementHolder$Builder", "net/minecraft/data/worldgen/BootstapContext",
            "net/minecraft/data/worldgen/BootstrapContext");

    // Advancement.Builder is not among them: it is run-time API as well (1.20.1 sent advancements as builders: Advancement.deconstruct() and
    // Builder.serializeToNetwork/fromNetwork; a guide book syncing the advancements its entries need had its message emptied). Data generation code that
    // uses it is still found through its providers, outputs and package.

    /** Other mods' data generation classes by name (library providers, a package called datagen, record builders). */
    private static final java.util.regex.Pattern DATAGEN_NAME = java.util.regex.Pattern.compile(
            "(?i).*/datagens?/.*|.*(RecipeProvider|LootTableProvider|LootSubProvider|BlockLootTables|TagsProvider|LanguageProvider|ItemModelProvider|BlockStateProvider|RecipeBuilder|AdvancementProvider|SoundDefinitionsProvider|ParticleDescriptionProvider)([$].*)?$");

    /** The verdict by name is a pure function of the name and is asked for every instruction owner of every method (a regex each): answered once per name. */
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> NAME_VERDICTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> ROLE_VERDICTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Values and registries that live in a data generation package but that run-time code uses, all still in 1.21.1 with the same members: the recipe book
     * category enum (dynamic recipe packs pick one per recipe), the block families (a storage recipe finding the planks of a wood type), the vanilla
     * registry lookup (a recipe viewer listing every biome), a model face rotation (block entity renderers drawing a quad). Using one is not data
     * generation; emptied, the renderers drew nothing and the methods answered null.
     */
    private static final Set<String> RUNTIME_VALUES = Set.of(
            "net/minecraft/data/recipes/RecipeCategory", "net/minecraft/data/BlockFamilies", "net/minecraft/data/BlockFamily",
            "net/minecraft/data/BlockFamily$Variant", "net/minecraft/data/BlockFamily$Builder", "net/minecraft/data/registries/VanillaRegistries",
            "net/neoforged/neoforge/client/model/generators/ModelBuilder$FaceRotation",
            // the vanilla recipe builders: mods build recipes with them at run time for packs they fill themselves (a recipe for every wood type of a
            // dynamic pack); their 1.20.1 save(Consumer)/unlockedBy are translated (RecipeBuilders1201) and their results stand in as LegacyRecipeResult
            "net/minecraft/data/recipes/RecipeBuilder", "net/minecraft/data/recipes/CraftingRecipeBuilder", "net/minecraft/data/recipes/ShapedRecipeBuilder",
            "net/minecraft/data/recipes/ShapelessRecipeBuilder", "net/minecraft/data/recipes/SimpleCookingRecipeBuilder",
            "net/minecraft/data/recipes/SingleItemRecipeBuilder", "net/minecraft/data/recipes/SmithingTransformRecipeBuilder",
            "net/minecraft/data/recipes/SmithingTrimRecipeBuilder", "net/minecraft/data/recipes/SpecialRecipeBuilder");

    /**
     * Of {@link #RUNTIME_VALUES}, those that are run-time API only outside a data generation provider: the recipe builders and the block families; and the
     * advancement builder, run-time API too, which a provider's static helpers use to write its advancements ({@code mainAdvancements} of a mod's
     * {@code AdvancementProvider}, reached only from the provider's removed methods).
     */
    private static final Set<String> PROVIDER_RECIPE_TYPES = Set.of("net/minecraft/advancements/Advancement$Builder",
            "net/minecraft/data/BlockFamily", "net/minecraft/data/BlockFamily$Variant", "net/minecraft/data/BlockFamilies",
            "net/minecraft/data/recipes/RecipeBuilder", "net/minecraft/data/recipes/CraftingRecipeBuilder", "net/minecraft/data/recipes/ShapedRecipeBuilder",
            "net/minecraft/data/recipes/ShapelessRecipeBuilder", "net/minecraft/data/recipes/SimpleCookingRecipeBuilder",
            "net/minecraft/data/recipes/SingleItemRecipeBuilder", "net/minecraft/data/recipes/SmithingTransformRecipeBuilder",
            "net/minecraft/data/recipes/SmithingTrimRecipeBuilder", "net/minecraft/data/recipes/SpecialRecipeBuilder");

    /**
     * A static method of a provider shell that builds recipes ({@code planksFromLogs}, {@code generateForEnabledBlockFamilies}: a mod's copy of
     * {@code RecipeProvider}'s helpers) is data generation: it calls the shell's own helpers, which the shell no longer has. Answers the type, or null.
     * (Run-time code that calls such a helper spares it before this is asked.)
     */
    private static String providerRecipeHelper(MethodNode m) {
        for (AbstractInsnNode in : m.instructions) {
            String owner = in instanceof MethodInsnNode mi ? mi.owner : in instanceof FieldInsnNode fi ? fi.owner : in instanceof org.objectweb.asm.tree.TypeInsnNode ti ? ti.desc : null;
            if (owner != null && PROVIDER_RECIPE_TYPES.contains(owner)) return owner;
        }
        return null;
    }

    /**
     * A static method of a shell (an accessor {@code access$000}, a lambda that captured nothing) calling a method of the shell itself that the shell no
     * longer has (its instance methods are gone): it was reached only from them. Answers the shell, or null.
     */
    private static String callsRemovedShellMember(ClassNode shell, MethodNode m, Map<String, ClassNode> byName) {
        for (AbstractInsnNode in : m.instructions) {
            if (!(in instanceof MethodInsnNode mi) || !mi.owner.equals(shell.name) || mi.name.startsWith("<")) continue;
            boolean present = false;
            // the shell or a class of the jar above it (a kept base still has its methods); anything else above it is gone with the shell's super class
            for (ClassNode c = shell; c != null && !present; c = c.superName == null ? null : byName.get(c.superName)) {
                for (MethodNode o : c.methods) if (o.name.equals(mi.name) && o.desc.equals(mi.desc)) { present = true; break; }
            }
            if (!present) return shell.name;
        }
        return null;
    }

    /**
     * The layer's stand-in for 1.20.1's vanilla recipe builder results ({@code ShapedRecipeBuilder.Result} and the others): mods hold and return them at
     * run time (a dynamic pack keeps what a builder's save handed it), but only data generation makes one itself or extends one; its constructors are not
     * 1.20.1's.
     */
    static final String LEGACY_RECIPE_RESULT = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRecipeResult";

    static boolean runtimeValue(String owner) {
        return RUNTIME_VALUES.contains(owner);
    }

    /**
     * The static loot table helpers of 1.16.5's to 1.19.2's {@code BlockLoot} that the forward stages send to the layer ({@code BlockLoot1192}): run-time code
     * builds tables with them (a library writing the loot tables of its dynamic pack through a static helper of its own {@code BlockLoot} subclass). A call of one
     * is not data generation; emptied, the helper answered null and the library failed at its first table.
     */
    static final Set<String> BLOCK_LOOT_HELPERS = Set.of(
            "createSingleItemTable(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSingleItemTable(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/level/storage/loot/providers/number/NumberProvider;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSelfDropDispatchTable(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition$Builder;Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSilkTouchDispatchTable(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createShearsDispatchTable(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSilkTouchOrShearsDispatchTable(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSingleItemTableWithSilkTouch(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSingleItemTableWithSilkTouch(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/level/storage/loot/providers/number/NumberProvider;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSilkTouchOnlyTable(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createPotFlowerItemTable(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSlabItemTable(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createNameableBlockEntityTable(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createOreDrop(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/item/Item;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createShearsOnlyDrop(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createLeavesDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/Block;[F)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createOakLeavesDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/Block;[F)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createCropDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/Item;Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createDoorTable(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createDoublePlantShearsDrop(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createCandleDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createCandleCakeDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createSinglePropConditionTable(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/properties/Property;Ljava/lang/Comparable;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createShulkerBoxDrop(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createCopperOreDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createLapisOreDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createRedstoneOreDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createBannerDrop(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createBeeNestDrop(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createBeeHiveDrop(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createCaveVinesDrop(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createMushroomBlockDrop(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createGrassDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createStemDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/item/Item;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createAttachedStemDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/item/Item;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createMultifaceBlockDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createMangroveLeavesDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createDoublePlantWithSeedDrops(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "createGlowLichenDrops(Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "noDrop()Lnet/minecraft/world/level/storage/loot/LootTable$Builder;",
            "applyExplosionDecay(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/level/storage/loot/functions/FunctionUserBuilder;)Lnet/minecraft/world/level/storage/loot/functions/FunctionUserBuilder;",
            "applyExplosionCondition(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/level/storage/loot/predicates/ConditionUserBuilder;)Lnet/minecraft/world/level/storage/loot/predicates/ConditionUserBuilder;");

    /**
     * Static members of vanilla data generation classes that are plain run-time utilities, all still in 1.21.1: the stable JSON key order
     * ({@code DataProvider.KEY_COMPARATOR}, a computer mod pretty-printing its JSON), the cache-less output and the SNBT writer ({@code CachedOutput.NO_CACHE},
     * {@code NbtToSnbt.writeSnbt}: a storage mod exporting a template), {@code DataProvider.saveStable}. Matched by owner and descriptor, not by name.
     */
    private static boolean runtimeStaticMember(AbstractInsnNode in) {
        if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC) {
            return (f.owner.equals("net/minecraft/data/DataProvider") && f.desc.equals("Ljava/util/Comparator;"))
                    || (f.owner.equals("net/minecraft/data/CachedOutput") && f.desc.equals("Lnet/minecraft/data/CachedOutput;"))
                    // the entity types with a loot table although their category is MISC (a loot viewer listing mob drops); private in 1.21.1, opened by the jar's access transformer (PrivateAccess1201)
                    || (f.owner.equals("net/minecraft/data/loot/EntityLootSubProvider") && f.desc.equals("Ljava/util/Set;"));
        }
        if (in instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKESTATIC) {
            if (m.owner.equals("net/minecraft/data/loot/BlockLoot") && BLOCK_LOOT_HELPERS.contains(m.name + m.desc)) return true;
            return (m.owner.equals("net/minecraft/data/structures/NbtToSnbt") && m.desc.equals("(Lnet/minecraft/data/CachedOutput;Ljava/nio/file/Path;Ljava/lang/String;)V"))
                    || (m.owner.equals("net/minecraft/data/DataProvider") && m.desc.startsWith("(Lnet/minecraft/data/CachedOutput;"));
        }
        return false;
    }

    /** A class of a vanilla or NeoForge data generation package ({@link #DATAGEN_PREFIXES}). */
    static boolean datagenPrefix(String owner) {
        if (plainFunctionType(owner) || runtimeJsonBuilder(owner) || runtimeValue(owner)) return false;
        for (String p : DATAGEN_PREFIXES) if (owner.startsWith(p)) return true;
        return false;
    }

    /**
     * {@code PropertyDispatch}'s {@code TriFunction}/{@code QuadFunction}/{@code PentaFunction} live in a model generation package but are plain functional
     * interfaces that mods reuse in run-time code (a block's sound type computed through a {@code QuadFunction} of its state, level, position and entity):
     * a method taking one is not data generation, and emptying it made the block answer a null sound type (a crash when the block broke).
     */
    static boolean plainFunctionType(String owner) {
        return owner.startsWith("net/minecraft/data/models/blockstates/PropertyDispatch$") && owner.endsWith("Function");
    }

    /**
     * Vanilla's model and block-state JSON builders ({@code net.minecraft.data.models.model}: {@code DelegatedModel}, {@code ModelTemplate(s)},
     * {@code TextureMapping}, {@code ModelLocationUtils}; {@code net.minecraft.data.models.blockstates}: {@code MultiVariantGenerator}, {@code Variant},
     * {@code PropertyDispatch}, {@code MultiPartGenerator}) are values that only build JSON; 1.21.1 still has them with the same members. Mods use them at
     * run time to fill a resource pack they generate in memory: GTCEu builds every material block's and item's model and block state with them when the
     * models reload (emptied as data generation, its pack stayed empty and thousands of blocks and items had no model). Using them is not data
     * generation; a provider that builds JSON with them is still one by its own class.
     */
    static boolean runtimeJsonBuilder(String owner) {
        return owner.startsWith("net/minecraft/data/models/model/") || owner.startsWith("net/minecraft/data/models/blockstates/");
    }

    /** The static JSON helpers of vanilla's model generators ({@code BlockModelGenerators.createSimpleBlock}): run-time usable like the builders above. */
    private static boolean runtimeJsonHelper(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKESTATIC
                && (call.owner.equals("net/minecraft/data/models/BlockModelGenerators") || call.owner.equals("net/minecraft/data/models/ItemModelGenerators"));
    }

    private static boolean datagenName(String owner) {
        if (owner == null) return false;
        Boolean known = NAME_VERDICTS.get(owner);
        if (known == null) {
            known = datagenNameUncached(owner);
            NAME_VERDICTS.put(owner, known);
        }
        return known;
    }

    private static boolean datagenRole(String owner) {
        Boolean known = ROLE_VERDICTS.get(owner);
        if (known == null) {
            known = DATAGEN_ROLE.matcher(owner.substring(owner.lastIndexOf('/') + 1)).matches();
            ROLE_VERDICTS.put(owner, known);
        }
        return known;
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> PATTERN_VERDICTS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean nameMatches(String name) {
        Boolean known = PATTERN_VERDICTS.get(name);
        if (known == null) {
            known = DATAGEN_NAME.matcher(name).matches();
            PATTERN_VERDICTS.put(name, known);
        }
        return known;
    }

    private static boolean datagenNameUncached(String owner) {
        // the world generation "BlockStateProvider" (stateproviders) shares its name with the model data provider
        if (owner.startsWith("net/minecraft/world/level/levelgen/")) return false;
        if (DATAGEN_CLASSES.contains(owner)) return true;
        if (plainFunctionType(owner) || runtimeJsonBuilder(owner) || runtimeValue(owner)) return false;
        if (runtimeClassOfBuilder(owner)) return false;
        if (nameMatches(owner)) return !runtimeTypeOfABuilder(owner);
        for (String p : DATAGEN_PREFIXES) if (owner.startsWith(p)) return true;
        return false;
    }

    /** The simple name of a class nested in a data generation class that is itself data generation code (a builder's result, an anonymous class). */
    private static final java.util.regex.Pattern NESTED_DATAGEN = java.util.regex.Pattern.compile("(?i)\\d+|.*(Result|Finished|Provider|Builder|Generator|Datagen|Output|Json).*");

    /**
     * A class of another jar nested in a class that is data generation by its name, whose own name says it is not (Create's
     * {@code ProcessingRecipeBuilder$ProcessingRecipeFactory} and {@code $ProcessingRecipeParams}: the factory and parameters Create's recipe serializers take at
     * run time, so an add-on's serializer constructor taking the factory is run-time code and must stay). A class in a datagen package is not one.
     */
    private static boolean runtimeTypeOfABuilder(String owner) {
        int d = owner.lastIndexOf('$');
        if (d < 0 || owner.toLowerCase(java.util.Locale.ROOT).matches(".*/datagens?/.*")) return false;
        return !NESTED_DATAGEN.matcher(owner.substring(d + 1)).matches();
    }

    /** Applies the pass to all classes of a jar. */
    static Stats apply(List<ClassNode> nodes) {
        return apply(nodes, s -> false);
    }

    /**
     * {@code peerSuper}: super classes of another mod jar a shell keeps (that jar's own pass made a shell of a provider base too, and it keeps its type, as
     * Registrate's {@code RegistrateBlockstateProvider implements RegistrateProvider}): a lambda that builds the provider still type-checks (GTCEu's
     * {@code GregTechDatagen}, run at run time, failed with LambdaConversionException when its {@code GTBlockstateProvider} shell extended Object).
     */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper) {
        return apply(nodes, peerSuper, s -> false);
    }

    /** {@code keepAlso}: data generation classes of this jar that the mod set keeps (run-time code of another jar builds a subclass; {@link RuntimeProviders1201#keep}). */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso) {
        return apply(nodes, peerSuper, keepAlso, name -> false);
    }

    /**
     * {@code levelgenOutside} answers whether a class outside the jar (another jar of the set, the game) is or extends a world generation class
     * ({@code net/minecraft/world/level/levelgen/}), for a class of the jar whose super class lives there: such a class is run-time world generation.
     */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso,
            java.util.function.Predicate<String> levelgenOutside) {
        return apply(nodes, peerSuper, keepAlso, levelgenOutside, name -> false);
    }

    /** {@code plainPeer} answers whether a class of another jar is a plain builder family there ({@link Mc1201Hierarchy#plainPeerFamily}). */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso,
            java.util.function.Predicate<String> levelgenOutside, java.util.function.Predicate<String> plainPeer) {
        return apply(nodes, peerSuper, keepAlso, levelgenOutside, plainPeer, in -> false);
    }

    /** {@code counterpart}: whether an instruction using a data generation class of the game works in 1.21.1 ({@link DatagenCounterparts1201#has}). */
    static Stats apply(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso,
            java.util.function.Predicate<String> levelgenOutside, java.util.function.Predicate<String> plainPeer,
            java.util.function.Predicate<AbstractInsnNode> counterpart) {
        LEVELGEN_OUTSIDE.set(levelgenOutside);
        PLAIN_PEER.set(plainPeer);
        COUNTERPART.set(counterpart);
        try {
            return applyWith(nodes, peerSuper, keepAlso);
        } finally {
            LEVELGEN_OUTSIDE.remove();
            PLAIN_PEER.remove();
            COUNTERPART.remove();
        }
    }

    /**
     * For classes of other jars: a plain builder family there (HammerLib's recipe adapters, called by Solar Flux's recipe event handler) is run-time code
     * whatever its name says. Asked outside the name cache, which is shared by all jars.
     */
    private static final ThreadLocal<java.util.function.Predicate<String>> PLAIN_PEER = ThreadLocal.withInitial(() -> name -> false);

    /** See {@link #apply}: none outside an {@code apply}. */
    private static final ThreadLocal<java.util.function.Predicate<AbstractInsnNode>> COUNTERPART = ThreadLocal.withInitial(() -> in -> false);

    private static boolean datagenElsewhere(String owner) {
        return datagenName(owner) && !PLAIN_PEER.get().test(owner);
    }

    /** For {@link #isDatagenClass}: the current {@code apply}'s answer for classes outside the jar (none outside an {@code apply}). */
    private static final ThreadLocal<java.util.function.Predicate<String>> LEVELGEN_OUTSIDE = ThreadLocal.withInitial(() -> name -> false);

    private static Stats applyWith(List<ClassNode> nodes, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> keepAlso) {
        Stats stats = new Stats();
        if (LoaderFlags.KEEP_DATAGEN.on()) return stats; // diagnostics: measure the unresolved references with the datagen code in place
        Map<String, ClassNode> byName = new java.util.HashMap<>();
        for (ClassNode n : nodes) byName.put(n.name, n);
        Set<String> candidates = datagenClasses(nodes, byName, Set.of());
        Set<String> keep = new HashSet<>();
        VIEW.set(new JarView(byName.keySet(), candidates));
        try {
            for (String c : runtimeConstructed(nodes, candidates)) if (byName.containsKey(c)) keep.add(c);
        } finally {
            VIEW.remove();
        }
        for (String c : candidates) if (!keep.contains(c) && keepAlso.test(c)) keep.add(c);
        keep = expandKept(keep, byName, candidates, null);
        // the jar's own callbacks handed to a kept provider (a block's model generator taking the provider) run when it runs: they keep their body
        // when everything of the jar they use is kept too (a callback that also needs a builder the jar does not keep stays empty: kept alone, that
        // builder may not link in 1.21.1, and a fallback shell throws where an empty callback only leaves a model out)
        Set<MethodNode> callbacks = new HashSet<>();
        if (!keep.isEmpty()) {
            for (MethodNode m : runtimeCallbacks(nodes, keep, keptProviderTypes(keep, byName), candidates)) {
                boolean self = true;
                for (AbstractInsnNode in : m.instructions) {
                    String owner = in instanceof MethodInsnNode mi ? mi.owner : in instanceof FieldInsnNode fi ? fi.owner : in instanceof TypeInsnNode ti ? ti.desc : null;
                    if (owner != null && candidates.contains(owner) && !keptOrNested(owner, keep)) { self = false; break; }
                }
                for (Type t : Type.getArgumentTypes(m.desc)) {
                    if (t.getSort() == Type.OBJECT && candidates.contains(t.getInternalName()) && !keptOrNested(t.getInternalName(), keep)) self = false;
                }
                if (self) callbacks.add(m);
            }
        }
        Set<String> datagen = keep.isEmpty() ? candidates : datagenClasses(nodes, byName, keep);
        stats.kept.addAll(keep);
        stats.shells.addAll(datagen);
        Set<String> spared = keep.isEmpty() ? new HashSet<>() : new HashSet<>(sparedMethods(nodes, byName, keep, datagen));
        if (!callbacks.isEmpty()) {
            for (ClassNode n : nodes) for (MethodNode m : n.methods) if (callbacks.contains(m)) spared.add(n.name + "." + m.name + m.desc);
            spared.addAll(sparedFrom(callbacks, byName, keep, datagen));
        }
        VIEW.set(new JarView(byName.keySet(), datagen));
        // abstract methods removed below (owner.name+desc): the jar's own calls to them are data generation code too
        Set<String> removedAbstract = new HashSet<>();
        try {
        // methods the running game calls although their signature names a data generation type
        spared.addAll(DatagenReached1201.withoutGenerator(nodes, byName, datagen));
        // and those it calls whose code all works here: the run-time caller was kept, so what it calls runs too
        spared.addAll(DatagenReached1201.calledAtRunTime(nodes, byName, datagen, m -> runsHere(m, byName.keySet(), datagen)));
        if (!keep.isEmpty()) spared.addAll(DatagenReached1201.ofKeptProviders(nodes, keptProviderTypes(keep, byName), datagen));
        for (ClassNode n : nodes) {
            if (datagen.contains(n.name)) {
                for (MethodNode m : n.methods) {
                    if ((m.access & Opcodes.ACC_STATIC) == 0 && m.instructions != null && m.instructions.size() > 0) stats.lose(n.name, m.name);
                }
                shell(n, byName.keySet(), datagen, peerSuper);
                stats.shelled.add(n.name);
                stats.classes++;
            }
            // the code of a kept class, and of the classes nested in it, runs: it stays as written (references to shells are still retargeted)
            if (!keptOrNested(n.name, keep)) for (MethodNode m : n.methods) {
                // a method the kept code calls (directly or through other such methods) runs too
                if (spared.contains(n.name + "." + m.name + m.desc)) continue;
                String cause = emptyIfDatagen(n, m, byName, datagen, stats);
                if (cause != null) {
                    stats.methods++;
                    stats.emptied.add(n.name + "." + m.name + m.desc);
                    stats.lose(n.name, m.name + " [" + cause + "]");
                }
            }
            if (!datagen.contains(n.name)) stats.methods += retargetShellReferences(n, byName.keySet(), datagen, stats);
            if (!datagen.contains(n.name) && !keptOrNested(n.name, keep)) {
                // abstract methods that only datagen implementations override
                int before = n.methods.size();
                n.methods.removeIf(m -> {
                    boolean gone = (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0 && !m.name.equals("<init>") && descriptorUsesDatagen(m.desc)
                            && !spared.contains(n.name + "." + m.name + m.desc);
                    if (gone) {
                        stats.lose(n.name, m.name + " (abstract)");
                        removedAbstract.add(n.name + "." + m.name + m.desc);
                    }
                    return gone;
                });
                stats.methods += before - n.methods.size();
            }
        }
        if (!removedAbstract.isEmpty()) {
            for (ClassNode n : nodes) {
                if (!datagen.contains(n.name)) stats.methods += dropRemovedAbstractCalls(n, byName, removedAbstract, stats);
            }
        }
        // a shell's static initializer that builds a shell whose constructor throws (one under another jar's class: a recipe builder
        // that keeps a static dummy instance of itself, extending another mod's builder) would fail the class's initialization, and with it the
        // static helpers run-time code still calls (its recipe serializers' JSON readers): the instance becomes null
        Set<String> throwingShells = new HashSet<>();
        for (ClassNode n : nodes) {
            if (datagen.contains(n.name) && n.superName != null && !n.superName.equals("java/lang/Object")) throwingShells.add(n.name);
        }
        if (!throwingShells.isEmpty()) {
            for (ClassNode n : nodes) {
                if (!datagen.contains(n.name)) continue;
                for (MethodNode m : n.methods) {
                    if (m.name.equals("<clinit>") && nullShellConstructions(m, throwingShells) > 0) stats.lose(n.name, "<clinit> (shell instance left null)");
                }
            }
        }
        } finally {
            VIEW.remove();
        }
        return stats;
    }

    /**
     * Replaces each {@code NEW S; DUP; args; INVOKESPECIAL S.<init>} of a class in {@code shells} with a null of the same stack shape: the {@code NEW} becomes
     * {@code ACONST_NULL} and the constructor call pops its arguments and the duplicate. Returns the number replaced.
     */
    static int nullShellConstructions(MethodNode m, Set<String> shells) {
        if (m.instructions == null) return 0;
        java.util.ArrayDeque<AbstractInsnNode> news = new java.util.ArrayDeque<>();
        java.util.Map<AbstractInsnNode, AbstractInsnNode> pairs = new java.util.LinkedHashMap<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) news.push(t);
            else if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>")) {
                // the matching NEW is the latest one of the same class not yet paired (javac nests them like brackets)
                AbstractInsnNode match = null;
                for (AbstractInsnNode n : news) if (((TypeInsnNode) n).desc.equals(mi.owner)) { match = n; break; }
                if (match == null) continue;
                news.remove(match);
                if (shells.contains(mi.owner) && match.getNext() != null && match.getNext().getOpcode() == Opcodes.DUP) pairs.put(match, mi);
            }
        }
        for (var e : pairs.entrySet()) {
            m.instructions.set(e.getKey(), new InsnNode(Opcodes.ACONST_NULL));
            MethodInsnNode call = (MethodInsnNode) e.getValue();
            org.objectweb.asm.tree.InsnList pops = new org.objectweb.asm.tree.InsnList();
            Type[] args = Type.getArgumentTypes(call.desc);
            for (int i = args.length - 1; i >= 0; i--) pops.add(new InsnNode(args[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            pops.add(new InsnNode(Opcodes.POP));
            m.instructions.insert(call, pops);
            m.instructions.remove(call);
        }
        return pairs.size();
    }

    /** The jar's data generation classes (fixed point of {@link #isDatagenClass}); a class in {@code keep} never is one. */
    private static Set<String> datagenClasses(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> keep) {
        Set<String> datagen = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (ClassNode n : nodes) {
                if (datagen.contains(n.name) || keptOrNested(n.name, keep) || (n.access & Opcodes.ACC_ENUM) != 0) continue;
                if (isDatagenClass(n, datagen, byName)) {
                    datagen.add(n.name);
                    changed = true;
                }
            }
        }
        return datagen;
    }

    /** A class nested (at any depth) in one of {@code outer}. */
    private static boolean nestedIn(String name, Set<String> outer) {
        for (int d = name.lastIndexOf('$'); d > 0; d = name.lastIndexOf('$', d - 1)) if (outer.contains(name.substring(0, d))) return true;
        return false;
    }

    /**
     * A method of a kept class that does not link in 1.21.1 (it holds stand-ins): its body is replaced by the default answer, as a data generation
     * method of a normal class is (the receiver for a builder step returning its own type), so the class still constructs and the rest of it runs.
     */
    static void emptyUnlinked(ClassNode owner, MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks = new ArrayList<>();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        Type ret = Type.getReturnType(m.desc);
        switch (ret.getSort()) {
            case Type.VOID -> m.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.LONG -> { m.instructions.add(new InsnNode(Opcodes.LCONST_0)); m.instructions.add(new InsnNode(Opcodes.LRETURN)); }
            case Type.FLOAT -> { m.instructions.add(new InsnNode(Opcodes.FCONST_0)); m.instructions.add(new InsnNode(Opcodes.FRETURN)); }
            case Type.DOUBLE -> { m.instructions.add(new InsnNode(Opcodes.DCONST_0)); m.instructions.add(new InsnNode(Opcodes.DRETURN)); }
            case Type.OBJECT, Type.ARRAY -> {
                boolean self = (m.access & Opcodes.ACC_STATIC) == 0 && ret.getSort() == Type.OBJECT && ret.getInternalName().equals(owner.name);
                m.instructions.add(self ? new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0) : new InsnNode(Opcodes.ACONST_NULL));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
            default -> { m.instructions.add(new InsnNode(Opcodes.ICONST_0)); m.instructions.add(new InsnNode(Opcodes.IRETURN)); }
        }
        m.maxStack = 2;
    }

    static boolean keptOrNested(String name, Set<String> keep) {
        if (keep.isEmpty()) return false;
        if (keep.contains(name)) return true;
        for (int d = name.lastIndexOf('$'); d > 0; d = name.lastIndexOf('$', d - 1)) if (keep.contains(name.substring(0, d))) return true;
        return false;
    }

    /**
     * {@code keep} with what its code needs at run time, to a fixed point: the super classes and interfaces of the jar that are data generation classes
     * ({@code candidates}), and the candidates the kept classes' own code uses (a field read, a call, a {@code NEW}, a cast: GTCEu's
     * {@code RuntimeBlockStateProvider} hands {@code RuntimeExistingFileHelper.INSTANCE} to its super constructor). {@code external}, when not null, also
     * collects data generation classes of other jars (by name) that the kept code uses.
     */
    /**
     * The methods of the jar's classes that are not shells which the kept classes' code calls, and the methods those call in turn ({@code owner.name+desc},
     * at the class that declares them). They are not emptied: LibX's kept tag provider base reads {@code DatagenContext.output()}, which looks like data
     * generation code by its types.
     */
    static Set<String> sparedMethods(List<ClassNode> nodes, Map<String, ClassNode> byName, Set<String> keep, Set<String> shells) {
        Set<String> spared = new HashSet<>();
        java.util.ArrayDeque<MethodNode> todo = new java.util.ArrayDeque<>();
        for (ClassNode n : nodes) if (keptOrNested(n.name, keep)) todo.addAll(n.methods);
        while (!todo.isEmpty()) {
            MethodNode m = todo.poll();
            if (m.instructions == null) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi)) continue;
                // a class of the jar may come out of the renaming as its own super class (a jar that carries the Forge API classes): each once
                Set<String> walked = new HashSet<>();
                for (String owner = mi.owner; owner != null && walked.add(owner); ) {
                    ClassNode c = byName.get(owner);
                    if (c == null || shells.contains(owner) || keptOrNested(owner, keep)) break;
                    MethodNode found = null;
                    for (MethodNode x : c.methods) if (x.name.equals(mi.name) && x.desc.equals(mi.desc)) found = x;
                    if (found != null) {
                        if (spared.add(owner + "." + mi.name + mi.desc)) todo.add(found);
                        break;
                    }
                    owner = c.superName;
                }
            }
        }
        return spared;
    }

    /**
     * The provider types a kept class is: the kept classes and their super classes and interfaces outside the jar (Registrate's
     * {@code RegistrateBlockstateProvider} under GTCEu's kept {@code GTBlockstateProvider}).
     */
    static Set<String> keptProviderTypes(Set<String> keep, Map<String, ClassNode> byName) {
        Set<String> out = new HashSet<>(keep);
        for (String k : keep) {
            ClassNode n = byName.get(k);
            if (n == null) continue;
            if (n.superName != null && !byName.containsKey(n.superName) && !n.superName.equals("java/lang/Object")) out.add(n.superName);
            if (n.interfaces != null) for (String i : n.interfaces) if (!byName.containsKey(i)) out.add(i);
        }
        return out;
    }

    /** Methods of the jar's non-candidate classes whose parameters name one of the provider types: callbacks a kept provider runs. */
    static Set<MethodNode> runtimeCallbacks(List<ClassNode> nodes, Set<String> keep, Set<String> providerTypes, Set<String> candidates) {
        Set<MethodNode> out = new HashSet<>();
        for (ClassNode n : nodes) {
            if (candidates.contains(n.name) && !keep.contains(n.name)) continue;
            for (MethodNode m : n.methods) {
                if (m.instructions == null || m.instructions.size() == 0) continue;
                for (Type t : Type.getArgumentTypes(m.desc)) {
                    if (t.getSort() == Type.OBJECT && providerTypes.contains(t.getInternalName())) {
                        out.add(m);
                        break;
                    }
                }
            }
        }
        return out;
    }

    /** {@link #sparedMethods} started from the given methods instead of the kept classes' methods. */
    private static Set<String> sparedFrom(Set<MethodNode> start, Map<String, ClassNode> byName, Set<String> keep, Set<String> shells) {
        Set<String> spared = new HashSet<>();
        java.util.ArrayDeque<MethodNode> todo = new java.util.ArrayDeque<>(start);
        while (!todo.isEmpty()) {
            MethodNode m = todo.poll();
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (!(in instanceof MethodInsnNode mi)) continue;
                for (String owner = mi.owner; owner != null; ) {
                    ClassNode c = byName.get(owner);
                    if (c == null || shells.contains(owner) || keptOrNested(owner, keep)) break;
                    MethodNode found = null;
                    for (MethodNode x : c.methods) if (x.name.equals(mi.name) && x.desc.equals(mi.desc)) found = x;
                    if (found != null) {
                        if (spared.add(owner + "." + mi.name + mi.desc)) todo.add(found);
                        break;
                    }
                    owner = c.superName;
                }
            }
        }
        return spared;
    }

    private static Set<String> expandKept(Set<String> keep, Map<String, ClassNode> byName, Set<String> candidates, Set<String> external) {
        Set<String> out = superClosure(keep, byName, candidates);
        boolean changed = true;
        while (changed) {
            changed = false;
            Set<String> used = new HashSet<>();
            List<MethodNode> walk = new ArrayList<>();
            Set<MethodNode> walked = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (ClassNode n : byName.values()) {
                if (!keptOrNested(n.name, out)) continue;
                for (MethodNode m : n.methods) if (walked.add(m)) walk.add(m);
            }
            // and the methods of the jar's other classes those call: a kept list may build its entries through a helper that is no data generation
            // class itself (Create: Connected's advancements make their triggers through CCTriggers.addSimple)
            for (int i = 0; i < walk.size(); i++) { // grows while walked
                MethodNode m = walk.get(i);
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    String owner = null;
                    if (in instanceof MethodInsnNode mi) owner = mi.owner;
                    else if (in instanceof FieldInsnNode fi) owner = fi.owner;
                    else if (in instanceof TypeInsnNode ti) owner = ti.desc;
                    if (owner == null || owner.startsWith("[")) continue;
                    ClassNode other = byName.get(owner);
                    if (in instanceof MethodInsnNode mi && other != null && !candidates.contains(owner)) {
                        for (MethodNode x : other.methods) if (x.name.equals(mi.name) && x.desc.equals(mi.desc) && walked.add(x)) walk.add(x);
                    }
                    if (out.contains(owner)) continue;
                    if (candidates.contains(owner)) used.add(owner);
                    else if (external != null && other == null && !owner.startsWith("net/minecraft/") && !owner.startsWith("net/neoforged/") && datagenName(owner)) external.add(owner);
                }
            }
            if (!used.isEmpty()) {
                Set<String> grown = new HashSet<>(out);
                grown.addAll(used);
                out = superClosure(grown, byName, candidates);
                changed = true;
            }
        }
        return out;
    }

    /** {@code keep} with the super classes and interfaces of the jar that are data generation classes ({@code candidates}). */
    private static Set<String> superClosure(Set<String> keep, Map<String, ClassNode> byName, Set<String> candidates) {
        Set<String> out = new java.util.TreeSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(keep);
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!out.add(c)) continue;
            ClassNode n = byName.get(c);
            if (n == null) continue;
            if (n.superName != null && candidates.contains(n.superName)) todo.add(n.superName);
            if (n.interfaces != null) for (String i : n.interfaces) if (candidates.contains(i)) todo.add(i);
        }
        return out;
    }

    /**
     * The jar's methods that run in the game: those of classes that are neither data generation by the verdict nor by name, unless their descriptor
     * names a data generation type or {@code GatherDataEvent} (class initializers and constructors always), and every method of the jar such a method
     * calls. In a class of the verdict only its static members count: a static call or a static field read from the game runs the class's initializer, whatever
     * else the class is (a mod's advancement list is a provider too, and its blocks read the advancements from its static fields); its instances are the
     * generator's. A mod may keep run-time code in a data generation package (Create: Connected's advancement triggers
     * sit in {@code datagen.advancements}; its advancement list builds them through {@code addSimple}, whose descriptor names the trigger's class, and
     * common setup registers them).
     */
    private static List<MethodNode> runtimeMethods(List<ClassNode> nodes, Set<String> candidates) {
        Map<String, ClassNode> byName = new java.util.HashMap<>();
        for (ClassNode c : nodes) byName.put(c.name, c);
        List<MethodNode> out = new ArrayList<>();
        Set<MethodNode> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (ClassNode c : nodes) {
            if (candidates.contains(c.name) || datagenName(c.name) || nestedIn(c.name, candidates)) continue;
            for (MethodNode m : c.methods) {
                if (m.instructions == null || m.instructions.size() == 0) continue;
                boolean init = m.name.equals("<init>") || m.name.equals("<clinit>");
                if (!init && (descriptorUsesDatagen(m.desc) || m.desc.contains("Lnet/neoforged/neoforge/data/event/GatherDataEvent;"))) continue;
                if (seen.add(m)) out.add(m);
            }
        }
        for (int i = 0; i < out.size(); i++) { // grows while walked
            for (AbstractInsnNode in : out.get(i).instructions) {
                // a call, a static field, or a method reference handed on (common setup's CCAdvancements::register)
                org.objectweb.asm.Handle call = null;
                if (in instanceof MethodInsnNode mi) {
                    call = new org.objectweb.asm.Handle(mi.getOpcode() == Opcodes.INVOKESTATIC ? Opcodes.H_INVOKESTATIC : Opcodes.H_INVOKEVIRTUAL, mi.owner, mi.name, mi.desc, false);
                } else if (in instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.PUTSTATIC)) {
                    call = new org.objectweb.asm.Handle(Opcodes.H_GETSTATIC, f.owner, f.name, f.desc, false);
                } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d && d.bsmArgs.length >= 2 && d.bsmArgs[1] instanceof org.objectweb.asm.Handle h) call = h;
                if (call == null) continue;
                ClassNode owner = byName.get(call.getOwner());
                if (owner == null) continue;
                boolean field = call.getTag() == Opcodes.H_GETSTATIC;
                if (!field && call.getTag() != Opcodes.H_INVOKESTATIC && (candidates.contains(owner.name) || nestedIn(owner.name, candidates))) continue;
                if (!field && takesGenerator(call.getDesc())) continue;
                if (!field) for (MethodNode m : owner.methods) {
                    if (m.name.equals(call.getName()) && m.desc.equals(call.getDesc()) && m.instructions != null && m.instructions.size() > 0 && seen.add(m)) out.add(m);
                }
                // the class's initializer runs with it
                for (MethodNode m : owner.methods) if (m.name.equals("<clinit>") && m.instructions != null && seen.add(m)) out.add(m);
            }
        }
        return out;
    }

    /**
     * Whether a method is handed something only the data generator has: its event, or a data generation type from outside the jar. Such a method is a
     * factory for the generator, whoever refers to it (Registrate lists its providers in the initializer of a run-time class,
     * {@code (owner, event) -> new RegistrateBlockstateProvider(...)}); types of the jar's own say nothing.
     */
    private static boolean takesGenerator(String desc) {
        JarView v = VIEW.get();
        for (Type t : Type.getArgumentTypes(desc)) {
            if (t.getSort() == Type.ARRAY) t = t.getElementType();
            if (t.getSort() != Type.OBJECT) continue;
            if (t.getInternalName().equals("net/neoforged/neoforge/data/event/GatherDataEvent")) return true;
            if ((v == null || !v.jar.contains(t.getInternalName())) && datagenElsewhere(t.getInternalName())) return true;
        }
        return false;
    }

    /**
     * Classes built by run-time code of the jar ({@link #runtimeMethods}) that are data generation classes by its verdict ({@code candidates}, for classes of
     * the jar) or by name (another jar's provider): the target of a {@code NEW} or a constructor reference there. Needs {@link #VIEW} bound for the jar's
     * verdicts.
     */
    static Set<String> runtimeConstructed(List<ClassNode> nodes, Set<String> candidates) {
        Set<String> out = new java.util.TreeSet<>();
        for (MethodNode m : runtimeMethods(nodes, candidates)) {
            for (AbstractInsnNode in : m.instructions) {
                String target = null;
                if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) {
                    // new Gen()::generate (Registrate's blockstate callbacks): the object only carries a method for data generation
                    if (!boundAsMethodReference(t)) target = t.desc;
                } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d && d.bsmArgs.length >= 2 && d.bsmArgs[1] instanceof org.objectweb.asm.Handle h
                        && h.getTag() == Opcodes.H_NEWINVOKESPECIAL && !descriptorUsesDatagen(h.getDesc())) {
                    // Provider::new taking the data generator's types is a factory handed to data generation; another constructor reference builds at run time
                    target = h.getOwner();
                }
                if (target == null) continue;
                if (candidates.contains(target) || (!target.startsWith("net/minecraft/") && !target.startsWith("net/neoforged/") && datagenName(target))) out.add(target);
            }
        }
        return out;
    }

    /**
     * A {@code NEW} whose object, once constructed, is only the bound receiver of a method reference ({@code new Gen()::generate}: javac's
     * {@code invokespecial <init>}, then {@code dup; invokestatic Objects.requireNonNull; pop} or {@code getClass}, then the {@code invokedynamic}).
     */
    private static boolean boundAsMethodReference(TypeInsnNode alloc) {
        int depth = 0;
        AbstractInsnNode in = alloc.getNext();
        for (; in != null; in = in.getNext()) {
            if (in.getOpcode() == Opcodes.NEW) depth++;
            if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>")) {
                if (depth == 0 && mi.owner.equals(alloc.desc)) break;
                if (depth > 0) depth--;
            }
        }
        if (in == null) return false;
        for (in = in.getNext(); in != null; in = in.getNext()) {
            if (in.getOpcode() < 0 || in.getOpcode() == Opcodes.DUP || in.getOpcode() == Opcodes.POP) continue;
            if (in instanceof MethodInsnNode mi && (mi.name.equals("requireNonNull") || mi.name.equals("getClass"))) continue;
            return in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d && d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory");
        }
        return false;
    }

    /**
     * What one jar tells the mod set ({@link RuntimeProviders1201}): {@code N <class>} for each data generation class its run-time code builds, {@code S <class>
     * <supertypes...>} for each of its data generation classes. {@code nodes}: the jar's classes after the Forge renames, with code.
     */
    static List<String> facts(List<ClassNode> nodes) {
        Map<String, ClassNode> byName = new java.util.HashMap<>();
        for (ClassNode n : nodes) byName.put(n.name, n);
        Set<String> candidates = datagenClasses(nodes, byName, Set.of());
        List<String> out = new ArrayList<>();
        VIEW.set(new JarView(byName.keySet(), candidates));
        try {
            Set<String> seed = new HashSet<>();
            Set<String> external = new java.util.TreeSet<>();
            for (String c : runtimeConstructed(nodes, candidates)) {
                if (byName.containsKey(c)) seed.add(c);
                else external.add(c);
            }
            external.addAll(seed.isEmpty() ? Set.of() : expandKept(seed, byName, candidates, external));
            for (String c : external) out.add("N " + c);
        } finally {
            VIEW.remove();
        }
        for (String c : new java.util.TreeSet<>(candidates)) {
            ClassNode n = byName.get(c);
            StringBuilder sb = new StringBuilder("S ").append(c);
            if (n.superName != null && !n.superName.equals("java/lang/Object")) sb.append(' ').append(n.superName);
            if (n.interfaces != null) for (String i : n.interfaces) sb.append(' ').append(i);
            out.add(sb.toString());
        }
        return out;
    }

    /**
     * A kept class that does not link in 1.21.1 (the soft link replaced some of its references): it becomes a shell after all, whose constructors throw a
     * named exception instead of disappearing (the run-time code that builds it then fails where it builds it, as a counted loss, not with a NoSuchMethodError).
     */
    static void fallback(ClassNode n, Set<String> jar, Set<String> datagen, java.util.function.Predicate<String> peerSuper) {
        fallback(n, jar, datagen, peerSuper, name -> false);
    }

    /**
     * @param hosted whether 1.21.1 has a class to extend by that name: the shell then stays under it. The jar's callbacks were kept with the class and hand it on
     *               as its parent (Create's block models: "RegistrateBlockstateProvider is not assignable to BlockStateProvider")
     */
    static void fallback(ClassNode n, Set<String> jar, Set<String> datagen, java.util.function.Predicate<String> peerSuper, java.util.function.Predicate<String> hosted) {
        String parent = n.superName;
        fallBack(n, jar, datagen, peerSuper);
        if (parent != null && "java/lang/Object".equals(n.superName) && hosted.test(parent)) n.superName = parent;
    }

    private static void fallBack(ClassNode n, Set<String> jar, Set<String> datagen, java.util.function.Predicate<String> peerSuper) {
        List<MethodNode> inits = new ArrayList<>();
        for (MethodNode m : n.methods) if (m.name.equals("<init>")) inits.add(m);
        shell(n, jar, datagen, peerSuper);
        n.methods.removeIf(m -> m.name.equals("<init>"));
        for (MethodNode m : inits) {
            m.instructions.clear();
            m.tryCatchBlocks = new ArrayList<>();
            m.localVariables = null;
            m.signature = null;
            m.visibleAnnotations = null;
            m.invisibleAnnotations = null;
            m.visibleParameterAnnotations = null;
            m.invisibleParameterAnnotations = null;
            m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/UnsupportedOperationException"));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            m.instructions.add(new LdcInsnNode("Legacy Connector: " + n.name.replace('/', '.') + " generates data at run time, but its data generation code does not link in 1.21.1"));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "(Ljava/lang/String;)V", false));
            m.instructions.add(new InsnNode(Opcodes.ATHROW));
            m.maxStack = 3;
            n.methods.add(m);
        }
    }

    private static boolean isDatagenClass(ClassNode n, Set<String> known, Map<String, ClassNode> byName) {
        java.util.function.Predicate<String> levelgenOutside = LEVELGEN_OUTSIDE.get();
        // by name alone only a class that has a super class to be a provider of (a plain builder or record is used at run time too: AE2's EntropyRecipeBuilder)
        if ((n.access & Opcodes.ACC_INTERFACE) == 0 && nameMatches(n.name)
                && !"java/lang/Object".equals(n.superName) && !"java/lang/Record".equals(n.superName)
                && !extendsLevelgen(n, byName, levelgenOutside) && !runtimeGameSuper(n.superName) && !plainBuilderFamily(n, byName)) return true;
        if (datagenSuper(n.superName, known, byName) && !extendsLevelgen(n, byName, levelgenOutside)) return true;
        if (LEGACY_RECIPE_RESULT.equals(n.superName)) return true;
        if (advancementTab(n)) return true;
        // a class that extends a runtime game class (a block entity, an entity...) is not a data generator because it implements an interface whose NAME looks like one
        // (Immersive Engineering's IEBlockInterfaces.BlockstateProvider, a block state interface of its block entities)
        // (this runs after the remap: a Forge super class is a NeoForge class or one of the layer's facades by now, which runtimeGameSuper accepts too)
        boolean runtimeSuper = runtimeGameSuper(n.superName);
        if (!runtimeSuper && n.interfaces != null) for (String i : n.interfaces) if (datagenInterface(i, known, byName)) return true;
        int dollar = n.name.lastIndexOf('$');
        // a class nested in a provider is datagen too, unless it extends a run-time game or loader class: a loot modifier kept next to the provider that
        // generates its JSON is registered and run in the game
        if (dollar > 0 && known.contains(n.name.substring(0, dollar))) return !runtimeGameSuper(n.superName);
        return false;
    }

    /**
     * A builder whose super classes are all the jar's own, up to {@code Object} or {@code Record}, outside a datagen package: a family of plain builders the
     * jar wrote for itself, like the single plain builder the name rule already spares (AE2's EntropyRecipeBuilder). HammerLib's run-time recipe adapters
     * ({@code core/adapter/recipe}: {@code SmeltingRecipeBuilder} extends its {@code AbstractCookingRecipeBuilder} extends its {@code RecipeBuilder}) build
     * recipes on every reload ({@code RegisterRecipesEvent}); shelled by their names, the recipes of the mods using them (Solar Flux) were gone. Data generation
     * code in such a family is still found method by method (a method using only data generation types is emptied); a family that reaches a class of
     * another jar or of the game, or an interface of data generation, is judged as before.
     */
    static boolean plainBuilderFamily(ClassNode n, Map<String, ClassNode> byName) {
        if (n.name.toLowerCase(java.util.Locale.ROOT).matches(".*/datagens?/.*")) return false;
        ClassNode c = n;
        for (int depth = 0; c != null && depth < 32; depth++) {
            if (c.interfaces != null) for (String i : c.interfaces) if (datagenName(i) || nameMatchesProvider(i)) return false;
            if ("java/lang/Object".equals(c.superName) || "java/lang/Record".equals(c.superName)) return true;
            c = c.superName == null ? null : byName.get(c.superName);
        }
        return false;
    }

    /** An interface whose name says data provider (a mod's own {@code IRecipeProvider}): a family implementing one is data generation. */
    private static boolean nameMatchesProvider(String name) {
        String simple = name.substring(name.lastIndexOf('/') + 1);
        return simple.contains("Provider") || simple.contains("FinishedRecipe") || simple.contains("Datagen");
    }

    /**
     * An advancement tab of a 1.19 {@code AdvancementProvider}: a class that is a {@code Consumer<Consumer<Advancement>>} (vanilla's own tabs had that shape;
     * 1.20 made them {@code AdvancementSubProvider}). Only the provider runs it, to write the tab's advancement files.
     */
    static boolean advancementTab(ClassNode n) {
        return n.signature != null && (n.access & Opcodes.ACC_INTERFACE) == 0 && n.interfaces != null && n.interfaces.contains("java/util/function/Consumer")
                && (n.signature.contains("Ljava/util/function/Consumer<Ljava/util/function/Consumer<Lnet/minecraft/advancements/Advancement;>;>;")
                || n.signature.contains("Ljava/util/function/Consumer<Ljava/util/function/Consumer<Lnet/minecraft/advancements/AdvancementHolder;>;>;"));
    }

    /** Instance methods of the class whose descriptors name no data generation type, other than a provider's own {@code getName}/{@code run} and Object's. */
    private static int runtimeMethods(ClassNode n) {
        int count = 0;
        for (MethodNode m : n.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0 || m.name.startsWith("<")) continue;
            if (Set.of("getName", "run", "toString", "hashCode", "equals").contains(m.name) || descriptorUsesDatagen(m.desc)) continue;
            count++;
        }
        return count;
    }

    /**
     * A super class of the game or the loader that the running game uses (a loot modifier, a block, an entity), not one of the data generation packages: a
     * class in a package called datagen that extends one is run time code (a global loot modifier kept next to the providers that write its JSON); its
     * shell returned no codec and the data packs failed to load.
     */
    static boolean runtimeGameSuper(String sup) {
        if (sup == null) return false;
        // the layer's stand-ins too (org/kylebeep/legacyconnector/...): a Forge 1.18-and-older loot modifier serializer extends GlobalLootModifierSerializer1182
        boolean game = sup.startsWith("net/minecraft/") || sup.startsWith("net/minecraftforge/") || sup.startsWith("net/neoforged/") || sup.startsWith("legacyconnector/")
                || sup.startsWith("org/kylebeep/legacyconnector/");
        return game && !sup.contains("/data/") && !sup.contains("/datagen/") && !datagenName(sup);
    }

    /** A class whose super chain (through the jar's own classes) reaches a world generation class: a state provider of the mod's trees is not model data generation. */
    /**
     * The class extends a world generation class: its name may end in "BlockStateProvider" (a feature's block state provider, not the model data
     * provider). A super class in another jar of the set is asked through {@code levelgenOutside}: an addon's provider that extends its parent
     * mod's abstract provider ({@code AbstractSupplierBlockStateProvider} over the game's {@code BlockStateProvider}) was taken for a data
     * generator, and every configured feature built with it returned null.
     */
    private static boolean extendsLevelgen(ClassNode n, Map<String, ClassNode> byName, java.util.function.Predicate<String> levelgenOutside) {
        String sup = n.superName;
        for (int depth = 0; sup != null && depth < 16; depth++) {
            if (sup.startsWith("net/minecraft/world/level/levelgen/")) return true;
            ClassNode next = byName.get(sup);
            if (next == null) return levelgenOutside.test(sup);
            sup = next.superName;
        }
        return false;
    }

    private static boolean datagenSuper(String name, Set<String> known, Map<String, ClassNode> byName) {
        // a super class of the jar is decided by its own (earlier) verdict; only classes of other jars and of the game are judged by name
        if (name != null && byName.containsKey(name)) return known.contains(name);
        return name != null && (known.contains(name) || datagenName(name));
    }

    private static final java.util.regex.Pattern BUILDER_RESULT = java.util.regex.Pattern.compile("(?i).*(Result|Finished).*");

    /**
     * A class of another jar nested in its recipe builder that is no finished-recipe result: a processing recipe's parameter object
     * ({@code ProcessingRecipeBuilder$ProcessingRecipeParams}) that the recipe's constructor takes at run time. A subclass of it in another mod was
     * emptied as a data generator (no super class, no methods) and every recipe built with it failed with a VerifyError.
     */
    static boolean runtimeClassOfBuilder(String name) {
        int dollar = name.indexOf('$');
        if (dollar <= 0 || name.startsWith("net/minecraft/") || name.startsWith("net/neoforged/") || name.startsWith("legacyconnector/")) return false;
        String outer = name.substring(0, dollar);
        if (!outer.endsWith("RecipeBuilder") || outer.contains("/datagen/") || outer.contains("/datagens/")) return false;
        String nested = name.substring(name.lastIndexOf('$') + 1);
        return !BUILDER_RESULT.matcher(nested).matches() && !nameMatches(nested);
    }

    /**
     * An interface that makes its implementors data generators: the jar's own by its verdict, the game's and the loader's data interfaces
     * ({@code DataProvider}, the data packages), or one in a package called datagen. Another jar's interface is NOT judged by its name: a library's
     * mixin interface for game objects can be called like a provider (Titanium's {@code IRecipeProvider}, implemented by Industrial Foregoing's
     * blocks and conveyor upgrades, which exist at run time), and its own jar does not count it as data generation either.
     */
    private static boolean datagenInterface(String name, Set<String> known, Map<String, ClassNode> byName) {
        if (name == null) return false;
        if (byName.containsKey(name) || known.contains(name)) return known.contains(name);
        if (DATAGEN_CLASSES.contains(name)) return true;
        for (String p : DATAGEN_PREFIXES) if (name.startsWith(p)) return true;
        return name.contains("/datagen/") || name.contains("/datagens/");
    }

    /** A provider class turns into a shell: nothing to link, nothing to run. */
    private static void shell(ClassNode n, Set<String> jar, Set<String> datagen, java.util.function.Predicate<String> peerSuper) {
        n.signature = null;
        // the jar's own interfaces stay (shells too, or plain mod interfaces): a lambda typed with one and returning the shell is linked when its class
        // initialises, even if only data generation calls it (Registrate's ProviderType: RegistrateItemModelProvider as a RegistrateProvider, or
        // LambdaConversionException in Create and every Registrate mod); interfaces of the game and of other jars go
        n.interfaces = n.interfaces == null ? new ArrayList<>() : new ArrayList<>(n.interfaces.stream().filter(jar::contains).toList());
        // static fields stay: a tag provider class doubles as the holder of the mod's TagKey constants
        List<org.objectweb.asm.tree.FieldNode> fields = new ArrayList<>();
        for (org.objectweb.asm.tree.FieldNode f : n.fields) if ((f.access & Opcodes.ACC_STATIC) != 0) fields.add(f);
        n.fields = fields;
        n.visibleAnnotations = null;
        n.invisibleAnnotations = null;
        n.visibleTypeAnnotations = null;
        n.invisibleTypeAnnotations = null;
        n.recordComponents = null;
        n.permittedSubclasses = null;
        // nested classes stay nest members of this host: a shell nest member keeps its static helpers, and its private ones are reached from the host (Mantle's MantleTags.Blocks.init)
        if (n.nestMembers != null) n.nestMembers = new ArrayList<>(n.nestMembers.stream().filter(jar::contains).toList());
        // the super class becomes Object unless it is another class of the jar (which is a shell too, or kept as it was)
        if (n.superName != null && !jar.contains(n.superName) && !n.superName.equals("java/lang/Record") && !peerSuper.test(n.superName)) n.superName = "java/lang/Object";
        List<MethodNode> kept = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) {
                m.signature = null; // generic signatures name the datagen types too
                kept.add(m);
                continue;
            }
            if (!m.name.equals("<init>") || descriptorUsesDatagen(m.desc)) continue;
            m.signature = null;
            m.visibleAnnotations = null;
            m.invisibleAnnotations = null;
            m.visibleParameterAnnotations = null;
            m.invisibleParameterAnnotations = null;
            m.exceptions = new ArrayList<>();
            m.tryCatchBlocks = new ArrayList<>();
            m.localVariables = null;
            m.instructions.clear();
            if ("java/lang/Object".equals(n.superName)) {
                m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
                m.instructions.add(new InsnNode(Opcodes.RETURN));
                m.maxStack = 1;
            } else {
                throwing(m);
            }
            kept.add(m);
        }
        n.methods = kept;
    }

    /**
     * Lambda method references whose implementation is an instance method of a shell ({@code new Gen()::generate}, handed to a builder that calls it only in
     * data generation): the shell has no instance methods left, so linking the reference would fail. It points to a new method of this class instead, taking
     * the captured values and the interface's parameters and returning the default value. So does a constructor reference to a shell constructor that was
     * dropped.
     */
    private static int retargetShellReferences(ClassNode n, Set<String> jar, Set<String> datagen, Stats stats) {
        int count = 0;
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode insn : m.instructions) {
                if (!(insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                        || d.bsmArgs.length < 3 || !(d.bsmArgs[1] instanceof org.objectweb.asm.Handle impl) || !(d.bsmArgs[2] instanceof Type instantiated)) continue;
                int tag = impl.getTag();
                if (tag == Opcodes.H_INVOKESTATIC) continue;
                // a constructor reference to a shell constructor the shell dropped (its parameters are data generation types: Rechiseled's
                // addProvider(RechiseledTextureProvider::new), linked when the mod's constructor runs) gets the stub too; a kept constructor still links
                if (tag == Opcodes.H_NEWINVOKESPECIAL && !(datagen.contains(impl.getOwner()) && descriptorUsesDatagen(impl.getDesc()))) continue;
                // the method may be the shell's own or one it inherited from a library class (Registrate's SpecialBlockStateGen.generate): the bound receiver
                // (the first captured value) is a shell either way, and no longer a subtype of the library class
                Type[] captured = Type.getArgumentTypes(d.desc);
                boolean shellReceiver = captured.length > 0 && captured[0].getSort() == Type.OBJECT && datagen.contains(captured[0].getInternalName());
                // an unbound reference (RegistrateBlockLootTables::dropSelf, the receiver is the interface's first parameter) to a shell, or a reference whose
                // method a vanilla data generation class declares (1.19.2's BlockLoot, gone in 1.19.3): only data generation calls either
                Type[] params = instantiated.getArgumentTypes();
                boolean unboundShell = captured.length == 0 && params.length > 0 && params[0].getSort() == Type.OBJECT && datagen.contains(params[0].getInternalName());
                // (one 1.21.1 still has is a method like any other: SoundDefinition::with handed on by run-time code)
                boolean vanillaDatagen = datagenPrefix(impl.getOwner()) && !COUNTERPART.get().test(referenced(impl));
                if (!datagen.contains(impl.getOwner()) && !shellReceiver && !unboundShell && !vanillaDatagen) continue;
                StringBuilder desc = new StringBuilder("(");
                for (Type t : Type.getArgumentTypes(d.desc)) desc.append(t.getDescriptor());
                for (Type t : instantiated.getArgumentTypes()) desc.append(t.getDescriptor());
                Type ret = instantiated.getReturnType();
                desc.append(')').append(ret.getDescriptor());
                // a constructor reference's implementation is named <init>, which no other method may be called (ClassFormatError)
                String implName = tag == Opcodes.H_NEWINVOKESPECIAL ? "new" : impl.getName();
                MethodNode stub = defaultStub("mcc$datagen$" + (added.size()) + "$" + implName, desc.toString(), jar);
                added.add(stub);
                d.bsmArgs[1] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, n.name, stub.name, stub.desc, (n.access & Opcodes.ACC_INTERFACE) != 0);
                stats.lose(n.name, m.name + " (reference to " + impl.getOwner().substring(impl.getOwner().lastIndexOf('/') + 1) + "::" + implName + ")");
                count++;
            }
        }
        n.methods.addAll(added);
        return count;
    }

    /**
     * The jar's own calls to an abstract method this pass removed (one whose descriptor names data generation types: valhelsia_core's
     * {@code DatapackRegistryClass.bootstrap(BootstapContext)}, called from its constructor; a Registrate model callback calling
     * {@code IFoodType.model(DataGenContext, RegistrateItemModelProvider)}) are taken out like the method: the arguments and the receiver are popped and the
     * call's result is the default value, as for the other data generation code of the pass; a method reference to it (twilightdelight's
     * {@code item.model(type::model)}) points at a generated method of the class that returns the default value. Left in place they would not link (each
     * became a soft link that does nothing or throws, and counted as an unresolved reference to the mod's own class). A call whose owner, or a jar class
     * between the owner and the declaring class, declares a concrete method of the same name and descriptor still links and stays. Returns the number of
     * calls and references taken out.
     */
    static int dropRemovedAbstractCalls(ClassNode n, Map<String, ClassNode> byName, Set<String> removedAbstract, Stats stats) {
        int count = 0;
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                // a method reference to it (Registrate's item.model(type::model)): the lambda points at a generated method that does nothing, as a
                // reference to a shell's method does
                if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d && d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                        && d.bsmArgs.length >= 3 && d.bsmArgs[1] instanceof org.objectweb.asm.Handle impl && d.bsmArgs[2] instanceof Type instantiated
                        && (impl.getTag() == Opcodes.H_INVOKEVIRTUAL || impl.getTag() == Opcodes.H_INVOKEINTERFACE)
                        && descriptorUsesDatagen(impl.getDesc()) && callsRemovedAbstract(impl.getOwner(), impl.getName() + impl.getDesc(), byName, removedAbstract)) {
                    StringBuilder desc = new StringBuilder("(");
                    for (Type t : Type.getArgumentTypes(d.desc)) desc.append(t.getDescriptor());
                    for (Type t : instantiated.getArgumentTypes()) desc.append(t.getDescriptor());
                    desc.append(')').append(instantiated.getReturnType().getDescriptor());
                    String name = "mcc$datagen$abstract$" + added.size() + "$" + impl.getName();
                    MethodNode stub = defaultStub(name, desc.toString(), byName.keySet());
                    added.add(stub);
                    d.bsmArgs[1] = new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, n.name, name, stub.desc, (n.access & Opcodes.ACC_INTERFACE) != 0);
                    stats.lose(n.name, m.name + " (reference to removed " + impl.getOwner().substring(impl.getOwner().lastIndexOf('/') + 1) + "::" + impl.getName() + ")");
                    count++;
                    continue;
                }
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() == Opcodes.INVOKESTATIC || call.name.equals("<init>")) continue;
                if (!descriptorUsesDatagen(call.desc)) continue;
                if (!callsRemovedAbstract(call.owner, call.name + call.desc, byName, removedAbstract)) continue;
                org.objectweb.asm.tree.InsnList repl = new org.objectweb.asm.tree.InsnList();
                Type[] args = Type.getArgumentTypes(call.desc);
                for (int i = args.length - 1; i >= 0; i--) repl.add(new InsnNode(args[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
                repl.add(new InsnNode(Opcodes.POP));
                switch (Type.getReturnType(call.desc).getSort()) {
                    case Type.VOID -> { }
                    case Type.LONG -> repl.add(new InsnNode(Opcodes.LCONST_0));
                    case Type.FLOAT -> repl.add(new InsnNode(Opcodes.FCONST_0));
                    case Type.DOUBLE -> repl.add(new InsnNode(Opcodes.DCONST_0));
                    case Type.OBJECT, Type.ARRAY -> repl.add(new InsnNode(Opcodes.ACONST_NULL));
                    default -> repl.add(new InsnNode(Opcodes.ICONST_0));
                }
                m.instructions.insert(call, repl);
                m.instructions.remove(call);
                m.maxStack = Math.max(m.maxStack, 2);
                stats.lose(n.name, m.name + " (call to removed " + call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name + ")");
                count++;
            }
        }
        n.methods.addAll(added);
        return count;
    }

    /** Whether {@code owner.nameDesc} resolves to a removed abstract method: walks the jar's super classes and interfaces, a concrete declaration on the way wins. */
    private static boolean callsRemovedAbstract(String owner, String nameDesc, Map<String, ClassNode> byName, Set<String> removedAbstract) {
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        todo.add(owner);
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!seen.add(c)) continue;
            if (removedAbstract.contains(c + "." + nameDesc)) return true;
            ClassNode cn = byName.get(c);
            if (cn == null) continue;
            for (MethodNode mm : cn.methods) {
                if ((mm.name + mm.desc).equals(nameDesc)) return false; // still declared (concrete, or abstract and kept): the call links
            }
            if (cn.superName != null) todo.add(cn.superName);
            if (cn.interfaces != null) todo.addAll(cn.interfaces);
        }
        return false;
    }

    /** A private static synthetic method that returns the default value of its descriptor's return type. */
    private static MethodNode defaultStub(String name, String desc, Set<String> jar) {
        MethodNode stub = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        switch (Type.getReturnType(desc).getSort()) {
            case Type.VOID -> stub.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.LONG -> { stub.instructions.add(new InsnNode(Opcodes.LCONST_0)); stub.instructions.add(new InsnNode(Opcodes.LRETURN)); }
            case Type.FLOAT -> { stub.instructions.add(new InsnNode(Opcodes.FCONST_0)); stub.instructions.add(new InsnNode(Opcodes.FRETURN)); }
            case Type.DOUBLE -> { stub.instructions.add(new InsnNode(Opcodes.DCONST_0)); stub.instructions.add(new InsnNode(Opcodes.DRETURN)); }
            case Type.OBJECT, Type.ARRAY -> {
                if (!emptyArray(stub, jar)) stub.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
                stub.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
            default -> { stub.instructions.add(new InsnNode(Opcodes.ICONST_0)); stub.instructions.add(new InsnNode(Opcodes.IRETURN)); }
        }
        stub.maxStack = 2;
        stub.maxLocals = Type.getArgumentsAndReturnSizes(desc) >> 2;
        return stub;
    }

    private static void throwing(MethodNode m) {
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/UnsupportedOperationException"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new LdcInsnNode("data generation is not available in a running game"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "(Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(Opcodes.ATHROW));
        m.maxStack = 3;
    }

    /** The class and every super class and interface of it the jar shows (the types an instance of it has). */
    private static Set<String> selfTypes(ClassNode n, Map<String, ClassNode> byName) {
        Set<String> out = new HashSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(List.of(n.name));
        while (!todo.isEmpty()) {
            String c = todo.pop();
            if (c == null || !out.add(c)) continue;
            ClassNode cn = byName.get(c);
            if (cn == null) continue;
            todo.push(cn.superName);
            if (cn.interfaces != null) for (String i : cn.interfaces) todo.push(i);
        }
        out.add("java/lang/Object");
        return out;
    }

    /**
     * A method of a normal class that is only reachable from data generation returns the default value, or the receiver when it is a builder step that
     * returns its own builder: Registrate's {@code FluidBuilder.defaultLang()} only queues a language entry for data generation (it names
     * {@code RegistrateLangProvider}), and {@code FluidBuilder.create} chains {@code .defaultLang().defaultSource()...} at run time; a null there failed every
     * fluid of Ender IO, Create Enchantment Industry and Create Crafts & Additions.
     */
    /**
     * Empties a data generation method; answers why (the data generation type its signature or body uses, for the loss note), or null when the method
     * stays.
     */
    private static String emptyIfDatagen(ClassNode owner, MethodNode m, Map<String, ClassNode> byName, Set<String> datagenClasses, Stats stats) {
        Set<String> jar = byName.keySet();
        if (m.instructions == null || m.instructions.size() == 0 || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return null;
        if (m.name.equals("<init>") || m.name.equals("<clinit>")) return null;
        String cause = descriptorDatagenType(m.desc);
        // a run-time class is judged use by use: what 1.21.1 still does, or the layer translates, is no reason to take its code away
        if (cause == null && !datagenClasses.contains(owner.name) && !datagenPackage(owner.name)) {
            java.util.function.Predicate<AbstractInsnNode> plain = in -> datagenRef(in, jar, datagenClasses) != null && !COUNTERPART.get().test(in);
            java.util.function.Predicate<AbstractInsnNode> lacking = in -> plain.test(in) || lackingReference(in, jar, plain);
            boolean any = false;
            for (AbstractInsnNode in : m.instructions) any |= plain.test(in);
            if (!any) return null;
            if (!buildsRunTimeObject(m, jar, datagenClasses) && !nullGuardedDatagen(m) && !dropDatagenCalls(m, jar, datagenClasses)) {
                Set<String> dropped = DatagenStatements1201.drop(owner, m, lacking);
                if (dropped != null) {
                    stats.reframed.add(owner.name);
                    stats.lose(owner.name, m.name + " (only without: " + String.join(", ", dropped) + ")");
                    return null;
                }
            }
        }
        if (cause == null) {
            cause = usesDatagenOnly(m, jar, datagenClasses);
            if (cause != null && buildsRunTimeObject(m, jar, datagenClasses)) cause = null;
            if (cause != null && nullGuardedDatagen(m)) cause = null;
        }
        if (cause != null && !datagenClasses.contains(owner.name) && descriptorDatagenType(m.desc) == null && dropDatagenCalls(m, jar, datagenClasses)) return null;
        if (cause == null && datagenClasses.contains(owner.name)) cause = providerRecipeHelper(m);
        if (cause == null && datagenClasses.contains(owner.name)) cause = callsRemovedShellMember(owner, m, byName);
        if (cause == null) return null;
        cause = cause.substring(cause.lastIndexOf('/') + 1);
        m.signature = null;
        m.instructions.clear();
        m.tryCatchBlocks = new ArrayList<>();
        m.localVariables = null;
        m.visibleLocalVariableAnnotations = null;
        m.invisibleLocalVariableAnnotations = null;
        Type ret = Type.getReturnType(m.desc);
        switch (ret.getSort()) {
            case Type.VOID -> m.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.LONG -> {
                m.instructions.add(new InsnNode(Opcodes.LCONST_0));
                m.instructions.add(new InsnNode(Opcodes.LRETURN));
            }
            case Type.FLOAT -> {
                m.instructions.add(new InsnNode(Opcodes.FCONST_0));
                m.instructions.add(new InsnNode(Opcodes.FRETURN));
            }
            case Type.DOUBLE -> {
                m.instructions.add(new InsnNode(Opcodes.DCONST_0));
                m.instructions.add(new InsnNode(Opcodes.DRETURN));
            }
            case Type.OBJECT, Type.ARRAY -> {
                boolean self = (m.access & Opcodes.ACC_STATIC) == 0 && ret.getSort() == Type.OBJECT
                        && (isSelfOrSuper(owner, ret.getInternalName(), byName) || selfTypes(owner, byName).contains(ret.getInternalName()));
                if (self) m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
                else if (!emptyArray(m, jar)) m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
            default -> {
                m.instructions.add(new InsnNode(Opcodes.ICONST_0));
                m.instructions.add(new InsnNode(Opcodes.IRETURN));
            }
        }
        m.maxStack = 2;
        return cause;
    }

    /**
     * For an emptied method that answers an array: pushes a new array and answers true. Its length is the method's only argument when that is an int (an array
     * generator, {@code Sound[]::new} in a {@code toArray}), else none: a caller that reads or streams the array goes on with nothing in it, where null ended
     * it. False when it answers no array, or one of a class the game does not have.
     */
    private static boolean emptyArray(MethodNode m, Set<String> jar) {
        Type ret = Type.getReturnType(m.desc);
        if (ret.getSort() != Type.ARRAY) return false;
        Type element = ret.getElementType();
        if (element.getSort() == Type.OBJECT && !jar.contains(element.getInternalName()) && ofTheGame(element.getInternalName())
                && !hostHas(element.getInternalName())) return false;
        Type component = Type.getType(ret.getDescriptor().substring(1));
        Type[] args = Type.getArgumentTypes(m.desc);
        if (args.length == 1 && args[0].getSort() == Type.INT) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ILOAD, (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1));
        } else {
            m.instructions.add(new InsnNode(Opcodes.ICONST_0));
        }
        int primitive = switch (component.getSort()) {
            case Type.BOOLEAN -> Opcodes.T_BOOLEAN;
            case Type.CHAR -> Opcodes.T_CHAR;
            case Type.BYTE -> Opcodes.T_BYTE;
            case Type.SHORT -> Opcodes.T_SHORT;
            case Type.INT -> Opcodes.T_INT;
            case Type.FLOAT -> Opcodes.T_FLOAT;
            case Type.LONG -> Opcodes.T_LONG;
            case Type.DOUBLE -> Opcodes.T_DOUBLE;
            default -> 0;
        };
        m.instructions.add(primitive != 0 ? new org.objectweb.asm.tree.IntInsnNode(Opcodes.NEWARRAY, primitive)
                : new TypeInsnNode(Opcodes.ANEWARRAY, component.getInternalName()));
        return true;
    }

    private static boolean ofTheGame(String owner) {
        return owner.startsWith("net/minecraft/") || owner.startsWith("net/neoforged/");
    }

    /** Whether 1.21.1 has this class of the game, as far as the current {@code apply} knows. */
    private static boolean hostHas(String owner) {
        return COUNTERPART.get().test(new TypeInsnNode(Opcodes.CHECKCAST, owner));
    }

    /**
     * Whether all of a method works in the running game: every data generation type of its signature is a class of the game 1.21.1 still has (never one of
     * the jar's or a library's, and not the generator's event), and so is every use of one in its body.
     */
    private static boolean runsHere(MethodNode m, Set<String> jar, Set<String> datagenClasses) {
        Type[] args = Type.getArgumentTypes(m.desc);
        for (int i = 0; i <= args.length; i++) {
            Type t = i < args.length ? args[i] : Type.getReturnType(m.desc);
            if (t.getSort() == Type.ARRAY) t = t.getElementType();
            if (t.getSort() != Type.OBJECT) continue;
            if (t.getInternalName().equals("net/neoforged/neoforge/data/event/GatherDataEvent")) return false;
            if (datagenType(t) && (jar.contains(t.getInternalName()) || !hostHas(t.getInternalName()))) return false;
        }
        java.util.function.Predicate<AbstractInsnNode> plain = in -> datagenRef(in, jar, datagenClasses) != null && !COUNTERPART.get().test(in);
        for (AbstractInsnNode in : m.instructions) if (plain.test(in) || lackingReference(in, jar, plain)) return false;
        return true;
    }

    /** The member a method reference names, as the call of it. */
    private static MethodInsnNode referenced(org.objectweb.asm.Handle h) {
        int op = switch (h.getTag()) {
            case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
            case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
            case Opcodes.H_INVOKEVIRTUAL -> Opcodes.INVOKEVIRTUAL;
            default -> Opcodes.INVOKESPECIAL;
        };
        return new MethodInsnNode(op, h.getOwner(), h.getName(), h.getDesc(), h.isInterface());
    }

    /**
     * A method reference to a member that is gone. {@link SoftLink1201} still creates it and calling it throws, which in a method that is cut anyway may be the next
     * step ({@code stream.map(Gone::make)}) and would end the rest: its statement goes too. A static method or a constructor of the jar's own data generation class
     * is still there (the shell keeps it).
     */
    private static boolean lackingReference(AbstractInsnNode in, Set<String> jar, java.util.function.Predicate<AbstractInsnNode> plain) {
        if (!(in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d)) return false;
        for (Object arg : d.bsmArgs) {
            if (!(arg instanceof org.objectweb.asm.Handle h) || h.getTag() < Opcodes.H_INVOKEVIRTUAL) continue;
            if (jar.contains(h.getOwner()) && (h.getTag() == Opcodes.H_INVOKESTATIC || h.getTag() == Opcodes.H_NEWINVOKESPECIAL)) continue;
            if (plain.test(referenced(h))) return true;
        }
        return false;
    }

    // --- ATM8 client gaps
    /**
     * A method that tests a data generation value for null before using it ({@code if (EXISTING_HELPER != null) ... else server resources}) is run-time
     * code with an optional data generation branch: Immersive Engineering's multiblock template lookup reads the server's resources when no file helper
     * is set. Emptied, it answered null and every player's login failed (pack client run 37).
     */
    static boolean nullGuardedDatagen(MethodNode m) {
        for (AbstractInsnNode in : m.instructions) {
            if (!(in instanceof FieldInsnNode f) || (f.getOpcode() != Opcodes.GETSTATIC && f.getOpcode() != Opcodes.GETFIELD)) continue;
            if (!datagenType(Type.getType(f.desc))) continue;
            AbstractInsnNode next = f.getNext();
            while (next != null && next.getOpcode() < 0) next = next.getNext(); // labels, line numbers, frames
            if (next != null && (next.getOpcode() == Opcodes.IFNULL || next.getOpcode() == Opcodes.IFNONNULL)) return true;
        }
        return false;
    }
    // --- END ATM8 client gaps

    /**
     * A method that makes and returns an object of a run-time class of the jar (a factory, a builder's {@code build()}) is run-time code, even when it
     * also fills in data generation details on the way: Create Enchantment Industry's advancement builder sets the vanilla advancement builder's display
     * and returns the mod's own advancement holder, which its block entities read at run time (emptied, every holder was null and placing a block failed).
     */
    static boolean buildsRunTimeObject(MethodNode m, Set<String> jar, Set<String> datagenClasses) {
        Type ret = Type.getReturnType(m.desc);
        if (ret.getSort() != Type.OBJECT) return false;
        String type = ret.getInternalName();
        if (!jar.contains(type) || datagenClasses.contains(type)) return false;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(type)) return true;
        }
        return false;
    }

    /** Whether the class or one of its superclasses inside the jar is {@code type} (a builder step returning {@code this}). */
    private static boolean isSelfOrSuper(ClassNode owner, String type, Map<String, ClassNode> byName) {
        for (ClassNode c = owner; c != null; c = c.superName == null ? null : byName.get(c.superName)) {
            if (c.name.equals(type) || type.equals(c.superName)) return true;
        }
        return false;
    }

    /** A class of a package called datagen. */
    static boolean datagenPackage(String owner) {
        return owner.toLowerCase(java.util.Locale.ROOT).matches(".*/datagens?/.*");
    }

    private static boolean descriptorUsesDatagen(String desc) {
        return descriptorDatagenType(desc) != null;
    }

    /** The first data generation type of a method descriptor (GatherDataEvent is one by its package), or null. */
    static String descriptorDatagenType(String desc) {
        for (Type t : Type.getArgumentTypes(desc)) if (datagenType(t)) return element(t);
        Type r = Type.getReturnType(desc);
        return datagenType(r) ? element(r) : null;
    }

    private static String element(Type t) {
        return (t.getSort() == Type.ARRAY ? t.getElementType() : t).getInternalName();
    }

    /** The jar being processed and the classes judged datagen in it: a jar class in a descriptor counts by that verdict, not by its name (AE2's EntropyRecipeBuilder returns itself). */
    private record JarView(Set<String> jar, Set<String> datagen) {}

    private static final ThreadLocal<JarView> VIEW = new ThreadLocal<>();

    static boolean datagenType(Type t) {
        if (t.getSort() == Type.ARRAY) t = t.getElementType();
        if (t.getSort() != Type.OBJECT) return false;
        JarView v = VIEW.get();
        if (v != null && v.jar.contains(t.getInternalName())) return v.datagen.contains(t.getInternalName());
        return datagenElsewhere(t.getInternalName());
    }

    private static final java.util.regex.Pattern DATAGEN_ROLE = java.util.regex.Pattern.compile("(?i).*(Provider|Builder|Generator|Datagen|Recipe|Loot|Advancement|Language|Model|State|Output).*");

    /** The data generation class a method's body uses (the method uses no other code of note), or null. */
    private static String usesDatagenOnly(MethodNode m, Set<String> jar, Set<String> datagenClasses) {
        for (AbstractInsnNode in : m.instructions) {
            String owner = datagenRef(in, jar, datagenClasses);
            if (owner != null) return owner;
        }
        return null;
    }

    /** The data generation class one instruction uses, or null (see {@link #usesDatagenOnly}). */
    private static String datagenRef(AbstractInsnNode in, Set<String> jar, Set<String> datagenClasses) {
        if (in instanceof TypeInsnNode made && made.getOpcode() == Opcodes.NEW && LEGACY_RECIPE_RESULT.equals(made.desc)) return LEGACY_RECIPE_RESULT;
        // Runtime initialization may query this mode before doing optional datagen bookkeeping.
        if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC
                && DATAGEN_LOADER.equals(call.owner) && "isRunningDataGen".equals(call.name) && "()Z".equals(call.desc)) return null;
        if (in instanceof MethodInsnNode helper && runtimeJsonHelper(helper)) return null;
        if (runtimeStaticMember(in)) return null;
        String owner = null;
        if (in instanceof MethodInsnNode mi) owner = mi.owner;
        else if (in instanceof FieldInsnNode fi) owner = fi.owner;
        else if (in instanceof TypeInsnNode ti) owner = ti.desc;
        else if (in instanceof MultiANewArrayInsnNode) return null;
        // an array type names the array ("[Lm/datagen/types/Wood;": a cast, ANEWARRAY, or the owner of the clone() an enum's values() calls on its $VALUES): the
        // class is its element, judged as the class (read by its package name, it emptied every datagen-package enum's values() to null)
        if (owner != null && owner.startsWith("[")) {
            Type el = Type.getType(owner).getElementType();
            if (el.getSort() != Type.OBJECT) return null;
            owner = el.getInternalName();
        }
        // a static member of the jar's own class in a package called datagen is a plain utility the shell keeps (a mod's tag-key factory used at run time)
        // a static constant of a provider class of the jar (Ars Nouveau BlockTagProvider.FLOURISHING_LOGS): the shell keeps its static fields
        if (in instanceof FieldInsnNode sf && sf.getOpcode() == Opcodes.GETSTATIC && jar.contains(sf.owner) && !datagenType(Type.getType(sf.desc))) return null;
        // so is a constant of another mod's class in a datagen package (Mantle's MantleTags.Blocks, its tag keys: a smeltery channel's use() reads one; the
        // other jar's shell keeps its static fields too); vanilla and NeoForge classes are judged by their own lists
        if (in instanceof FieldInsnNode cf && cf.getOpcode() == Opcodes.GETSTATIC && !cf.owner.startsWith("net/minecraft/") && !cf.owner.startsWith("net/neoforged/")
                && !cf.owner.startsWith("com/mojang/") && !datagenType(Type.getType(cf.desc))) return null;
        if (owner != null && jar.contains(owner) && !datagenRole(owner) && (in.getOpcode() == Opcodes.INVOKESTATIC || in.getOpcode() == Opcodes.GETSTATIC)) return null;
        // a static helper of the jar's own provider class whose signature names no data generation type: the shell keeps its static methods, so a
        // run-time caller still reaches it (Registrate's creative tab supplier names the tab with RegistrateLangProvider.toEnglishName; emptied, the
        // supplier returned null and the tab's registration failed)
        if (in instanceof MethodInsnNode sm && sm.getOpcode() == Opcodes.INVOKESTATIC && jar.contains(sm.owner) && !descriptorUsesDatagen(sm.desc)) return null;
        // a class of the jar is judged by the verdict on the class (not by its name): AE2's EntropyRecipeBuilder is also what its recipe serializer reads JSON with
        if (owner != null && jar.contains(owner)) {
            if (datagenClasses.contains(owner)) return owner;
            return null;
        }
        if (owner != null && datagenElsewhere(owner)) return owner;
        return null;
    }

    /**
     * A void method that does run-time work and, on the way, hands something to the jar's data generation code in a statement of its own (a void static call
     * of a data generation class: a sprite transformer's {@code init()} registers its JSON deserializer, then registers a texture callback with the mod's
     * texture generator). Emptied as a whole, the deserializer was never registered and the material textures that use it failed to load. Only those
     * calls go (their arguments are popped); everything else in the method names no data generation class, so it links and runs as written. Answers
     * whether the method was kept so.
     */
    static boolean dropDatagenCalls(MethodNode m, Set<String> jar, Set<String> datagenClasses) {
        if (Type.getReturnType(m.desc).getSort() != Type.VOID) return false;
        List<MethodInsnNode> drop = new ArrayList<>();
        boolean runtimeCall = false;
        for (AbstractInsnNode in : m.instructions) {
            String owner = datagenRef(in, jar, datagenClasses);
            if (owner == null) {
                if (in instanceof MethodInsnNode call && !call.name.equals("<init>")) runtimeCall = true;
                continue;
            }
            if (!(in instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !datagenClasses.contains(call.owner)
                    || Type.getReturnType(call.desc).getSort() != Type.VOID) return false;
            drop.add(call);
        }
        if (drop.isEmpty() || !runtimeCall) return false;
        for (MethodInsnNode call : drop) {
            Type[] args = Type.getArgumentTypes(call.desc);
            for (int i = args.length - 1; i >= 0; i--) m.instructions.insertBefore(call, new InsnNode(args[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            m.instructions.remove(call);
        }
        return true;
    }

    /**
     * What constructs the jar's classes (a subclass's super call included), as {@code class.method(desc)} per constructed class. Taken before any data
     * generator is made a shell: a shell drops the constructions its own code made, and what it built would look reached by nothing.
     */
    static Map<String, Set<String>> constructions(List<ClassNode> nodes) {
        Set<String> own = new HashSet<>();
        for (ClassNode node : nodes) own.add(node.name);
        Map<String, Set<String>> out = new java.util.HashMap<>();
        for (ClassNode node : nodes) {
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode call && call.name.equals("<init>") && !call.owner.equals(node.name) && own.contains(call.owner)) {
                        out.computeIfAbsent(call.owner, k -> new java.util.TreeSet<>()).add(node.name + "." + m.name + m.desc);
                    }
                }
            }
        }
        return out;
    }

    /**
     * Where the jar reaches a method a shell or an emptied body lost, as {@code class.method(desc)}: the offline report counts the loss as data
     * generation when every such place is. A constructor is reached by what calls it; an instance method by what calls it and by what constructs its
     * class (a call through a supertype needs an instance); a static method by its calls. Empty when the jar does not show how it is reached (an object
     * made by reflection, a method only the game calls): the loss stays counted. Not read by the translation.
     */
    static Set<String> reachSites(Iterable<ClassNode> nodes, String owner, String name, String desc, boolean isStatic) {
        Set<String> made = new java.util.TreeSet<>(), called = new java.util.TreeSet<>();
        for (ClassNode node : nodes) {
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode in : m.instructions) {
                    List<org.objectweb.asm.Handle> handles = new ArrayList<>();
                    if (in instanceof MethodInsnNode call) handles.add(new org.objectweb.asm.Handle(0, call.owner, call.name, call.desc, false));
                    else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                        for (Object arg : indy.bsmArgs) if (arg instanceof org.objectweb.asm.Handle h) handles.add(h);
                    }
                    for (org.objectweb.asm.Handle h : handles) {
                        if (!h.getOwner().equals(owner) || node.name.equals(owner) && h.getName().equals(m.name) && h.getDesc().equals(m.desc)) continue;
                        String site = node.name + "." + m.name + m.desc;
                        if (h.getName().equals("<init>")) made.add(site);
                        if (h.getName().equals(name) && (desc == null || h.getDesc().equals(desc))) called.add(site);
                    }
                }
            }
        }
        if (name.equals("<init>")) return made;
        if (isStatic) return called;
        if (made.isEmpty()) return Set.of();
        called.addAll(made);
        return called;
    }
}
