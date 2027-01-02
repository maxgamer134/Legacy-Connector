package legacyconnector.v1_7_10.cpw.mods.fml.common.patcher;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.launchwrapper.LaunchClassLoader;

/** Forge's binary patches of the game's classes. The classes a mod can read here have everything applied already, so there is no patch for any of them. */
public class ClassPatchManager {
    public static final ClassPatchManager INSTANCE = new ClassPatchManager();

    private ClassPatchManager() {}

    /** The bytes of the class as the loader finds it, null when it finds none. */
    public byte[] getPatchedResource(String name, String mappedName, LaunchClassLoader loader) throws IOException {
        return applyPatch(name, mappedName, loader.getClassBytes(name));
    }

    /** As the original for a class without patches: the same array. */
    public byte[] applyPatch(String name, String mappedName, byte[] inputData) {
        return inputData;
    }
}
