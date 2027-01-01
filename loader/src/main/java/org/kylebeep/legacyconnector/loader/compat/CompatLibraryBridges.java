package org.kylebeep.legacyconnector.loader.compat;

import java.util.List;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LibraryBridges.Bridge;

/**
 * Library bridges for one specific mod. They live here, not in the core bridge table, so the core stays free of mod names
 * (tools/dev/check_mod_specific.py); {@code LibraryBridges.KNOWN} includes this list. Each entry is labelled and easy to remove.
 */
public final class CompatLibraryBridges {
    private CompatLibraryBridges() {}

    /** Second mod ids of a library's other edition: the bridge has them only when a jar of the pack has or requires that edition. */
    public static final java.util.Set<String> ONLY_WHEN_ASKED = java.util.Set.of("Baubles|Expanded");
    /** The {@link Bridge#configKey} of the bridges that stand for an installed jar only: without it the library is absent for every mod, as in the original game. */
    public static final java.util.Set<String> ONLY_INSTALLED = java.util.Set.of("endlessids", "chunkapi", "hodgepodgeInstalled");

    public static final List<Bridge> BRIDGES = java.util.stream.Stream.concat(java.util.stream.Stream.concat(java.util.stream.Stream.concat(java.util.stream.Stream.of(
            // Avaritiaddons (1.12.2) extreme crafting is mapped to the native Re:Avaritia recipes and content. Only the classes for that are in the shim.
            new Bridge("avaritia", "morph/avaritia/", "avaritia", "avaritia1122", LegacyVersion.V1_12_2, true),
            // Baubles Expanded (1.7.10) is Baubles under its own id and a second one, which mods ask for before they add slots.
            new Bridge("Baubles|Expanded", "baubles/api/expanded/", "curios", "baubles", LegacyVersion.V1_7_10),
            // Better Questing (1.7.10 and 1.12.2): with FTB Quests installed the legacy jar (and its bq_standard expansion) is not loaded and its
            // book is converted to FTB Quests at server start (runtime compat/betterquesting). The API root names no real package: the layer
            // provides no Better Questing API, so add-ons that call it are not supported with the bridge on.
            new Bridge("betterquesting", "betterquesting/__bridged__/", "ftbquests", "betterquesting"),
            // Hardcore Questing Mode (1.7.10, mod id HardcoreQuesting): same scheme, its config/hqm book is converted at server start
            // (runtime compat/hqm). Toggle bridges.hqm.enabled.
            new Bridge("HardcoreQuesting", "hardcorequesting/__bridged__/", "ftbquests", "hqm"),
            // Forestry 4.x's API (1.7.10 bee, machine and backpack addons: Gendustry, Magic Bees, ...) runs on Forestry Community Edition:
            // legacy species, effects, flowers and mutations become modern Forestry content, machine recipes modern recipes (runtime
            // compat/forestry). Forestry CE's own API is also forestry.api, so the legacy one is relocated; a legacy Forestry jar is not loaded.
            new Bridge("Forestry", "forestry/api/", "forestry", "forestry", LegacyVersion.V1_7_10),
            // Fluidlogged API (1.12.2, mod id fluidlogged_api): fluids inside blocks are 1.21.1's own waterlogging. The jar (and its 109 coremod
            // hooks into the removed 1.12 fluid code) is not loaded; its public API runs on the modern fluid state (shim
            // legacyconnector/v1_12_2/git/jbredwards/fluidlogged_api/api, runtime v1_12_2/compat/fluidlogged). Toggle bridges.fluidlogged.enabled.
            new Bridge("fluidlogged_api", "git/jbredwards/fluidlogged_api/api/", null, "fluidlogged", LegacyVersion.V1_12_2),
            // RPLE (1.7.10 colored lighting) is an engine mod and never loads; with the modern Colorful Lighting installed its API is hosted
            // (shim legacyconnector/v1_7_10/com/falsepattern/rple/api, runtime compat/rple/HostedRple): mods' registration events run and the
            // colors their blocks, entities and items work out while the game runs reach Colorful Lighting. Toggle bridges.rple.enabled.
            new Bridge("rple", "com/falsepattern/rple/api/", "colorful_lighting", "rple", LegacyVersion.V1_7_10),
            // EndlessIDs and ChunkAPI (1.7.10): the raised id limits are the layer's own (runtime v1_7_10/compat/ids/WideIds1710), and the classes that
            // other mods call are in the shim (legacyconnector/v1_7_10/com/falsepattern). Their patches of the 1.7.10 engine are not loaded. Both only
            // where the pack has the jar (ONLY_INSTALLED): a mod that finds them uses ids another pack does not allow. Toggles bridges.endlessids.enabled,
            // bridges.chunkapi.enabled.
            new Bridge("endlessids", "com/falsepattern/endlessids/", null, "endlessids", LegacyVersion.V1_7_10),
            new Bridge("chunkapi", "com/falsepattern/chunk/api/", null, "chunkapi", LegacyVersion.V1_7_10),
            // Hodgepodge (1.7.10 engine fixes, not loaded): where the pack has it, other mods find it. Botania reads the pack's potion ids above 127 only
            // then, and otherwise writes its defaults into the config, which are other mods' ids.
            new Bridge("hodgepodge", "com/mitchej123/hodgepodge/mixins/interfaces/", null, "hodgepodgeInstalled", LegacyVersion.V1_7_10)),
            // Player API (1.7.10, mod id PlayerAPI): a coremod that patches the player classes, which 1.21.1 does not have in that shape. Its add-on API
            // (shim legacyconnector/v1_7_10/api/player, run by v1_6_4/bridge/PlayerHooks) stands in whether or not the jar is there. Exact classes: "api/player"
            // alone could be another mod's own package. Toggle bridges.playerapi.enabled.
            // A part of the API (it has more: IClientPlayer, the hook sorting): with the jar installed and an add-on that asks for the rest, the jar is loaded.
            java.util.stream.Stream.of("server/ServerPlayerAPI", "server/ServerPlayerBase", "server/IServerPlayerAPI",
                    "client/ClientPlayerAPI", "client/ClientPlayerBase", "client/IClientPlayerAPI")
                    .map(c -> new Bridge("PlayerAPI", "api/player/" + c, null, "playerapi", LegacyVersion.V1_7_10, true))),
            // Forestry 4 internals that add-ons extend or call (Magic Bees' magic apiary and effect ring): exact classes, re-implemented in
            // the shim (legacyconnector/v1_7_10/forestry); the rest of Forestry's internals is not bridged.
            java.util.stream.Stream.of("apiculture/IApiary", "apiculture/inventory/IApiaryInventory", "apiculture/ApiaryBeeListener",
                    "apiculture/genetics/BeeGenome", "core/inventory/ItemInventory", "core/gui/ContainerItemInventory", "core/gui/GuiForestry",
                    "apiculture/genetics/alleles/AlleleEffect", "core/genetics/alleles/AlleleHelper", "core/genetics/alleles/IAlleleHelper",
                    "core/genetics/alleles/IAlleleValue", "core/genetics/alleles/EnumAllele", "core/fluids/Fluids")
                    .map(c -> new Bridge("Forestry", "forestry/" + c, "forestry", "forestry", LegacyVersion.V1_7_10))),
            // MineTweaker 3 (1.7.10, mod id MineTweaker3): the add-on API (actions, ingredients, stacks, commands) runs on native
            // CraftTweaker; the MineTweaker3 jar itself is not loaded while CraftTweaker is installed. Exact classes only: every
            // class listed here exists in the 1.7.10 shim (legacyconnector/v1_7_10/minetweaker), the rest of the API is not bridged.
            java.util.stream.Stream.of(
                    "IUndoableAction", "IBracketHandler", "IRecipeRemover", "MineTweakerAPI", "MineTweakerImplementationAPI",
                    "api/item/IIngredient", "api/item/IItemStack", "api/item/IItemTransformer", "api/item/IItemCondition",
                    "api/item/IItemDefinition", "api/item/IngredientAny", "api/item/IngredientOr", "api/item/IngredientStack",
                    "api/item/WeightedItemStack", "api/liquid/ILiquidStack", "api/liquid/ILiquidDefinition",
                    "api/oredict/IOreDict", "api/oredict/IOreDictEntry", "api/player/IPlayer", "api/chat/IChatMessage",
                    "api/server/ICommandFunction", "api/server/ICommandValidator", "api/server/ICommandTabCompletion",
                    "api/server/IServer", "api/minecraft/MineTweakerMC", "util/IEventHandler", "api/event/IEventHandle", "mc1710/item/MCItemStack", "mc1710/liquid/MCLiquidStack",
                    "mc1710/oredict/MCOreDictEntry", "runtime/ILogger")
                    .map(c -> new Bridge("MineTweaker3", "minetweaker/" + c, "crafttweaker", "minetweaker1710", LegacyVersion.V1_7_10))).toList();
}
