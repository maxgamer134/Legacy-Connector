package org.kylebeep.legacyconnector.core;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bootstrap of the call sites {@code loader.transform.SuperWrappers} puts into SuperWrapper placeholder methods: a non-virtual call of a target
 * class's own implementation of a method, as {@code invokespecial} from inside that class (the bridge the SuperWrapper library injects).
 * The call site type is the placeholder's: the target object first, then the method's parameters.
 */
public final class SuperWrapperCalls {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    private SuperWrapperCalls() {}

    public static CallSite bootstrap(MethodHandles.Lookup caller, String name, MethodType type, String targetClassName) throws ReflectiveOperationException {
        Class<?> target = targetClassName.isEmpty() ? type.parameterType(0)
                : Class.forName(targetClassName, false, caller.lookupClass().getClassLoader());
        MethodType methodType = type.dropParameterTypes(0, 1);
        MethodHandle handle;
        try {
            handle = special(target, name, methodType);
        } catch (ReflectiveOperationException | RuntimeException | NoClassDefFoundError e) {
            LOG.warn("Legacy Connector: SuperWrapper {}.{} of {} has no target method ({}); the call does nothing", target.getName(), name,
                    caller.lookupClass().getName(), e.toString());
            handle = MethodHandles.empty(type.changeParameterType(0, target));
        }
        return new ConstantCallSite(handle.asType(type));
    }

    private static MethodHandle special(Class<?> target, String name, MethodType methodType) throws ReflectiveOperationException {
        SuperWrapperCalls.class.getModule().addReads(target.getModule());
        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(target, MethodHandles.lookup());
        try {
            return lookup.findSpecial(target, name, methodType, target);
        } catch (NoSuchMethodException e) {
            // translated types can differ from the placeholder's declared ones (a supertype, Object): take the one same-named method of the
            // closest class with the same parameter count
            for (Class<?> c = target; c != null; c = c.getSuperclass()) {
                Method found = null;
                for (Method m : Declared.methods(c)) {
                    if (m.getName().equals(name) && m.getParameterCount() == methodType.parameterCount() && !Modifier.isStatic(m.getModifiers()) && !m.isBridge()) {
                        if (found != null) throw e;
                        found = m;
                    }
                }
                if (found != null) return lookup.unreflectSpecial(found, target);
            }
            throw e;
        }
    }
}
