package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Method;
import java.util.function.Supplier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Kotlin for Forge 4.x (1.20.1) registry helpers that KFF 5 (NeoForge 1.21.1) no longer has: {@code
 * thedarkcolour.kotlinforforge.forge.KDeferredRegisterKt.registerObject} ({@code val ITEM by REGISTRY.registerObject("name") { ... }}) and the
 * {@code ObjectHolderDelegate} it returns. The translator renames both classes here ({@code lib-classes.tsv}); the delegate's Kotlin-typed
 * {@code getValue(Object, KProperty)} is redirected to {@link #getValue} ({@code lib-calls.tsv}), because the layer does not compile against Kotlin.
 * The supplier is a {@code kotlin.jvm.functions.Function0}, called through its interface method.
 */
public final class KotlinForForgeCompat {
    private KotlinForForgeCompat() {
    }

    private static volatile Method invoke;

    /** {@code DeferredRegister.registerObject(name, supplier)} of KFF 4: registers the entry and returns its delegate. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ObjectHolderDelegate registerObject(DeferredRegister register, String name, Object supplier) {
        DeferredHolder holder = register.register(name, () -> call(supplier));
        return new ObjectHolderDelegate(holder);
    }

    /** {@code ObjectHolderDelegate.getValue(thisRef, property)}: the registered value. */
    public static Object getValue(ObjectHolderDelegate delegate, Object thisRef, Object property) {
        return delegate.get();
    }

    static Object call(Object function0) {
        try {
            Method m = invoke;
            if (m == null) {
                Class<?> type = Class.forName("kotlin.jvm.functions.Function0", false, function0.getClass().getClassLoader());
                invoke = m = type.getMethod("invoke");
            }
            return m.invoke(function0);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw sneaky(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Kotlin registry supplier " + function0.getClass().getName() + " cannot be called", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /** KFF 4's {@code ObjectHolderDelegate}: a property delegate and supplier over the registered entry. */
    public static final class ObjectHolderDelegate implements Supplier<Object> {
        private final DeferredHolder<?, ?> holder;

        public ObjectHolderDelegate(DeferredHolder<?, ?> holder) {
            this.holder = holder;
        }

        @Override
        public Object get() {
            return holder.get();
        }

        /** {@code Function0.invoke()} of the 1.20.1 class (it was also a {@code () -> T}). */
        public Object invoke() {
            return holder.get();
        }

        public DeferredHolder<?, ?> getRegistryObject() {
            return holder;
        }
    }
}
