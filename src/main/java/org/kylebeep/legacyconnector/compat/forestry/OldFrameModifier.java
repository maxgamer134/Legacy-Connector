package org.kylebeep.legacyconnector.compat.forestry;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeModifier;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * The bee modifier of a hive frame built against Forestry 3.x: there {@code IHiveFrame} extended {@code IBeeModifier}, so the frame has the modifier's
 * methods but, linked against the 4.x interface, not its type. No Forestry CE class is named here.
 */
public final class OldFrameModifier {
    private static final Map<Object, IBeeModifier> MADE = new ConcurrentHashMap<>();

    private OldFrameModifier() {}

    /** The modifier the frame is; a method it lacks answers "no change". */
    public static IBeeModifier of(Object frame) {
        return frame instanceof IBeeModifier itself ? itself : MADE.computeIfAbsent(frame, OldFrameModifier::make);
    }

    private static IBeeModifier make(Object frame) {
        Map<Method, Method> own = new ConcurrentHashMap<>();
        for (Method m : IBeeModifier.class.getMethods()) {
            try {
                Method theirs = Declared.publicMethod(frame.getClass(), m.getName(), m.getParameterTypes());
                theirs.trySetAccessible();
                own.put(m, theirs);
            } catch (NoSuchMethodException | LinkageError e) {
                // answered below
            }
        }
        return (IBeeModifier) Proxy.newProxyInstance(IBeeModifier.class.getClassLoader(), new Class<?>[] {IBeeModifier.class}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> "modifier of " + frame;
                };
            }
            Method target = own.get(method);
            // the last argument is the value so far
            if (target == null) return method.getReturnType() == boolean.class ? (Object) Boolean.FALSE : args[args.length - 1];
            try {
                return target.invoke(frame, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }
}
