package legacyconnector.v1_7_10.codechicken.nei.recipe;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.OffsetPositioner;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler.RecipeTransferRectHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.NeiViewer;
import testmod1710.RecipeHandler1710;

/** The arrow of a machine GUI opens the recipes its handler put on it. */
class TransferAreasTest {
    private static final List<String> OPENED = new ArrayList<>();

    /** A viewer that only writes down what it is asked to open. */
    private static final class Viewer implements NeiViewer {
        @Override
        public String searchText() {
            return "";
        }

        @Override
        public void searchText(String text) {
        }

        @Override
        public boolean searchFocused() {
            return false;
        }

        @Override
        public boolean overList(int x, int y) {
            return false;
        }

        @Override
        public boolean open(List<TemplateRecipeHandler> handlers, String vanilla, boolean probe) {
            OPENED.add(handlers.size() + ":" + vanilla + (probe ? ":probe" : ""));
            return true;
        }

        @Override
        public void refreshHidden() {
        }
    }

    @BeforeAll
    static void boot(@TempDir Path gameDir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
        NeiBridge.registerCraftingHandler(new RecipeHandler1710());
    }

    @AfterAll
    static void forgetTheHandler() throws ReflectiveOperationException {
        var handlers = NeiBridge.class.getDeclaredField("CRAFTING");
        handlers.setAccessible(true);
        ((java.util.Map<?, ?>) handlers.get(null)).values().removeIf(h -> h instanceof RecipeHandler1710);
    }

    @AfterEach
    void close() {
        NeiBridge.viewer = null;
        OPENED.clear();
    }

    private static boolean click(int x, int y, boolean usage) {
        return TemplateRecipeHandler.mcc$open(RecipeTransferRectHandler.mcc$areas(RecipeHandler1710.Gui.class), new Point(x, y), usage);
    }

    @Test
    void theAreaOnTheMachinesGuiOpensTheHandlersRecipes() {
        NeiBridge.viewer = new Viewer();
        assertTrue(click(10, 20, false));
        assertFalse(click(9, 20, false), "left of the area");
        assertFalse(click(10, 38, false), "below the area");
        assertFalse(click(10, 20, true), "the handler has no uses for the id");
        assertEquals(List.of("1:null"), OPENED);
    }

    @Test
    void anotherHandlerOfTheSameKindAddsNoSecondArea() {
        new RecipeHandler1710();
        assertEquals(1, RecipeTransferRectHandler.mcc$areas(RecipeHandler1710.Gui.class).size());
        RecipeTransferRectHandler.registerRectsToGuis(null, List.of());
        assertEquals(0, RecipeTransferRectHandler.mcc$areas(GuiContainer.class).size());
    }

    @Test
    void theGamesOwnKindsOpenTheGamesOwnCategories() {
        NeiBridge.viewer = new Viewer();
        assertTrue(NeiBridge.openLookup(false, "smelting", new Object[0]));
        assertTrue(NeiBridge.openLookup(true, "fuel", new Object[0]));
        assertFalse(NeiBridge.openLookup(false, "item", new Object[0]), "an item lookup without an item");
        assertFalse(NeiBridge.openLookup(false, "nobody.knows", new Object[0]));
        assertTrue(NeiBridge.probing(() -> NeiBridge.openLookup(false, "testmod.press", new Object[0])));
        assertEquals(List.of("0:smelting", "0:smelting", "1:null:probe"), OPENED);
    }

    @Test
    void theFirstOverlayOfAGuiSaysWhereItsRecipeAreaIs() {
        class Bench extends RecipeHandler1710.Gui {
        }
        RecipeInfo.registerGuiOverlay(Bench.class, "testmod.press", new OffsetPositioner(-20, 8));
        RecipeInfo.registerGuiOverlay(Bench.class, "testmod.other", new OffsetPositioner(1, 1));
        assertArrayEquals(new int[] {-20, 8}, RecipeInfo.getGuiOffset(new Bench()));
        assertArrayEquals(new int[] {5, 11}, RecipeInfo.getGuiOffset(null));
    }

    /** A machine GUI that writes down when its own click code runs. */
    private static final class Machine extends RecipeHandler1710.Gui {
        int own;

        @Override
        public void mouseClicked(int x, int y, int button) {
            own++;
            if (button == 2) return;
            super.mouseClicked(x, y, button);
        }

        void click(int x, int y, int button) {
            mouseClicked(x, y, button);
        }
    }

    @Test
    void theGuisOwnCodeSeesTheClickBeforeTheArea() {
        RecipeTransferRectHandler.registerRectsToGuis(List.of(Machine.class), new RecipeHandler1710().transferRects);
        NeiBridge.viewer = new Viewer();
        Machine gui = new Machine();
        gui.click(2, 2, 0);
        assertFalse(gui.mcc$takeAreaClick(), "beside the area");
        gui.click(16, 32, 2);
        assertFalse(gui.mcc$takeAreaClick(), "the GUI kept it");
        gui.click(16, 32, 0);
        assertEquals(3, gui.own);
        assertTrue(gui.mcc$takeAreaClick(), "10,20 in the recipe area, which starts at 5,11 of the GUI");
        assertFalse(gui.mcc$takeAreaClick(), "asked once per click");
        assertEquals(List.of("1:null"), OPENED);
    }

    @Test
    void withoutAViewerNothingOpens() {
        assertFalse(click(10, 20, false));
    }
}
