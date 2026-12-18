package legacyconnector.v1_12_2.net.minecraft.world;

/** The two light kinds and their default levels. */
public enum EnumSkyBlock {
    SKY(15),
    BLOCK(0);

    public final int defaultLightValue;

    EnumSkyBlock(int defaultLightValue) {
        this.defaultLightValue = defaultLightValue;
    }

    /** Sky and block light are kept by the light engine; a kind a mod adds ({@code EnumHelper.addSkyBlock}) is not. */
    public boolean mcc$stored() {
        return this == SKY || this == BLOCK;
    }

    public net.minecraft.world.level.LightLayer mcc$modern() {
        return this == SKY ? net.minecraft.world.level.LightLayer.SKY : net.minecraft.world.level.LightLayer.BLOCK;
    }
}
