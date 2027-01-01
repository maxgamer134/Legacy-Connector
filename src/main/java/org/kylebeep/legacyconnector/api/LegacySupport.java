package org.kylebeep.legacyconnector.api;

import java.util.EnumMap;
import java.util.Map;

/**
 * What the API does for each legacy version, as data (added in API 0.3). The table in {@code docs/wiki/Addon-API.md} is generated from
 * it (a unit test fails when the two differ), so an addon and the documentation read the same answer:
 *
 * <pre>
 * if (LegacySupport.of(Feature.ENERGY_RF, version).level() == LegacySupport.Level.NOT_APPLICABLE) return; // e.g. Beta 1.7.3
 * </pre>
 *
 * An API call for a feature a version does not have never throws: it answers {@code Optional.empty()}, an empty list or an empty
 * stack (see each method), which is the {@link Level#NOT_APPLICABLE} and {@link Level#NO_OP} case.
 */
public final class LegacySupport {
    private LegacySupport() {}

    /** How well a feature works for a version. */
    public enum Level {
        /** Implemented and used by mods of that version. */
        WORKS,
        /** Works with the restriction named in the note. */
        LIMITED,
        /** The concept exists in that version but Legacy Connector provides nothing: the call answers "empty"; an addon can add it (rules, {@link LegacyAccess}). */
        NO_OP,
        /** The version has no such concept (no energy API in Beta): the call answers "empty". */
        NOT_APPLICABLE
    }

    /** One answer of the matrix. */
    public record Support(Level level, String note) {
        /** True unless the feature is not applicable or a no-op for the version. */
        public boolean available() {
            return level == Level.WORKS || level == Level.LIMITED;
        }
    }

    /** The API features the matrix covers, in the order of the documentation table. */
    public enum Feature {
        MOD_QUERY("`LegacyApi.mods()` / `mod(id)` / `isLoaded` / `mods(version)`"),
        LIFECYCLE("Phases, addon callbacks, mod bus events, `runWhen`"),
        FAILURE_EVENTS("`onLegacyModFailed` / `LegacyModFailedEvent` / `failedPhase()` / `missingDependencies()`"),
        VERSION_DETECTION("`LegacyApi.versionOf(object)` / `versionOfNamespace`"),
        LEGACY_ACCESS("`LegacyAccess` on mod objects"),
        ITEM_CONVERSION("`LegacyItems.toLegacy` / `fromLegacy`"),
        CONTENT_KEYS("`LegacyContentHooks.itemKey` / `legacyStack` / `legacyBlockStack` / `modernItemId`"),
        BLOCK_CONVERSION("`LegacyBlocks.legacyBlock` / `legacyMeta` / `fromLegacy(block, meta)` / `versionOf`"),
        BLOCK_STATE_CONVERSION("`LegacyBlocks.legacyState` / `fromLegacyState`"),
        TILE_CONVERSION("`LegacyBlocks.legacyTile` / `tileVersion`"),
        WORLD_CONVERSION("`LegacyWorlds.toLegacy`"),
        NUMERIC_IDS("`numericBlockId` / `numericItemId` / `legacyBlockById` / `legacyItemById`"),
        CAPABILITY_RULES("`LegacyCapabilities.forTile` / `forAnyTile` (addon rules)"),
        ITEM_HANDLER_TILES("Built-in item handler capability of tiles"),
        FLUID_HANDLER_TILES("Built-in fluid handler capability of tiles"),
        ENERGY_RF("Built-in energy capability: RF / Forge Energy"),
        ENERGY_EU("Built-in energy capability: IC2 EU"),
        ENERGY_MJ("Built-in energy capability: BuildCraft MJ"),
        ITEM_CAPABILITIES("Built-in item/fluid/energy capabilities of items"),
        FLUID_LOOKUP("`LegacyFluids.modernFluid` / `legacyFluid` / `fromLegacy` / `toLegacy`"),
        BUCKET_LOOKUP("`LegacyFluids.bucketOf`"),
        CREATIVE_TAB_LOOKUP("`LegacyTabs.modernTab` / `modernTabs`"),
        ORE_DICTIONARY_VIEW("`LegacyOreDictionary.names` / `stacks` / `namesOf` (API 0.4)"),
        ORE_ICON("`LegacyOreDictionary.iconOf` (API 0.4)"),
        TOOL_MATERIALS("`LegacyToolMaterials.of` (API 0.4)"),
        INTER_MOD_MESSAGES("`LegacyAddon.onLegacyInterMod` / `LegacyImc` / `LegacyPhase.INTER_MOD` (API 0.4)"),
        RECIPE_CHANGES("`LegacyRecipes.sameThing` / `resultAs` (API 0.5)"),
        RECIPE_ORDER("`LegacyRecipes.vanillaFirst` (API 0.5)"),
        BLOCK_READ_AS("`LegacyBlocks.readAs` (API 0.5)"),
        ENTITY_CONVERSION("`LegacyEntities.toLegacy` / `existing` / `fromLegacy` (API 0.5)"),
        WORLD_HEIGHT("`LegacyWorlds.bottomY` / `topY` (API 0.5)"),
        LEGACY_PARTICLES("`LegacyWorlds.particle` (API 0.5)"),
        SHOWN_POSITION("`LegacyWorlds.shownPosition` (API 0.5)"),
        WORLD_FROM_LEGACY("`LegacyWorlds.fromLegacy` (API 0.5)"),
        AI_TASKS("`LegacyEntities.aiTask` (API 0.5)"),
        EFFECT_IDS("`LegacyEffects.byLegacyId` (API 0.5)"),
        BREAKING_TOOL("`LegacyItems.breakingTool` (API 0.5)"),
        ATTACK_SPEED("`LegacyItems.attackSpeed` (API 0.5)"),
        LEGACY_PLACEMENT("`LegacyBlocks.onLegacyPlace` (API 0.5)"),
        TRANSLATIONS("`LegacyTranslations.get` / `put` (API 0.5)"),
        HANDLER_LISTING("`LegacyRecipes.whileListingHandlers` (API 0.5)"),
        MINECRAFT_CLASSES("`LegacyApi.minecraftClass` (API 0.5)"),
        ORE_VEIN_DEPTH("`LegacyOreVeins.sinkBy` (API 0.5)"),
        OLD_GENERATORS("`LegacyGenerators.answerWith` (API 0.5)"),
        ITEM_GROUPS("`LegacyItemGroups.findWith` (API 0.5)");

