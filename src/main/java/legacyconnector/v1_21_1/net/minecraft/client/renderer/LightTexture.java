package legacyconnector.v1_21_1.net.minecraft.client.renderer;

/** Light values packed into one number, as in Minecraft 1.21.1 and older. */
public class LightTexture {
    public static final int FULL_BRIGHT = 15728880;
    public static final int FULL_SKY = 15728640;
    public static final int FULL_BLOCK = 240;

    public static int pack(int block, int sky) {
        return block << 4 | sky << 20;
    }

    public static int block(int packed) {
        return (packed & 0xFFFF) >> 4;
    }

    public static int sky(int packed) {
        return packed >> 20 & 0xFFFF;
    }

    /** The light map is part of the render type since 1.21.5; there is no texture unit left to switch. */
    public void turnOffLightLayer() {
    }

    public void turnOnLightLayer() {
    }
}
