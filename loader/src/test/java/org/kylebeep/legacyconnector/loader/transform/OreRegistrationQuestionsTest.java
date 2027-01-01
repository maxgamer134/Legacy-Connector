package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import orefixture.cpw.mods.fml.common.registry.GameRegistry;
import orefixture.net.minecraft.block.Block;
import orefixture.net.minecraft.item.Item;
import orefixture.net.minecraft.item.ItemStack;
import orefixture.net.minecraft.item.crafting.IRecipe;
import orefixture.net.minecraftforge.oredict.OreDictionary;
import orefixture.net.minecraftforge.registries.IForgeRegistry;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** A question for an ore name that decides what a mod registers goes to the answer without modern mods' items; a recipe's does not. */
class OreRegistrationQuestionsTest {
    private static OreRegistrationQuestions.Result result;

    /** What each question of the classes asks now, in their order. */
    private static List<String> asked(boolean numbered, Class<?>... mod) {
        return asked(numbered, OreRegistrationQuestions.MOST_WORK, mod);
    }

    private static List<String> asked(boolean numbered, long most, Class<?>... mod) {
        Map<String, ClassNode> nodes = new HashMap<>();
        List<ClassNode> order = new ArrayList<>();
        for (Class<?> c : mod) {
            ClassNode n = new ClassNode();
            try (var in = c.getResourceAsStream(c.getName().substring(c.getName().lastIndexOf('.') + 1) + ".class")) {
                new ClassReader(in).accept(n, 0);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            nodes.put(n.name, n);
            order.add(n);
        }
        result = OreRegistrationQuestions.apply(order, "orefixture/", numbered, (a, b) -> {
            try {
                ClassLoader l = OreRegistrationQuestionsTest.class.getClassLoader();
                return Class.forName(b.replace('/', '.'), false, l).isAssignableFrom(Class.forName(a.replace('/', '.'), false, l));
            } catch (ClassNotFoundException e) {
                return false;
            }
        }, most);
        List<String> out = new ArrayList<>();
        for (ClassNode n : order) for (var m : n.methods) for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode call && call.owner.endsWith("/OreDictionary")) out.add(call.name);
        }
        return out;
    }

    private static final String OLD = "mcc$old$getOres", FULL = "getOres";

    static class OwnNugget extends Item {
        OwnNugget(String name) {
            GameRegistry.registerItem(this, name);
        }
    }

    /** Another mod's nugget, else one of its own, whose constructor registers it. */
    static class Nuggets {
        static final Map<String, Item> ITEMS = new HashMap<>();

        static void nugget(String metal) {
            List<ItemStack> there = OreDictionary.getOres("nugget" + metal);
            if (!there.isEmpty()) ITEMS.put(metal, null);
            else ITEMS.put(metal, new OwnNugget(metal));
        }
    }

    @Test
    void anItemThatRegistersItself() {
        assertEquals(List.of(OLD), asked(false, Nuggets.class, OwnNugget.class));
    }

    static class Requests {
        static Block request(String name) {
            if (OreDictionary.getOres(name).size() <= 0) return require(name);
            return null;
        }

        static Block require(String name) {
            Block b = new Block();
            GameRegistry.registerBlock(b, name);
            return b;
        }
    }

    @Test
    void aMethodThatRegistersIsCalled() {
        assertEquals(List.of(OLD), asked(false, Requests.class));
    }

    static class Loop {
        static void all(Map<String, Item> items) {
            for (var e : items.entrySet()) {
                if (OreDictionary.doesOreNameExist(e.getKey())) continue;
                GameRegistry.registerItem(e.getValue(), e.getKey());
            }
        }
    }

    @Test
    void aLoopThatLeavesSomeOut() {
        assertEquals(List.of("mcc$old$doesOreNameExist"), asked(false, Loop.class));
    }

    static class Flag {
        static boolean copper;

        static void before() {
            copper = OreDictionary.getOres("ingotCopper").isEmpty();
        }

        static void later() {
            if (copper) GameRegistry.registerItem(new Item(), "copper");
        }
    }

    static class SetFlag {
        boolean own;

        void before() {
            if (!OreDictionary.getOres("ingotCopper").isEmpty()) return;
            own = true;
        }

        void later() {
            if (own) GameRegistry.registerItem(new Item(), "copper");
        }
    }

    @Test
    void theAnswerIsKeptInAField() {
        assertEquals(List.of(OLD), asked(false, Flag.class));
        assertEquals(List.of(OLD), asked(false, SetFlag.class));
    }

    static class Helper {
        static boolean has(String name) {
            return !OreDictionary.getOres(name).isEmpty();
        }
    }

    static class AsksHelper {
        static void load() {
            boolean none = false;
            if (!Helper.has("oreTin")) none = true;
            register(none);
        }

        static void register(boolean none) {
            if (none) GameRegistry.registerBlock(new Block(), "tin");
        }
    }

    @Test
    void theAnswerIsReturnedAndPassedOn() {
        assertEquals(List.of(OLD), asked(false, Helper.class, AsksHelper.class));
    }

    /** The metals with an ore and an ingot, then a dust for each. */
    static class Metals {
        static final List<String> METALS = new ArrayList<>();

        static void find() {
            for (String name : OreDictionary.getOreNames()) {
                if (name.startsWith("ore") && !OreDictionary.getOres("ingot" + name.substring(3)).isEmpty()) METALS.add(name.substring(3));
            }
        }

        static void items() {
            for (String metal : METALS) GameRegistry.registerItem(new Item(), "dust" + metal);
        }
    }

    @Test
    void aListOfWhatWasFound() {
        assertEquals(List.of("mcc$old$getOreNames", OLD), asked(false, Metals.class));
    }

    static class Later {
        static Runnable load() {
            List<ItemStack> there = OreDictionary.getOres("oreTin");
            return () -> {
                if (there.isEmpty()) GameRegistry.registerBlock(new Block(), "tin");
            };
        }
    }

    @Test
    void aLambda() {
        assertEquals(List.of(OLD), asked(false, Later.class));
    }

    static class Register {
        static void items(IForgeRegistry<Item> registry) {
            if (OreDictionary.getOres("gemRuby").isEmpty()) registry.register(new Item());
        }

        static void recipes(IForgeRegistry<IRecipe> registry) {
            if (!OreDictionary.getOres("gemRuby").isEmpty()) registry.register(new Recipe(null));
        }
    }

    record Recipe(Object input) implements IRecipe {}

    @Test
    void aRegistryOfItemsAndOneOfRecipes() {
        assertEquals(List.of(OLD, FULL), asked(false, Register.class, Recipe.class));
        assertEquals(1, result.registrations());
    }

    static class Recipes {
        static final Item ALWAYS = new Item();
        static boolean integrated;
        boolean done;

        static void recipes() {
            if (!OreDictionary.getOres("ingotCopper").isEmpty()) GameRegistry.addRecipe(new Recipe("ingotCopper"));
            for (ItemStack s : OreDictionary.getOres("ingotTin")) GameRegistry.addRecipe(new Recipe(s));
            GameRegistry.addRecipe(new Recipe(OreDictionary.getOres("ingotLead")));
            GameRegistry.registerItem(ALWAYS, "always");
        }

        void integrate() {
            if (done || OreDictionary.getOres("ingotSteel").isEmpty()) return;
            done = true;
            integrated = true;
            GameRegistry.addRecipe(new Recipe("ingotSteel"));
        }

        static void unrelated() {
            GameRegistry.registerBlock(new Block(), "always");
        }
    }

    @Test
    void recipesKeepTheFullAnswer() {
        assertEquals(List.of(FULL, FULL, FULL, FULL), asked(false, Recipes.class, Recipe.class));
        assertEquals(List.of(), result.places());
    }

    static class Numbered {
        static Item own;

        static void load() {
            if (OreDictionary.getOres("ingotTin").isEmpty()) own = new Item(5000);
        }
    }

    @Test
    void aNumberedItemIsRegisteredByMakingIt() {
        assertEquals(List.of(OLD), asked(true, Numbered.class));
        assertEquals(List.of(FULL), asked(false, Numbered.class));
    }

    /** Names put into a list that was given, and into one another method hands out. */
    static class Lists {
        private static final List<String> OWN = new ArrayList<>();

        static void into(List<String> names) {
            if (OreDictionary.getOres("ingotTin").isEmpty()) names.add("tin");
        }

        static List<String> own() {
            return OWN;
        }

        static void more() {
            if (OreDictionary.getOres("ingotLead").isEmpty()) own().add("lead");
        }

        static void load() {
            List<String> names = new ArrayList<>();
            into(names);
            for (String name : names) GameRegistry.registerItem(new Item(), name);
            for (String name : own()) GameRegistry.registerItem(new Item(), name);
        }
    }

    @Test
    void aListThatIsGivenOrHandedOut() {
        assertEquals(List.of(OLD, OLD), asked(false, Lists.class));
    }

    /** One helper, asked for a recipe and for an item: only the second question decides what is registered. */
    static class Shared {
        static boolean none(List<ItemStack> there) {
            return there == null || there.isEmpty();
        }

        static void load() {
            if (!none(OreDictionary.getOres("ingotCopper"))) GameRegistry.addRecipe(new Recipe("ingotCopper"));
            if (none(OreDictionary.getOres("ingotTin"))) GameRegistry.registerItem(new Item(), "tin");
        }
    }

    @Test
    void aHelperGivesEachItsOwnAnswer() {
        assertEquals(List.of(FULL, OLD), asked(false, Shared.class, Recipe.class));
    }

    /** What an answer puts into a list nothing is registered from, or does in a method that never ends, is no registration. */
    static class Elsewhere {
        static void into(List<String> names) {
            if (OreDictionary.getOres("ingotTin").isEmpty()) names.add("tin");
        }

        static void work(java.util.concurrent.BlockingQueue<String> names) throws InterruptedException {
            while (true) {
                if (OreDictionary.doesOreNameExist(names.take())) Thread.sleep(1);
            }
        }
    }

    @Test
    void whatRegistersNothingKeepsTheFullAnswer() {
        assertEquals(List.of(FULL, "doesOreNameExist"), asked(false, Elsewhere.class));
    }

    static class Endless {
        static void work(java.util.concurrent.BlockingQueue<String> names) throws InterruptedException {
            while (true) {
                String name = names.take();
                if (!OreDictionary.doesOreNameExist(name)) GameRegistry.registerItem(new Item(), name);
            }
        }
    }

    @Test
    void aMethodWithoutAnEndThatRegisters() {
        assertEquals(List.of("mcc$old$doesOreNameExist"), asked(false, Endless.class));
    }

    /** The answer decides that a helper is called, and the helper notes what to register. */
    static class Noted {
        static final List<String> OWN = new ArrayList<>();
        static boolean copper;

        static void find() {
            if (OreDictionary.getOres("ingotCopper").isEmpty()) needCopper();
            if (OreDictionary.getOres("ingotTin").isEmpty()) need("tin");
        }

        static void needCopper() {
            copper = true;
        }

        static void need(String name) {
            OWN.add(name);
        }

        static void items() {
            if (copper) GameRegistry.registerItem(new Item(), "copper");
            for (String name : OWN) GameRegistry.registerItem(new Item(), name);
        }
    }

    @Test
    void aHelperNotesTheAnswer() {
        assertEquals(List.of(OLD, OLD), asked(false, Noted.class));
    }

    /** A machine asks about its input while the game runs; what it calls then looks up, and remembers, whether a mod is there. */
    static class Machine {
        static Boolean loaded;

        static boolean loaded() {
            if (loaded == null) loaded = Machine.class.getResource("other") != null;
            return loaded;
        }

        static void tick(ItemStack input) {
            if (!OreDictionary.getOres("oreTin").isEmpty()) smelt(input);
        }

        static void smelt(ItemStack input) {
            size(input);
        }

        static int size(ItemStack input) {
            return loaded() ? 64 : 1;
        }

        static void items() {
            if (loaded()) GameRegistry.registerItem(new Item(), "always");
        }
    }

    @Test
    void whoCalledItWhileTheGameRanDecidesNothing() {
        assertEquals(List.of(FULL), asked(false, Machine.class));
    }

    record Shaped(Object input) implements IRecipe {}

    static class OneOfTwoRecipes {
        static void add(IForgeRegistry<IRecipe> registry, boolean shaped) {
            if (OreDictionary.getOres("ingotTin").isEmpty()) return;
            var recipe = shaped ? new Shaped("ingotTin") : new Recipe("ingotTin");
            registry.register(recipe);
        }
    }

    @Test
    void oneOfTwoKindsOfRecipe() {
        assertEquals(List.of(FULL), asked(false, OneOfTwoRecipes.class, Recipe.class, Shaped.class));
    }

    /** A dust of the mod's own stands in the dictionary only when there is no other: the next mod brings its own when this one leaves it out. */
    static class Materials {
        static final ItemStack DUST = new ItemStack();

        static void unique() {
            ItemStack other = null;
            for (ItemStack s : OreDictionary.getOres("dustIron")) other = s;
            if (other == null) OreDictionary.registerOre("dustIron", DUST);
        }

        static void secondName() {
            for (ItemStack s : OreDictionary.getOres("ingotAluminum")) OreDictionary.registerOre("ingotAluminium", s);
        }
    }

    @Test
    void aNameForAThingOfItsOwnButNotASecondNameForAnothers() {
        assertEquals(List.of(OLD, "registerOre", FULL, "registerOre"), asked(false, Materials.class));
    }

    /** A helper that tells whether a name is there serves the recipes too: an ore name that hangs on it does not take the full answer from them. */
    static class NameIsThere {
        static final ItemStack DUST = new ItemStack();

        static boolean there(String name) {
            return !OreDictionary.getOres(name).isEmpty();
        }

        static void names() {
            if (!there("dustIron")) OreDictionary.registerOre("dustIron", DUST);
        }

        static void recipes() {
            if (there("dustOsmium")) GameRegistry.addRecipe(new Recipe("dustOsmium"));
        }
    }

    @Test
    void aHelperOfTheRecipesKeepsTheFullAnswer() {
        assertEquals(List.of(FULL, "registerOre"), asked(false, NameIsThere.class, Recipe.class));
    }

    /** A jar too large to be followed to the end: every question keeps the answer of old, a recipe's too, and is counted. */
    @Test
    void givingUpIsTheSafeSide() {
        assertEquals(List.of(OLD, OLD, OLD, OLD), asked(false, 20, Recipes.class, Recipe.class));
        assertEquals(4, result.unsure());
        assertEquals(0, result.registrations());
    }
}
