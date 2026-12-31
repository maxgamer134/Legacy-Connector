package legacyconnector.v1_12_2.net.minecraft.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.util.SearchTree;
import legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's tutorial over the game's own, and the keys of the client's search trees. */
class TutorialAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Heard extends net.minecraft.client.tutorial.Tutorial {
        List<String> calls;

        private Heard() {
            super(null, null);
        }

        @Override
        public void onOpenInventory() {
            calls.add("inventory");
        }

        @Override
        public void start() {
            calls.add("start");
        }

        @Override
        public void stop() {
            calls.add("stop");
        }

        @Override
        public void setStep(net.minecraft.client.tutorial.TutorialSteps step) {
            calls.add(step.getName());
        }
    }

    private static final class ModStep implements ITutorialStep {
        int stopped, opened;

        @Override
        public void onStop() {
            stopped++;
        }

        @Override
        public void openInventory() {
            opened++;
        }
    }

    private static Heard heard(RunningGame game) throws ReflectiveOperationException {
        var modern = Allocated.of(Heard.class);
        modern.calls = new ArrayList<>();
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "tutorial", modern);
        return modern;
    }

    private static java.lang.reflect.Field step() throws ReflectiveOperationException {
        var f = Tutorial.class.getDeclaredField("tutorialStep");
        f.setAccessible(true);
        return f;
    }

    @Test
    void theTutorialKeepsItsClient() throws Exception {
        var client = Allocated.of(Minecraft.class);
        assertSame(client, new Tutorial(client).getMinecraft());
    }

    /** 1.12.2 tells the step in place, if any. */
    @Test
    void theStepHearsTheInventoryOpen() throws Exception {
        var tutorial = new Tutorial(null);
        tutorial.openInventory();
        var mod = new ModStep();
        step().set(tutorial, mod);
        tutorial.openInventory();
        assertEquals(1, mod.opened);
    }

    /** 1.12.2 stops the step in place and makes the one the option names. */
    @Test
    void reloadStartsTheOptionsStep() throws Exception {
        try (var game = new RunningGame()) {
            var modern = heard(game);
            game.minecraft.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.PUNCH_TREE;
            var tutorial = new Tutorial(null);
            var mod = new ModStep();
            step().set(tutorial, mod);
            tutorial.reload();
            assertEquals(1, mod.stopped);
            assertEquals("punch_tree", assertInstanceOf(Tutorial.VanillaStep.class, step().get(tutorial)).mcc$name());
            assertEquals("start", modern.calls.get(modern.calls.size() - 1));
        }
    }

    /** 1.12.2 saves the step in the options; a step in place is stopped and replaced, none stays none. */
    @Test
    void setStepReplacesTheStepInPlace() throws Exception {
        try (var game = new RunningGame()) {
            var modern = heard(game);
            var tutorial = new Tutorial(null);
            tutorial.setStep(TutorialSteps.CRAFT_PLANKS);
            assertNull(step().get(tutorial));
            assertEquals(List.of("craft_planks"), modern.calls);
            var mod = new ModStep();
            step().set(tutorial, mod);
            tutorial.setStep(TutorialSteps.FIND_TREE);
            assertEquals(1, mod.stopped);
            assertEquals("find_tree", assertInstanceOf(Tutorial.VanillaStep.class, step().get(tutorial)).mcc$name());
        }
    }

    /** 1.12.2 stops the step once and drops it. */
    @Test
    void stopDropsTheStep() throws Exception {
        try (var game = new RunningGame()) {
            var modern = heard(game);
            var tutorial = new Tutorial(null);
            var mod = new ModStep();
            step().set(tutorial, mod);
            tutorial.stop();
            tutorial.stop();
            assertEquals(1, mod.stopped);
            assertNull(step().get(tutorial));
            assertEquals("stop", modern.calls.get(0));
        }
    }

    /** 1.12.2's two keys are two objects, each with its own tree. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void itemsAndRecipesAreTwoTrees() {
        assertNotSame(SearchTreeManager.ITEMS, SearchTreeManager.RECIPES);
        var manager = new SearchTreeManager();
        SearchTreeManager.Key<Object> itemsKey = (SearchTreeManager.Key) SearchTreeManager.ITEMS;
        SearchTreeManager.Key<Object> recipesKey = (SearchTreeManager.Key) SearchTreeManager.RECIPES;
        var items = new SearchTree<Object>();
        var recipes = new SearchTree<Object>();
        manager.register(itemsKey, items);
        manager.register(recipesKey, recipes);
        assertSame(items, manager.get(itemsKey));
        assertSame(recipes, manager.get(recipesKey));
    }
}
