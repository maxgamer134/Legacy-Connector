package legacyconnector.v1_12_2.net.minecraftforge.common.animation;

/** Time values of animation state machines: the identity, constants, values the code sets, and simple arithmetic on others. */
public final class TimeValues {
    private TimeValues() {
    }

    public static enum IdentityValue implements ITimeValue {
        INSTANCE;

        @Override
        public float apply(float input) {
            return input;
        }
    }

    public static final class ConstValue implements ITimeValue {
        private final float output;

        public ConstValue(float output) {
            this.output = output;
        }

        @Override
        public float apply(float input) {
            return output;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(output);
        }

        @Override
        public boolean equals(Object o) {
            return this == o || o instanceof ConstValue other && output == other.output;
        }
    }

    /** A value the mod sets (a tile entity's progress, a lid's angle); the state machine reads it each frame. */
    public static final class VariableValue implements ITimeValue {
        private float output;

        public VariableValue(float initialValue) {
            this.output = initialValue;
        }

        public void setValue(float newValue) {
            this.output = newValue;
        }

        @Override
        public float apply(float input) {
            return output;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(output);
        }

        @Override
        public boolean equals(Object o) {
            return this == o || o instanceof VariableValue other && output == other.output;
        }
    }

    /** A parameter of the animation file or of the mod, looked up when it is first asked. */
    public static final class ParameterValue implements ITimeValue, legacyconnector.v1_12_2.net.minecraft.util.IStringSerializable {
        private final String parameterName;
        private final java.util.function.Function<String, ITimeValue> valueResolver;
        private ITimeValue parameter;

        public ParameterValue(String parameterName, java.util.function.Function<String, ITimeValue> valueResolver) {
            this.parameterName = parameterName;
            this.valueResolver = valueResolver;
        }

        public String getName() {
            return parameterName;
        }

        @Override
        public float apply(float input) {
            return resolved().apply(input);
        }

        private ITimeValue resolved() {
            if (parameter == null) {
                if (valueResolver != null) parameter = valueResolver.apply(parameterName);
                if (parameter == null) throw new IllegalArgumentException("Couldn't resolve parameter value " + parameterName);
            }
            return parameter;
        }

        @Override
        public int hashCode() {
            return resolved().hashCode();
        }

        /** Two parameters are equal when what they stand for is, whatever their names. */
        @Override
        public boolean equals(Object o) {
            return this == o || o instanceof ParameterValue other && resolved().equals(other.resolved());
        }
    }

    /** {@code g(f(input))}. */
    public static final class CompositionValue implements ITimeValue {
        private final ITimeValue g, f;

        public CompositionValue(ITimeValue g, ITimeValue f) {
            this.g = g;
            this.f = f;
        }

        @Override
        public float apply(float input) {
            return g.apply(f.apply(input));
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(g, f);
        }

        @Override
        public boolean equals(Object o) {
            return this == o || o instanceof CompositionValue other && java.util.Objects.equals(g, other.g) && java.util.Objects.equals(f, other.f);
        }
    }

    /** Operators applied one after the other to the input; each has one argument, which is asked with the input too. */
    public static final class SimpleExprValue implements ITimeValue {
        private final String operators;
        private final java.util.List<ITimeValue> args;

        public SimpleExprValue(String operators, java.util.List<ITimeValue> args) {
            this.operators = operators;
            this.args = args;
        }

        public SimpleExprValue(String operators, com.google.common.collect.ImmutableList<ITimeValue> args) {
            this(operators, (java.util.List<ITimeValue>) args);
        }

        @Override
        public float apply(float input) {
            float ret = input;
            for (int i = 0; i < operators.length() && i < args.size(); i++) {
                float arg = args.get(i).apply(input);
                switch (operators.charAt(i)) {
                    case '+' -> ret += arg;
                    case '-' -> ret -= arg;
                    case '*' -> ret *= arg;
                    case '/' -> ret /= arg;
                    case 'm' -> ret = Math.min(ret, arg);
                    case 'M' -> ret = Math.max(ret, arg);
                    case 'r' -> ret = (float) Math.floor(ret / arg) * arg;
                    case 'R' -> ret = (float) Math.ceil(ret / arg) * arg;
                    case 'f' -> ret -= (float) Math.floor(ret / arg) * arg;
                    case 'F' -> ret = (float) Math.ceil(ret / arg) * arg - ret;
                    default -> {
                    }
                }
            }
            return ret;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(operators, args);
        }

        @Override
        public boolean equals(Object o) {
            return this == o || o instanceof SimpleExprValue other && java.util.Objects.equals(operators, other.operators) && java.util.Objects.equals(args, other.args);
        }
    }
}
