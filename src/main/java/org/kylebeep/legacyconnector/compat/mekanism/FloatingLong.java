package org.kylebeep.legacyconnector.compat.mekanism;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Mekanism 10.4's {@code FloatingLong}, the number its energy was counted in: an unsigned long with four decimals. 10.7 counts whole joules in a long and has no
 * such type, so a 1.20.1 mod keeps calculating with this one ({@link EnergyCompat} meets the long at the library's own calls). A port of the original, with its
 * results, roundings included (MIT, see {@code THIRD_PARTY_NOTICES.md}). The {@code ...Equal(s)} methods change the number itself unless it is a constant.
 */
public class FloatingLong extends Number implements Comparable<FloatingLong> {
    private static final long serialVersionUID = 1L;
    private static final DecimalFormat FORMAT = new DecimalFormat("0.0000", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
    private static final int DIGITS = 4;
    private static final short MAX_DECIMAL = 9999;
    private static final short UNIT = 10000;
    /** Longs up to here can be multiplied by {@link #UNIT} twice. */
    private static final long MAX_LONG_SHIFT = Long.divideUnsigned(Long.divideUnsigned(-1L, UNIT), UNIT);

    public static final FloatingLong ZERO = createConst(0L);
    public static final FloatingLong ONE = createConst(1L);
    public static final FloatingLong MAX_VALUE = createConst(-1L, MAX_DECIMAL);
    private static final double MAX_AS_DOUBLE = Double.parseDouble(MAX_VALUE.toString());

    private final boolean constant;
    private long value;
    private short decimal;

    private FloatingLong(long value, short decimal, boolean constant) {
        this.value = value;
        this.decimal = decimal;
        this.constant = constant;
    }

    public static FloatingLong create(double value) {
        if (value > MAX_AS_DOUBLE) return MAX_VALUE;
        return value < 0 ? ZERO : create((long) value, decimalOf(value));
    }

    public static FloatingLong create(long value) {
        return new FloatingLong(value, (short) 0, false);
    }

    public static FloatingLong create(long value, short decimal) {
        return new FloatingLong(value, clamp(decimal), false);
    }

    public static FloatingLong createConst(double value) {
        if (value > MAX_AS_DOUBLE) return MAX_VALUE;
        return value < 0 ? ZERO : createConst((long) value, decimalOf(value));
    }

    public static FloatingLong createConst(long value) {
        return new FloatingLong(value, (short) 0, true);
    }

    public static FloatingLong createConst(long value, short decimal) {
        return new FloatingLong(value, clamp(decimal), true);
    }

    public static FloatingLong readFromBuffer(FriendlyByteBuf buffer) {
        return create(buffer.readVarLong(), buffer.readShort());
    }

    public void writeToBuffer(FriendlyByteBuf buffer) {
        buffer.writeVarLong(value);
        buffer.writeShort(decimal);
    }

    private static short decimalOf(double value) {
        String text;
        synchronized (FORMAT) { // the original shares its format between threads unguarded
            text = FORMAT.format(value);
        }
        return parseDecimal(text, text.indexOf('.'));
    }

    private static short clamp(short decimal) {
        return decimal < 0 ? 0 : decimal > MAX_DECIMAL ? MAX_DECIMAL : decimal;
    }

    public long getValue() {
        return value;
    }

    public short getDecimal() {
        return decimal;
    }

    private FloatingLong set(long value, short decimal) {
        if (constant) return create(value, decimal);
        this.value = value;
        this.decimal = clamp(decimal);
        return this;
    }

    private FloatingLong setZero() {
        return constant ? ZERO : set(0, (short) 0);
    }

    private FloatingLong setMax() {
        return constant ? MAX_VALUE : set(-1L, MAX_DECIMAL);
    }

    public boolean isZero() {
        return value == 0 && decimal <= 0;
    }

    public FloatingLong copy() {
        return new FloatingLong(value, decimal, false);
    }

    public FloatingLong copyAsConst() {
        return constant ? this : new FloatingLong(value, decimal, true);
    }

    public FloatingLong plusEqual(FloatingLong toAdd) {
        return plusEqual(toAdd.value, toAdd.decimal);
    }

    private FloatingLong plusEqual(long addValue, short addDecimal) {
        if (addDecimal == 0) return plusEqual(addValue);
        if (value < 0 && addValue < 0 || (value < 0 || addValue < 0) && value + addValue >= 0) return setMax();
        long sum = value + addValue;
        short decimals = (short) (decimal + addDecimal);
        if (decimals > MAX_DECIMAL) {
            if (sum == -1L) {
                decimals = MAX_DECIMAL;
            } else {
                decimals = (short) (decimals - UNIT);
                sum++;
            }
        }
        return set(sum, decimals);
    }

    public FloatingLong plusEqual(long toAdd) {
        if (toAdd == 0) return this;
        if (value < 0 && toAdd < 0 || (value < 0 || toAdd < 0) && value + toAdd >= 0) return setMax();
        return set(value + toAdd, decimal);
    }

    public FloatingLong minusEqual(FloatingLong toSubtract) {
        if (toSubtract.isZero() || isZero()) return this;
        if (toSubtract.greaterOrEqual(this)) return setZero();
        long rest = value - toSubtract.value;
        short decimals = (short) (decimal - toSubtract.decimal);
        if (decimals < 0) {
            decimals = (short) (decimals + UNIT);
            rest--;
        }
        return set(rest, decimals);
    }

    public FloatingLong minusEqual(long toSubtract) {
        if (toSubtract == 0 || isZero()) return this;
        int compared = Long.compareUnsigned(value, toSubtract);
        return compared < 0 || compared == 0 && decimal == 0 ? setZero() : set(value - toSubtract, decimal);
    }

    public FloatingLong timesEqual(FloatingLong toMultiply) {
        if (isZero() || toMultiply.equals(ONE)) return this;
        if (toMultiply.isZero()) return setZero();
        if (equals(ONE)) return set(toMultiply.value, toMultiply.decimal);
        if (overflows(value, toMultiply.value)) return setMax();
        FloatingLong product = longByDecimal(value, toMultiply.decimal);
        product = product.plusEqual(value * toMultiply.value);
        product = plusLongByDecimal(product, toMultiply.value, decimal);
        product = product.plusEqual(0, clamp((short) ((long) decimal * toMultiply.decimal / UNIT)));
        return constant ? product : set(product.value, product.decimal);
    }

    public FloatingLong timesEqual(long toMultiply) {
        if (toMultiply == 1 || isZero()) return this;
        if (toMultiply == 0) return setZero();
        if (equals(ONE)) return set(toMultiply, (short) 0);
        if (overflows(value, toMultiply)) return setMax();
        FloatingLong product = longByDecimal(toMultiply, decimal);
        product = product.plusEqual(value * toMultiply);
        return constant ? product : set(product.value, product.decimal);
    }

    public FloatingLong divideEquals(FloatingLong toDivide) {
        if (toDivide.isZero()) throw new ArithmeticException("Division by zero");
        if (isZero() || toDivide.equals(ONE)) return this;
        if (toDivide.decimal == 0) return divideEquals(toDivide.value);
        BigDecimal quotient = new BigDecimal(toString()).divide(new BigDecimal(toDivide.toString()), DIGITS, RoundingMode.HALF_UP);
        String text = quotient.toPlainString();
        return set(quotient.longValue(), parseDecimal(text, text.indexOf('.')));
    }

    public FloatingLong divideEquals(long toDivide) {
        if (toDivide == 0) throw new ArithmeticException("Division by zero");
        if (isZero() || toDivide == 1) return this;
        long whole = Long.divideUnsigned(value, toDivide);
        long rest = Long.remainderUnsigned(value, toDivide);
        long decimals; // with a fifth digit, for the rounding
        if (Long.compareUnsigned(rest, MAX_LONG_SHIFT / 10) >= 0) {
            decimals = Long.divideUnsigned(rest, Long.divideUnsigned(toDivide, UNIT * 10L));
        } else {
            decimals = Long.divideUnsigned(rest * UNIT * 10L, toDivide) + Long.divideUnsigned(decimal * 10L, toDivide);
        }
        if (Long.remainderUnsigned(decimals, 10) >= 5) {
            decimals += 10;
            if (decimals >= UNIT * 10L) {
                whole++;
                decimals -= UNIT * 10L;
            }
        }
        return set(whole, (short) (decimals / 10));
    }

    public long divideToUnsignedLong(FloatingLong toDivide) {
        if (toDivide.isZero()) throw new ArithmeticException("Division by zero");
        if (toDivide.equals(ONE)) return value;
        if (smallerThan(toDivide)) return 0;
        if (toDivide.greaterThan(ONE)) {
            if (Long.compareUnsigned(toDivide.value, MAX_LONG_SHIFT) <= 0) {
                long div = toDivide.value * UNIT + toDivide.decimal;
                return Long.divideUnsigned(value, div) * UNIT + Long.divideUnsigned(Long.remainderUnsigned(value, div) * UNIT, div);
            }
            if (Long.compareUnsigned(toDivide.value, Long.divideUnsigned(-1L, 2) + 1) >= 0) return 1;
            long q = Long.divideUnsigned(value, toDivide.value);
            return q != Long.divideUnsigned(value, toDivide.value + 1)
                    && toDivide.value * q + Long.divideUnsigned(toDivide.decimal * q, MAX_DECIMAL) > value ? q - 1 : q;
        }
        long decimals = (long) decimal * MAX_DECIMAL / toDivide.decimal;
        if (Long.compareUnsigned(value, MAX_LONG_SHIFT) >= 0) {
            return Long.divideUnsigned(value, toDivide.decimal) * MAX_DECIMAL
                    + Long.divideUnsigned(Long.remainderUnsigned(value, toDivide.decimal) * MAX_DECIMAL, toDivide.decimal) + decimals;
        }
        return Long.divideUnsigned(value * MAX_DECIMAL, toDivide.decimal) + decimals;
    }

    public long divideToLong(FloatingLong toDivide) {
        long q = divideToUnsignedLong(toDivide);
        return q < 0 ? Long.MAX_VALUE : q;
    }

    public int divideToInt(FloatingLong toDivide) {
        return (int) Math.min(divideToLong(toDivide), Integer.MAX_VALUE);
    }

    public FloatingLong add(FloatingLong toAdd) {
        return copy().plusEqual(toAdd);
    }

    public FloatingLong add(long toAdd) {
        return copy().plusEqual(toAdd);
    }

    public FloatingLong add(double toAdd) {
        return add(create(positive(toAdd, "Addition")));
    }

    public FloatingLong subtract(FloatingLong toSubtract) {
        return copy().minusEqual(toSubtract);
    }

    public FloatingLong subtract(long toSubtract) {
        return copy().minusEqual(toSubtract);
    }

    public FloatingLong subtract(double toSubtract) {
        return subtract(create(positive(toSubtract, "Subtraction")));
    }

    public FloatingLong multiply(FloatingLong toMultiply) {
        return copy().timesEqual(toMultiply);
    }

    public FloatingLong multiply(long toMultiply) {
        return copy().timesEqual(toMultiply);
    }

    public FloatingLong multiply(double toMultiply) {
        return multiply(createConst(positive(toMultiply, "Multiply")));
    }

    public FloatingLong divide(FloatingLong toDivide) {
        return copy().divideEquals(toDivide);
    }

    public FloatingLong divide(long toDivide) {
        return copy().divideEquals(toDivide);
    }

    public FloatingLong divide(double toDivide) {
        return divide(create(positive(toDivide, "Division")));
    }

    private static double positive(double d, String what) {
        if (d < 0) throw new IllegalArgumentException(what + " called with negative number, this is not supported. FloatingLongs are always positive.");
        return d;
    }

    public double divideToLevel(FloatingLong toDivide) {
        return toDivide.isZero() || greaterThan(toDivide) ? 1 : divide(toDivide).doubleValue();
    }

    public FloatingLong max(FloatingLong other) {
        return smallerThan(other) ? other : this;
    }

    public FloatingLong min(FloatingLong other) {
        return greaterThan(other) ? other : this;
    }

    public FloatingLong ceil() {
        return decimal == 0 ? this : new FloatingLong(value == -1L ? value : value + 1, (short) 0, false);
    }

    public FloatingLong ceilSelf() {
        return decimal == 0 ? this : set(value == -1L ? value : value + 1, (short) 0);
    }

    public FloatingLong floor() {
        return decimal == 0 ? this : new FloatingLong(value, (short) 0, false);
    }

    public FloatingLong floorSelf() {
        return decimal == 0 ? this : set(value, (short) 0);
    }

    public boolean smallerThan(FloatingLong toCompare) {
        return compareTo(toCompare) < 0;
    }

    public boolean smallerOrEqual(FloatingLong toCompare) {
        return compareTo(toCompare) <= 0;
    }

    public boolean greaterThan(FloatingLong toCompare) {
        return compareTo(toCompare) > 0;
    }

    public boolean greaterOrEqual(FloatingLong toCompare) {
        return compareTo(toCompare) >= 0;
    }

    @Override
    public int compareTo(FloatingLong toCompare) {
        int compared = Long.compareUnsigned(value, toCompare.value);
        // 2: only the decimals differ
        return compared != 0 ? compared : 2 * Integer.signum(decimal - toCompare.decimal);
    }

    public boolean equals(FloatingLong other) {
        return value == other.value && decimal == other.decimal;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof FloatingLong other && equals(other);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value, decimal);
    }

    @Override
    public byte byteValue() {
        return (byte) Math.min(intValue(), Byte.MAX_VALUE);
    }

    @Override
    public short shortValue() {
        return (short) Math.min(intValue(), Short.MAX_VALUE);
    }

    @Override
    public int intValue() {
        return value >= 0 && value <= Integer.MAX_VALUE ? (int) value : Integer.MAX_VALUE;
    }

    @Override
    public long longValue() {
        return value < 0 ? Long.MAX_VALUE : value;
    }

    @Override
    public float floatValue() {
        float whole = (float) (value & Long.MAX_VALUE);
        if (value < 0) whole += 9.223372E18F;
        return whole + decimal / (float) UNIT;
    }

    @Override
    public double doubleValue() {
        double whole = value & Long.MAX_VALUE;
        if (value < 0) whole += 9.223372E18F;
        return whole + decimal / (double) UNIT;
    }

    public FloatingLong absDifference(FloatingLong other) {
        return greaterThan(other) ? subtract(other) : add(other); // the original's own answer for a smaller number
    }

    @Override
    public String toString() {
        return toString(DIGITS);
    }

    public String toString(int decimalPlaces) {
        String whole = Long.toUnsignedString(value);
        if (decimal == 0) return whole;
        String decimals = "0".repeat(Math.max(0, DIGITS - Short.toString(decimal).length())) + decimal;
        return whole + "." + decimals.substring(0, Math.min(decimalPlaces, DIGITS));
    }

    public static FloatingLong parseFloatingLong(String string) {
        return parseFloatingLong(string, false);
    }

    public static FloatingLong parseFloatingLong(String string, boolean isConstant) {
        int dot = string.indexOf('.');
        long value = Long.parseUnsignedLong(dot == -1 ? string : string.substring(0, dot));
        short decimal = parseDecimal(string, dot);
        return isConstant ? createConst(value, decimal) : create(value, decimal);
    }

    private static short parseDecimal(String string, int dot) {
        if (dot == -1) return 0;
        String decimals = string.substring(dot + 1);
        int n = decimals.length();
        return Short.parseShort(n < DIGITS ? decimals + "0".repeat(DIGITS - n) : decimals.substring(0, DIGITS));
    }

    private static boolean overflows(long a, long b) {
        return a != 0 && b != 0 && Long.compareUnsigned(b, Long.divideUnsigned(-1L, a)) > 0;
    }

    private static FloatingLong longByDecimal(long value, short decimal) {
        if (value == 0 || decimal == 0) return ZERO;
        if (Long.compareUnsigned(value, Long.divideUnsigned(-1L, UNIT)) > 0) {
            return create(Long.divideUnsigned(value, UNIT) * decimal, (short) (value % UNIT * decimal));
        }
        return new FloatingLong(Long.divideUnsigned(value * decimal, UNIT), (short) (value * decimal % UNIT), false);
    }

    private static FloatingLong plusLongByDecimal(FloatingLong base, long value, short decimal) {
        if (value == 0 || decimal == 0) return base;
        if (Long.compareUnsigned(value, Long.divideUnsigned(-1L, UNIT)) > 0) {
            return base.plusEqual(Long.divideUnsigned(value, UNIT) * decimal, clamp((short) (value % UNIT * decimal)));
        }
        return base.plusEqual(Long.divideUnsigned(value * decimal, UNIT), (short) (value * decimal % UNIT));
    }
}
