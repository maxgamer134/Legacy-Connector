package legacyconnector.v1_7_10.forestry.apiculture.genetics.alleles;

import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeEffect;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;

/** Forestry 4's bee effects by their fields, which species templates of other mods read; what each does is the installed Forestry's. */
public abstract class AlleleEffect implements IAlleleBeeEffect {
    public static IAlleleBeeEffect effectNone = registered("None");
    public static IAlleleBeeEffect effectAggressive = registered("Aggressive");
    public static IAlleleBeeEffect effectHeroic = registered("Heroic");
    public static IAlleleBeeEffect effectBeatific = registered("Beatific");
    public static IAlleleBeeEffect effectMiasmic = registered("Miasmic");
    public static IAlleleBeeEffect effectMisanthrope = registered("Misanthrope");
    public static IAlleleBeeEffect effectGlacial = registered("Glacial");
    public static IAlleleBeeEffect effectRadioactive = registered("Radioactive");
    public static IAlleleBeeEffect effectCreeper = registered("Creeper");
    public static IAlleleBeeEffect effectIgnition = registered("Ignition");
    public static IAlleleBeeEffect effectExploration = registered("Exploration");
    public static IAlleleBeeEffect effectFestiveEaster = registered("FestiveEaster");
    public static IAlleleBeeEffect effectSnowing = registered("Snowing");
    public static IAlleleBeeEffect effectDrunkard = registered("Drunkard");
    public static IAlleleBeeEffect effectReanimation = registered("Reanimation");
    public static IAlleleBeeEffect effectResurrection = registered("Resurrection");
    public static IAlleleBeeEffect effectRepulsion = registered("Repulsion");
    public static IAlleleBeeEffect effectFertile = registered("Fertile");
    public static IAlleleBeeEffect effectMycophilic = registered("Mycophilic");

    private static IAlleleBeeEffect registered(String name) {
        return AlleleManager.alleleRegistry != null && AlleleManager.alleleRegistry.getAllele("forestry.effect" + name) instanceof IAlleleBeeEffect effect ? effect : null;
    }
}
