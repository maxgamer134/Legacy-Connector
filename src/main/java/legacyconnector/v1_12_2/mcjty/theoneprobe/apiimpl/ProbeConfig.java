package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl;

import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfig;

/** The probe's display settings; providers read and change them through {@code IProbeConfigProvider}. Everything defaults to what TOP showed. */
public class ProbeConfig implements IProbeConfig {
    private int rfMode = 1;
    private int tankMode = 1;
    private ConfigMode leverSetting = ConfigMode.EXTENDED;
    private ConfigMode horseStatSetting = ConfigMode.EXTENDED;
    private ConfigMode animalOwnerSetting = ConfigMode.EXTENDED;
    private ConfigMode brewStandSetting = ConfigMode.EXTENDED;
    private ConfigMode mobSpawnerSetting = ConfigMode.EXTENDED;
    private ConfigMode tankSetting = ConfigMode.EXTENDED;
    private ConfigMode modName = ConfigMode.EXTENDED;
    private ConfigMode harvestLevel = ConfigMode.EXTENDED;
    private ConfigMode canBeHarvested = ConfigMode.EXTENDED;
    private ConfigMode cropPercentage = ConfigMode.EXTENDED;
    private ConfigMode chestContents = ConfigMode.EXTENDED;
    private ConfigMode chestContentsDetailed = ConfigMode.EXTENDED;
    private ConfigMode redstone = ConfigMode.EXTENDED;
    private ConfigMode mobHealth = ConfigMode.EXTENDED;
    private ConfigMode mobGrowth = ConfigMode.EXTENDED;
    private ConfigMode mobPotionEffects = ConfigMode.EXTENDED;
    private ConfigMode silverfish = ConfigMode.EXTENDED;

    @Override
    public ProbeConfig setRFMode(int mode) {
        this.rfMode = mode;
        return this;
    }

    @Override
    public int getRFMode() {
        return rfMode;
    }

    @Override
    public ProbeConfig setTankMode(int mode) {
        this.tankMode = mode;
        return this;
    }

    @Override
    public int getTankMode() {
        return tankMode;
    }

    @Override
    public ProbeConfig showLeverSetting(ConfigMode mode) {
        this.leverSetting = mode;
        return this;
    }

    @Override
    public ConfigMode getShowLeverSetting() {
        return leverSetting;
    }

    @Override
    public ProbeConfig showHorseStatSetting(ConfigMode mode) {
        this.horseStatSetting = mode;
        return this;
    }

    @Override
    public ConfigMode getHorseStatSetting() {
        return horseStatSetting;
    }

    @Override
    public ProbeConfig showAnimalOwnerSetting(ConfigMode mode) {
        this.animalOwnerSetting = mode;
        return this;
    }

    @Override
    public ConfigMode getAnimalOwnerSetting() {
        return animalOwnerSetting;
    }

    @Override
    public ProbeConfig showBrewStandSetting(ConfigMode mode) {
        this.brewStandSetting = mode;
        return this;
    }

    @Override
    public ConfigMode getShowBrewStandSetting() {
        return brewStandSetting;
    }

    @Override
    public ProbeConfig showMobSpawnerSetting(ConfigMode mode) {
        this.mobSpawnerSetting = mode;
        return this;
    }

    @Override
    public ConfigMode getShowMobSpawnerSetting() {
        return mobSpawnerSetting;
    }

    @Override
    public ProbeConfig showTankSetting(ConfigMode mode) {
        this.tankSetting = mode;
        return this;
    }

    @Override
    public ConfigMode getShowTankSetting() {
        return tankSetting;
    }

    @Override
    public ProbeConfig showModName(ConfigMode mode) {
        this.modName = mode;
        return this;
    }

    @Override
    public ConfigMode getShowModName() {
        return modName;
    }

    @Override
    public ProbeConfig showHarvestLevel(ConfigMode mode) {
        this.harvestLevel = mode;
        return this;
    }

    @Override
    public ConfigMode getShowHarvestLevel() {
        return harvestLevel;
    }

    @Override
    public ProbeConfig showCanBeHarvested(ConfigMode mode) {
        this.canBeHarvested = mode;
        return this;
    }

    @Override
    public ConfigMode getShowCanBeHarvested() {
        return canBeHarvested;
    }

    @Override
    public ProbeConfig showCropPercentage(ConfigMode mode) {
        this.cropPercentage = mode;
        return this;
    }

    @Override
    public ConfigMode getShowCropPercentage() {
        return cropPercentage;
    }

    @Override
    public ProbeConfig showChestContents(ConfigMode mode) {
        this.chestContents = mode;
        return this;
    }

    @Override
    public ConfigMode getShowChestContents() {
        return chestContents;
    }

    @Override
    public ProbeConfig showChestContentsDetailed(ConfigMode mode) {
        this.chestContentsDetailed = mode;
        return this;
    }

    @Override
    public ConfigMode getShowChestContentsDetailed() {
        return chestContentsDetailed;
    }

    @Override
    public ProbeConfig showRedstone(ConfigMode mode) {
        this.redstone = mode;
        return this;
    }

    @Override
    public ConfigMode getShowRedstone() {
        return redstone;
    }

    @Override
    public ProbeConfig showMobHealth(ConfigMode mode) {
        this.mobHealth = mode;
        return this;
    }

    @Override
    public ConfigMode getShowMobHealth() {
        return mobHealth;
    }

    @Override
    public ProbeConfig showMobGrowth(ConfigMode mode) {
        this.mobGrowth = mode;
        return this;
    }

    @Override
    public ConfigMode getShowMobGrowth() {
        return mobGrowth;
    }

    @Override
    public ProbeConfig showMobPotionEffects(ConfigMode mode) {
        this.mobPotionEffects = mode;
        return this;
    }

    @Override
    public ConfigMode getShowMobPotionEffects() {
        return mobPotionEffects;
    }

    @Override
    public ProbeConfig showSilverfish(ConfigMode mode) {
        this.silverfish = mode;
        return this;
    }

    @Override
    public ConfigMode getShowSilverfish() {
        return silverfish;
    }

    /** A copy providers can change without touching the shared defaults. */
    public ProbeConfig copy() {
        ProbeConfig c = new ProbeConfig();
        c.rfMode = rfMode;
        c.tankMode = tankMode;
        c.leverSetting = leverSetting;
        c.horseStatSetting = horseStatSetting;
        c.animalOwnerSetting = animalOwnerSetting;
        c.brewStandSetting = brewStandSetting;
        c.mobSpawnerSetting = mobSpawnerSetting;
        c.tankSetting = tankSetting;
        c.modName = modName;
        c.harvestLevel = harvestLevel;
        c.canBeHarvested = canBeHarvested;
        c.cropPercentage = cropPercentage;
        c.chestContents = chestContents;
        c.chestContentsDetailed = chestContentsDetailed;
        c.redstone = redstone;
        c.mobHealth = mobHealth;
        c.mobGrowth = mobGrowth;
        c.mobPotionEffects = mobPotionEffects;
        c.silverfish = silverfish;
        return c;
    }
}