        private final String label;

        Feature(String label) {
            this.label = label;
        }

        /** The documentation label (Markdown). */
        public String label() {
            return label;
        }
    }

    private static final LegacyVersion[] ORDER = {LegacyVersion.V1_4_7, LegacyVersion.V1_5_2, LegacyVersion.V1_6_4, LegacyVersion.V1_7_10,
            LegacyVersion.V1_12_2, LegacyVersion.VB1_7_3, LegacyVersion.V1_20_1, LegacyVersion.V1_2_5, LegacyVersion.V1_3_2, LegacyVersion.V1_7_2, LegacyVersion.V1_11_2, LegacyVersion.V1_10_2, LegacyVersion.V1_9_4, LegacyVersion.V1_8_9, LegacyVersion.V1_1, LegacyVersion.V1_0};

    private static final Map<Feature, Support[]> MATRIX = new EnumMap<>(Feature.class);

    private static final Support NA = new Support(Level.NOT_APPLICABLE, "");

    private static Support w() {
        return new Support(Level.WORKS, "");
    }

    private static Support w(String note) {
        return new Support(Level.WORKS, note);
    }

    private static Support l(String note) {
        return new Support(Level.LIMITED, note);
    }

    private static Support noop(String note) {
        return new Support(Level.NO_OP, note);
    }

    private static Support na(String note) {
        return new Support(Level.NOT_APPLICABLE, note);
    }

    /** One row; the arguments follow the version order 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.12.2, b1.7.3, 1.20.1, 1.2.5 and 1.3.2 (columns of their own that mirror 1.4.7: hosted by the 1.4.7 layer), 1.7.2, 1.11.2 (mirrors 1.12.2: hosted by the 1.12.2 layer), 1.10.2, 1.9.4 and 1.8.9 (the same), 1.1 and 1.0 (mirror 1.4.7 like 1.2.5; last), 1.7.2 (mirrors 1.7.10: hosted on the 1.7.10 shim). */
    private static void row(Feature f, Support v147, Support v152, Support v164, Support v1710, Support v1122, Support beta, Support v1201) {
        MATRIX.put(f, new Support[] {v147, v152, v164, v1710, v1122, beta, v1201, v147, v147, v1710, v1122, v1122, v1122, v1122, v147, v147});
    }

    private static void all(Feature f, Support s) {
        row(f, s, s, s, s, s, s, s);
    }

