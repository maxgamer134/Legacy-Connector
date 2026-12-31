package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;

/**
 * FML 1.12.2's language adapter: {@code @Mod(modLanguageAdapter = "...")} names a class that constructs the mod object and sets its {@code @SidedProxy} fields
 * (Kotlin and Scala {@code object} mods). The platform calls it as FML's FMLModContainer and ProxyInjector did.
 */
public interface ILanguageAdapter {
    Object getNewInstance(FMLModContainer container, Class<?> objectClass, ClassLoader classLoader, Method factoryMarkedAnnotation) throws Exception;

    /** Whether a proxy field has to be static. */
    boolean supportsStatics();

    void setProxy(Field target, Class<?> proxyTarget, Object proxy) throws IllegalArgumentException, IllegalAccessException, NoSuchFieldException, SecurityException;

    void setInternalProxies(ModContainer mod, Side side, ClassLoader loader);

    /** FML's adapter for Java mods. */
    class JavaAdapter implements ILanguageAdapter {
        @Override
        public Object getNewInstance(FMLModContainer container, Class<?> objectClass, ClassLoader classLoader, Method factoryMarkedAnnotation) throws Exception {
            if (factoryMarkedAnnotation != null) return factoryMarkedAnnotation.invoke(null);
            var ctor = org.kylebeep.legacyconnector.util.Declared.constructor(objectClass);
            ctor.setAccessible(true);
            return ctor.newInstance();
        }

        @Override
        public boolean supportsStatics() {
            return true;
        }

        @Override
        public void setProxy(Field target, Class<?> proxyTarget, Object proxy) throws IllegalArgumentException, IllegalAccessException {
            target.set(null, proxy);
        }

        @Override
        public void setInternalProxies(ModContainer mod, Side side, ClassLoader loader) {
        }
    }

    /** FML's adapter for Scala objects: the {@code MODULE$} singleton, whose proxies are set through the setters Scala makes for a {@code var}. */
    class ScalaAdapter implements ILanguageAdapter {
        @Override
        public Object getNewInstance(FMLModContainer container, Class<?> scalaObjectClass, ClassLoader classLoader, Method factoryMarkedAnnotation) throws Exception {
            return Class.forName(scalaObjectClass.getName() + "$", true, classLoader).getField("MODULE$").get(null);
        }

        @Override
        public boolean supportsStatics() {
            return false;
        }

        @Override
        public void setProxy(Field target, Class<?> proxyTarget, Object proxy) throws IllegalArgumentException, IllegalAccessException, NoSuchFieldException, SecurityException {
            try {
                if (!proxyTarget.getName().endsWith("$")) proxyTarget = Class.forName(proxyTarget.getName() + "$", true, proxyTarget.getClassLoader());
            } catch (ClassNotFoundException e) {
                FMLLog.log.info("An error occurred trying to load a proxy into {}.{}. Did you declare your mod as 'class' instead of 'object'?",
                        proxyTarget.getSimpleName(), target.getName(), e);
                return;
            }
            Object module = proxyTarget.getField("MODULE$").get(null);
            String setter = target.getName() + "_$eq";
            for (Method m : proxyTarget.getMethods()) {
                Class<?>[] takes = m.getParameterTypes();
                if (!setter.equals(m.getName()) || takes.length != 1 || !takes[0].isAssignableFrom(proxy.getClass())) continue;
                try {
                    m.invoke(module, proxy);
                    return;
                } catch (ReflectiveOperationException e) {
                    throw new LoaderException(e);
                }
            }
            throw new LoaderException(String.format("Failed loading proxy into %s.%s, could not find setter function. Did you declare the field with 'val' instead of 'var'?",
                    proxyTarget.getSimpleName(), target.getName()));
        }

        @Override
        public void setInternalProxies(ModContainer mod, Side side, ClassLoader loader) {
            Class<?> owner = mod.getMod().getClass();
            if (!owner.getName().endsWith("$")) return;
            for (Field target : owner.getDeclaredFields()) {
                SidedProxy names = target.getAnnotation(SidedProxy.class);
                if (names == null) continue;
                String type = side.isClient() ? names.clientSide() : names.serverSide();
                try {
                    Object proxy = org.kylebeep.legacyconnector.util.Declared.constructor(Class.forName(type, true, loader)).newInstance();
                    if (!target.getType().isAssignableFrom(proxy.getClass())) {
                        throw new LoaderException(String.format("Attempted to load a proxy type %s into %s.%s, but the types don't match",
                                type, owner.getSimpleName(), target.getName()));
                    }
                    setProxy(target, owner, proxy);
                } catch (ReflectiveOperationException e) {
                    throw new LoaderException(e);
                }
            }
        }
    }
}
