package org.kylebeep.legacyconnector;

import java.io.IOException;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;

/** Test classes as a mod for an older version has them: loaded a second time, by a class loader the layer knows as that version's. */
public final class OldMods {
    private OldMods() {}

    /** {@code fixture} (with the other classes of its file) as the class of a mod for {@code version}. */
    public static Class<?> of(String version, Class<?> fixture) throws ClassNotFoundException {
        String file = fixture.getName().replaceFirst("\\$.*", "");
        var loader = new ClassLoader(OldMods.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(file) && !name.startsWith(file + "$")) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> known = findLoadedClass(name);
                    if (known != null) return known;
                    try (var in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) throw new ClassNotFoundException(name);
                        byte[] bytes = in.readAllBytes();
                        return defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
            }
        };
        Ids.leave(Ids.enter(version, loader));
        return loader.loadClass(fixture.getName());
    }

    /** A new object of that class, made with its constructor without arguments. */
    public static Object make(String version, Class<?> fixture) throws ReflectiveOperationException {
        return of(version, fixture).getConstructor().newInstance();
    }
}
