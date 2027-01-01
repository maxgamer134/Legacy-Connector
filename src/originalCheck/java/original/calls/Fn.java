package original.calls;

import java.util.function.*;

/** The functions a generated call hands over, each with a fixed answer. Goes into the generated jar. */
public final class Fn {
    private Fn() {}

    /** The object a call is made on is there, the call itself comes next. */
    @SuppressWarnings("unchecked")
    public static void seen(Object[] made) {
        if (made.length > 1) ((Consumer<Object[]>) made[1]).accept(made);
    }

    public static Object of(String type, Object answer) {
        return switch (type) {
            case "java.util.function.Supplier" -> (Supplier<Object>) () -> answer;
            case "java.util.concurrent.Callable" -> (java.util.concurrent.Callable<Object>) () -> answer;
            case "java.util.function.Function" -> (Function<Object, Object>) o -> answer;
            case "java.util.function.BiFunction" -> (BiFunction<Object, Object, Object>) (a, b) -> answer;
            case "java.util.function.IntFunction" -> (IntFunction<Object>) i -> answer;
            case "java.util.function.UnaryOperator" -> (UnaryOperator<Object>) o -> o;
            case "java.util.function.BinaryOperator" -> (BinaryOperator<Object>) (a, b) -> a;
            case "java.util.function.Predicate" -> (Predicate<Object>) o -> o != null;
            case "java.util.function.BiPredicate" -> (BiPredicate<Object, Object>) (a, b) -> a != null;
            case "java.util.function.IntPredicate" -> (IntPredicate) i -> i > 1;
            case "java.util.function.Consumer" -> (Consumer<Object>) o -> { };
            case "java.util.function.BiConsumer" -> (BiConsumer<Object, Object>) (a, b) -> { };
            case "java.util.function.IntConsumer" -> (IntConsumer) i -> { };
            case "java.util.function.BooleanSupplier" -> (BooleanSupplier) () -> true;
            case "java.util.function.IntSupplier" -> (IntSupplier) () -> 3;
            case "java.util.function.DoubleSupplier" -> (DoubleSupplier) () -> 0.5D;
            case "java.util.function.LongSupplier" -> (LongSupplier) () -> 7L;
            case "java.util.function.ToIntFunction" -> (ToIntFunction<Object>) o -> 3;
            case "java.util.function.ToDoubleFunction" -> (ToDoubleFunction<Object>) o -> 0.5D;
            case "java.util.function.ToLongFunction" -> (ToLongFunction<Object>) o -> 7L;
            case "java.util.function.IntUnaryOperator" -> (IntUnaryOperator) i -> i + 1;
            case "java.util.function.IntBinaryOperator" -> (IntBinaryOperator) Integer::sum;
            case "java.util.function.DoubleUnaryOperator" -> (DoubleUnaryOperator) d -> d * 2;
            case "java.lang.Runnable" -> (Runnable) () -> { };
            default -> null;
        };
    }
}
