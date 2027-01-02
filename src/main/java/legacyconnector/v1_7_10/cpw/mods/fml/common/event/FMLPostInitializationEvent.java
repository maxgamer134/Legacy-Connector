package legacyconnector.v1_7_10.cpw.mods.fml.common.event;

import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;

public class FMLPostInitializationEvent extends FMLStateEvent {
    @Override
    public legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.ModState getModState() {
        return legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.ModState.POSTINITIALIZED;
    }

    /** An instance of {@code className} when {@code modId} is loaded, else null; so is a class that cannot be made (a checked failure). */
    public Object buildSoftDependProxy(String modId, String className) {
        if (!legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.isModLoaded(modId)) return null;
        try {
            return Class.forName(className, true, legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getModClassLoader()).getDeclaredConstructor().newInstance();
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error error) throw error;
            return null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
