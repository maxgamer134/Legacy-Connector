package legacyconnector.v1_7_10.codechicken.nei;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import legacyconnector.v1_7_10.codechicken.nei.api.API;
import legacyconnector.v1_7_10.codechicken.nei.api.ItemFilter;
import legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.NeiViewer;

/**
 * NEI's search field. The one of {@link LayoutManager} stands for the recipe viewer's: its text is the viewer's search text, setting it searches
 * there, and it counts as focused while the player types in the viewer's field.
 */
public class SearchField extends TextField implements ItemFilter.ItemFilterProvider {
    /**
     * What mods add to the search. {@link #getFilter} asks them as NEI did; the recipe viewer filters its list by its own rules and never asks,
     * so a mod's provider has no effect on the viewer's list (JEI and EMI have no place for a filter by item).
     */
    public static List<ISearchProvider> searchProviders = new LinkedList<>();

    public interface ISearchProvider {
        /** A primary provider's filter replaces those of the others. */
        boolean isPrimary();

        /** The filter for the lower-case text, null when the provider has nothing to say about it. */
        ItemFilter getFilter(String searchText);
    }

    private static class DefaultSearchProvider implements ISearchProvider {
        @Override
        public boolean isPrimary() {
            return false;
        }

        @Override
        public ItemFilter getFilter(String searchText) {
            Pattern pattern = getPattern(searchText);
            return pattern == null ? null : item -> pattern.matcher(GuiContainerManager.concatenatedDisplayName(item, true).toLowerCase(Locale.ROOT)).find();
        }
    }

    /** The providers mods of the later NEI add, asked by {@link #getFilter(String)}. */
    public static final SearchTokenParser searchParser = new SearchTokenParser();

    /** A provider made of a function from the pattern of a word to a filter. */
    public static class SearchParserProvider implements SearchTokenParser.ISearchParserProvider {
        protected final String name;
        protected final char prefix;
        protected final EnumChatFormatting highlightedColor;
        protected final java.util.function.Function<Pattern, ItemFilter> createFilter;

        public SearchParserProvider(char prefix, String name, EnumChatFormatting highlightedColor, java.util.function.Function<Pattern, ItemFilter> createFilter) {
            this.prefix = prefix;
            this.name = name;
            this.highlightedColor = highlightedColor;
            this.createFilter = createFilter;
        }

        @Override
        public ItemFilter getFilter(String searchText) {
            Pattern pattern = getPattern(searchText);
            return pattern == null ? new ItemList.NothingItemFilter() : createFilter(pattern);
        }

        protected ItemFilter createFilter(Pattern pattern) {
            ItemFilter filter = createFilter.apply(pattern);
            return filter == null ? new ItemList.NothingItemFilter() : filter;
        }

        @Override
        public char getPrefix() {
            return prefix;
        }

        @Override
        public EnumChatFormatting getHighlightedColor() {
            return highlightedColor;
        }

        @Override
        public String getName() {
            return name;
        }
    }

    /** The filter of a search text by the rules of the later NEI. */
    public static ItemFilter getFilter(String text) {
        return searchParser.getFilter(text);
    }

    /** NEI dims slots that do not match after a double click on its field; the viewer's field has no such switch. */
    public static boolean searchInventories() {
        return false;
    }

    public SearchField(String ident) {
        super(ident);
        API.addSearchProvider(new DefaultSearchProvider());
    }

    private NeiViewer viewer() {
        return this == LayoutManager.searchField ? NeiBridge.viewer : null;
    }

    @Override
    public String text() {
        NeiViewer viewer = viewer();
        String shown = viewer == null ? null : viewer.searchText();
        return shown == null ? super.text() : shown;
    }

    @Override
    public void onTextChange(String oldText) {
        NEIClientConfig.setSearchExpression(mcc$ownText());
        NeiViewer viewer = viewer();
        if (viewer != null) viewer.searchText(mcc$ownText());
    }

    /** While the player types in the viewer's own field the viewer takes the keys: the key counts as handled and is not typed a second time. */
    @Override
    public boolean handleKeyPress(int keyID, char keyChar) {
        NeiViewer viewer = viewer();
        if (viewer != null && viewer.searchFocused()) return true;
        return super.handleKeyPress(keyID, keyChar);
    }

    @Override
    public void lastKeyTyped(int keyID, char keyChar) {
        if (keyID != 0 && keyID == NEIClientConfig.getKeyBinding("gui.search")) setFocus(true);
    }

    @Override
    public String filterText(String s) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(s);
    }

    /** The name of what the stack holds or is, written so that a search for it finds just that. */
    public static String getEscapedSearchText(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        var fluid = legacyconnector.v1_7_10.codechicken.nei.recipe.StackInfo.getFluid(stack);
        return getEscapedSearchText(fluid == null ? stack.getDisplayName() : fluid.getLocalizedName());
    }

    /** In quotes when it has spaces, so the later NEI's search takes it as one word. */
    public static String getEscapedSearchText(String text) {
        text = EnumChatFormatting.getTextWithoutFormattingCodes(text).replaceAll("[?|*]", "\\\\$0");
        return text.contains(" ") ? '"' + text + '"' : text;
    }

    /** The search text as a pattern, by {@code inventory.searchmode}: 0 plain text, 1 with ? and *, else a regular expression; null for none. Upper and lower case are alike, as in the later NEI. */
    public static Pattern getPattern(String search) {
        switch (NEIClientConfig.getIntSetting("inventory.searchmode")) {
            case 0 -> search = "\\Q" + search + "\\E";
            case 1 -> search = search.replace(".", "").replace("?", ".").replace("*", ".+?");
            default -> {
            }
        }
        try {
            return search.isEmpty() ? null : Pattern.compile(search, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE | Pattern.UNICODE_CASE);
        } catch (PatternSyntaxException e) {
            return null;
        }
    }

    @Override
    public ItemFilter getFilter() {
        String search = text().toLowerCase(Locale.ROOT);
        List<ItemFilter> primary = new ArrayList<>(), secondary = new ArrayList<>();
        for (ISearchProvider p : searchProviders) {
            ItemFilter filter = p.getFilter(search);
            if (filter != null) (p.isPrimary() ? primary : secondary).add(filter);
        }
        List<ItemFilter> used = primary.isEmpty() ? secondary : primary;
        if (used.isEmpty()) return ItemFilter.ALL;
        return item -> {
            for (ItemFilter filter : used) {
                try {
                    if (filter.matches(item)) return true;
                } catch (Exception e) {
                    NEIClientConfig.logger.error("Exception filtering {} with {}", item, filter, e);
                }
            }
            return false;
        };
    }
}