    static {
        row(Feature.MOD_QUERY, w(), w(), w(), w(), w(), w(), l("mods are plain NeoForge mods: `failed()` is false, `instance()` is empty"));
        row(Feature.LIFECYCLE, w(), w(), w(), w(), w(), w(), l("DISCOVERED and REGISTERED run back to back after the last registry event"));
        row(Feature.FAILURE_EVENTS, w(), w(), w(), w(), w(), w(), na("FML loads these mods; its own error screen reports them"));
        all(Feature.VERSION_DETECTION, w());
        all(Feature.LEGACY_ACCESS, w());
        row(Feature.ITEM_CONVERSION, w("live view, null for empty"), w("live view, null for empty"), w("live view, null for empty"), w("live view, null for empty"),
                w("copy, EMPTY for empty"), w("null for empty; a modern item Beta lacks rides one reserved item"), w("the modern stack itself"));
        row(Feature.CONTENT_KEYS, w("stand-in for modern content"), w("stand-in for modern content"), w("stand-in for modern content"),
                w("stand-in for modern content"), w("stand-in item for modern content"), w("name = modern id"), w("key = registry id"));
        row(Feature.BLOCK_CONVERSION, w(), w(), w(), w(), w(), w(), l("the block is the modern block; no metadata"));
        row(Feature.BLOCK_STATE_CONVERSION, NA, NA, NA, NA, w("`IBlockState`"), NA, w("the state itself"));
        row(Feature.TILE_CONVERSION, w(), w(), w(), w(), w(), w(), w("the block entity itself"));
        row(Feature.WORLD_CONVERSION, w(), w(), w(), w(), w(), w(), w("the level itself"));
        row(Feature.NUMERIC_IDS, w(), w(), w(), NA, NA, w("ids 0-255 / items 256+"), NA);
        row(Feature.CAPABILITY_RULES, w(), w(), w(), w(), w(), w(), l("only the block entity types of the 1.20.1 mods"));
        row(Feature.ITEM_HANDLER_TILES, w(), w(), w(), w(), w(), w("`IInventory`, no sides"), w("native (Forge capability bridged)"));
        row(Feature.FLUID_HANDLER_TILES, w("ITankContainer"), w("ITankContainer"), w("ITankContainer"), w("IFluidHandler / IFluidTank"), w("Forge fluid handler"),
                na("Beta has no fluids API"), w("native (Forge capability bridged)"));
        row(Feature.ENERGY_RF, l("only mods that use the RF API"), l("only mods that use the RF API"), l("only mods that use the RF API"), w("1 RF = 1 FE"),
                w("Forge Energy and Redstone Flux"), na("Beta has no energy API"), w("native (Forge capability bridged)"));
        row(Feature.ENERGY_EU, noop("not built in"), noop("not built in"), noop("not built in"), w("`energy.fePerEu`"), noop("not built in"), na("Beta has no energy API"),
                noop("the mods' own capabilities"));
        row(Feature.ENERGY_MJ, noop("not built in"), noop("not built in"), noop("not built in"), w("receive only; `energy.fePerMj`"), noop("not built in"),
                na("Beta has no energy API"), noop("the mods' own capabilities"));
        row(Feature.ITEM_CAPABILITIES, l("RF items, fluid containers"), l("RF items, fluid containers"), l("RF items, fluid containers"),
                w("RF, IC2 EU, fluid containers"), w("`initCapabilities`"), na("no capability system"), w("native (Forge capability bridged)"));
        row(Feature.FLUID_LOOKUP, w(), w(), w(), w(), w(), na("Beta has no fluid registry"), w("the fluid is modern already"));
        row(Feature.BUCKET_LOOKUP, l("buckets registered with the container registry"), l("buckets registered with the container registry"),
                l("buckets registered with the container registry"), l("buckets registered with the container registry"), w("also generated buckets"),
                na("Beta has no fluid registry"), w("the fluid's bucket item"));
        row(Feature.CREATIVE_TAB_LOOKUP, w(), w(), w(), w(), w(), l("one tab per mod, no tab objects"), w("the tab itself"));
        row(Feature.ORE_DICTIONARY_VIEW, w("the 1.7.10 dictionary"), w("the 1.7.10 dictionary"), w("the 1.7.10 dictionary"), w(), w(), na("Beta has no ore dictionary"),
                na("item tags, no ore dictionary"));
        row(Feature.ORE_ICON, w("`setTextureName`"), w("`setTextureName`"), w("`setTextureName`"), w("`setTextureName`"), noop("textures are named in model files"),
                na("Beta has no ore dictionary"), na("item tags, no ore dictionary"));
        row(Feature.TOOL_MATERIALS, w("the 1.7.10 enum"), w("the 1.7.10 enum"), w("the 1.7.10 enum"), w("incl. `EnumHelper` additions"), w("incl. additions"),
                na("a fixed vanilla enum"), na("native `Tier`"));
        row(Feature.INTER_MOD_MESSAGES, w(), w(), w(), w(), w(), na("Beta has no inter-mod messages"), l("sent through NeoForge `InterModComms`"));
        row(Feature.RECIPE_CHANGES, w(), w(), w(), w(), w(), w(), na("the mods' own data packs are not rewritten"));
        all(Feature.RECIPE_ORDER, w());
        row(Feature.BLOCK_READ_AS, w("block and metadata"), w("block and metadata"), w("block and metadata"), w("block and metadata"), w("`IBlockState`"),
                na("Beta reads the modern state through its numeric ids"), na("the mods read the modern state itself"));
        row(Feature.ENTITY_CONVERSION, w(), w(), w(), w(), w(), l("`existing` answers null"), w("the entity itself"));
        row(Feature.WORLD_HEIGHT, w(), w(), w(), w(), l("a modern `Level` only"), l("a modern `Level` only"), w("the level itself"));
        row(Feature.LEGACY_PARTICLES, w(), w(), w(), w(), noop("null"), noop("null"), na("modern particles"));
        all(Feature.SHOWN_POSITION, w());
        row(Feature.WORLD_FROM_LEGACY, w(), w(), w(), w(), w(), w(), w("the level itself"));
        row(Feature.AI_TASKS, w(), w(), w(), w(), w(), na("Beta mobs have no task lists"), na("modern goals: add them directly"));
        row(Feature.EFFECT_IDS, w(), w(), w(), w(), noop("null"), noop("null"), na("modern effects"));
        all(Feature.BREAKING_TOOL, w());
        row(Feature.ATTACK_SPEED, w(), w(), w(), w(), noop("NaN"), noop("NaN"), na("modern items"));
        row(Feature.LEGACY_PLACEMENT, w("`World.setBlock`"), w("`World.setBlock`"), w("`World.setBlock`"), w("`World.setBlock`"), w("`World.setBlockState`"), noop("false"),
                na("modern placement"));
        row(Feature.MINECRAFT_CLASSES, w("1.6.4 layer, then 1.7.10 names"), w("1.6.4 layer, then 1.7.10 names"), w("1.6.4 layer, then 1.7.10 names"), w(), w(), w(), w("Forge facades, else the modern class"));
        row(Feature.TRANSLATIONS, w(), w(), w(), w(), w(), w(), na("the mods' own lang files"));
        row(Feature.HANDLER_LISTING, w("NEI handlers"), w("NEI handlers"), w("NEI handlers"), w("NEI handlers"), w("NEI/JEI handlers bridged"), na("no NEI"),
                na("native JEI/EMI plugins"));
        Support split = l("generators set to `shifted`; `split` is the default");
        row(Feature.ORE_VEIN_DEPTH, split, split, split, w(), w(), noop("never asked"), na("the mods' own placed features"));
        row(Feature.OLD_GENERATORS, w(), w(), w(), w(), w(), noop("never asked"), na("the mods' own placed features"));
        all(Feature.ITEM_GROUPS, w());
    }

    /** The answer for one feature and version. */
    public static Support of(Feature feature, LegacyVersion version) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == version) return MATRIX.get(feature)[i];
        return NA;
    }

    /** The versions in the order of the documentation table. */
    public static LegacyVersion[] versions() {
        return ORDER.clone();
    }

    /** The Markdown table of the matrix as it appears in the documentation (between its generated markers). */
    public static String markdownTable() {
        StringBuilder sb = new StringBuilder("| API feature |");
        for (LegacyVersion v : ORDER) sb.append(' ').append(v.id()).append(" |");
        sb.append("\n| --- |");
        for (int i = 0; i < ORDER.length; i++) sb.append(" --- |");
        sb.append('\n');
        for (Feature f : Feature.values()) {
            sb.append("| ").append(f.label()).append(" |");
            for (LegacyVersion v : ORDER) {
                Support s = of(f, v);
                String cell = switch (s.level()) {
                    case WORKS -> "yes";
                    case LIMITED -> "limited";
                    case NO_OP -> "no-op";
                    case NOT_APPLICABLE -> "n.a.";
                };
                if (!s.note().isEmpty()) cell += " (" + s.note() + ")";
                sb.append(' ').append(cell).append(" |");
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
