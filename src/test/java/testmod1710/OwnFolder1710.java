package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;

/** A world whose mod names the folder it is saved in. */
public class OwnFolder1710 extends WorldProviderSurface {
    @Override
    public String getSaveFolder() {
        return "OWN";
    }
}
