package legacyconnector.v1_7_10.net.minecraftforge.common.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Property {
    public enum Type {
        STRING, INTEGER, BOOLEAN, DOUBLE, COLOR, MOD_ID;

        private static final Type[] VALUES = {STRING, INTEGER, BOOLEAN, DOUBLE, COLOR, MOD_ID};

        public static Type tryParse(char id) {
            for (Type t : VALUES) if (t.getID() == id) return t;
            return STRING;
        }

        public char getID() {
            return name().charAt(0);
        }
    }

    private String name;
    private String value;
    private String defaultValue;
    public String comment;
    private String[] values;
    private String[] defaultValues;
    private String[] validValues;
    private String langKey;
    private String minValue;
    private String maxValue;
    private boolean requiresWorldRestart;
    private boolean showInGui = true;
    private boolean requiresMcRestart;
    private final boolean isList;
    private boolean isListLengthFixed;
    private int maxListLength = -1;
    private final Type type;
    private boolean changed;
    private boolean wasRead;

    public Property(String name, String value, Type type) {
        this(name, value, type, false, new String[0], name);
    }

    public Property(String name, String value, Type type, boolean read) {
        this(name, value, type, read, new String[0], name);
    }

    public Property(String name, String value, Type type, String[] validValues) {
        this(name, value, type, false, validValues, name);
    }

    public Property(String name, String value, Type type, String langKey) {
        this(name, value, type, false, new String[0], langKey);
    }

    /** Forge: a single value with its valid values and language key. */
    public Property(String name, String value, Type type, String[] validValues, String langKey) {
        this(name, value, type, false, validValues, langKey);
    }

    /** Forge: a list with its language key. */
    public Property(String name, String[] values, Type type, String langKey) {
        this(name, values, type, false, new String[0], langKey);
    }

    /** Forge: a list with its valid values and language key. */
    public Property(String name, String[] values, Type type, String[] validValues, String langKey) {
        this(name, values, type, false, validValues, langKey);
    }

    /** Whether the current value (or every value of a list) matches the validation pattern; true when there is none. */
    public boolean isValid() {
        if (validationPattern == null) return true;
        if (isList) {
            for (String v : values) if (v == null || !validationPattern.matcher(v).matches()) return false;
            return true;
        }
        return value != null && validationPattern.matcher(value).matches();
    }

    Property(String name, String value, Type type, boolean read, String[] validValues, String langKey) {
        setName(name);
        this.value = value;
        this.values = new String[0];
        this.type = type;
        this.wasRead = read;
        this.isList = false;
        this.defaultValue = value;
        this.defaultValues = new String[0];
        this.validValues = validValues;
        this.langKey = langKey;
        this.minValue = String.valueOf(Integer.MIN_VALUE);
        this.maxValue = String.valueOf(Integer.MAX_VALUE);
        this.comment = "";
    }

    public Property(String name, String[] values, Type type) {
        this(name, values, type, false);
    }

    public Property(String name, String[] values, Type type, boolean read) {
        this(name, values, type, read, new String[0], name);
    }

    Property(String name, String[] values, Type type, boolean read, String[] validValues, String langKey) {
        setName(name);
        this.type = type;
        this.value = "";
        this.values = Arrays.copyOf(values, values.length);
        this.wasRead = read;
        this.isList = true;
        this.defaultValue = listed(values);
        this.defaultValues = Arrays.copyOf(values, values.length);
        this.validValues = validValues;
        this.langKey = langKey;
        this.minValue = String.valueOf(Integer.MIN_VALUE);
        this.maxValue = String.valueOf(Integer.MAX_VALUE);
        this.comment = "";
    }

    /** What {@code getDefault} says of a list. */
    private static String listed(String[] values) {
        return Arrays.stream(values).map(v -> "[" + v + "]").collect(java.util.stream.Collectors.joining(", "));
    }

    public boolean isDefault() {
        if (isBooleanList() || isIntList() || isDoubleList()) {
            if (values.length != defaultValues.length) return false;
            for (int i = 0; i < values.length; i++) if (!same(values[i], defaultValues[i])) return false;
            return true;
        }
        if (isList) return Arrays.equals(values, defaultValues);
        boolean read = type == Type.BOOLEAN && isBooleanValue() || type == Type.INTEGER && isIntValue() || type == Type.DOUBLE && isDoubleValue();
        return read ? same(value, defaultValue) : value.equals(defaultValue);
    }

    /** By what the text says, as Forge compared them: 1 is the default 1.0, TRUE is true, and NaN is not itself. */
    private boolean same(String a, String b) {
        return switch (type) {
            case BOOLEAN -> Boolean.parseBoolean(a) == Boolean.parseBoolean(b);
            case INTEGER -> Integer.parseInt(a) == Integer.parseInt(b);
            default -> Double.parseDouble(a) == Double.parseDouble(b);
        };
    }

    public Property setToDefault() {
        value = defaultValue;
        values = Arrays.copyOf(defaultValues, defaultValues.length);
        changed = true;
        return this;
    }

    public String getDefault() {
        return defaultValue;
    }

    public String[] getDefaults() {
        return Arrays.copyOf(defaultValues, defaultValues.length);
    }

    public Property setRequiresWorldRestart(boolean v) {
        requiresWorldRestart = v;
        return this;
    }

    public boolean requiresWorldRestart() {
        return requiresWorldRestart;
    }

    public Property setShowInGui(boolean v) {
        showInGui = v;
        return this;
    }

    public boolean showInGui() {
        return showInGui;
    }

    public Property setRequiresMcRestart(boolean v) {
        requiresMcRestart = v;
        return this;
    }

    public boolean requiresMcRestart() {
        return requiresMcRestart;
    }

    public Property setMaxListLength(int max) {
        maxListLength = max;
        return this;
    }

    public int getMaxListLength() {
        return maxListLength;
    }

    public Property setIsListLengthFixed(boolean fixed) {
        isListLengthFixed = fixed;
        return this;
    }

    public boolean isListLengthFixed() {
        return isListLengthFixed;
    }

    public Property setLanguageKey(String key) {
        langKey = key;
        return this;
    }

    public String getLanguageKey() {
        return langKey;
    }

    public Property setDefaultValue(String v) {
        defaultValue = v;
        return this;
    }

    public Property setDefaultValues(String[] v) {
        defaultValues = v == null ? new String[0] : Arrays.copyOf(v, v.length); // (a mod may pass no defaults)
        defaultValue = listed(defaultValues);
        return this;
    }

    public Property setDefaultValues(int[] v) {
        return setDefaultValues(v == null ? null : Arrays.stream(v).mapToObj(Integer::toString).toArray(String[]::new));
    }

    public Property setDefaultValues(double[] v) {
        return setDefaultValues(v == null ? null : Arrays.stream(v).mapToObj(Double::toString).toArray(String[]::new));
    }

    public Property setDefaultValues(boolean[] v) {
        String[] s = new String[v == null ? 0 : v.length];
        for (int i = 0; i < s.length; i++) s[i] = Boolean.toString(v[i]);
        return setDefaultValues(s);
    }

    public Property setDefaultValue(int v) {
        return setDefaultValue(Integer.toString(v));
    }

    public Property setDefaultValue(boolean v) {
        return setDefaultValue(Boolean.toString(v));
    }

    public Property setDefaultValue(double v) {
        return setDefaultValue(Double.toString(v));
    }

    public Property setMinValue(int v) {
        minValue = Integer.toString(v);
        return this;
    }

    public Property setMaxValue(int v) {
        maxValue = Integer.toString(v);
        return this;
    }

    public Property setMinValue(double v) {
        minValue = Double.toString(v);
        return this;
    }

    public Property setMaxValue(double v) {
        maxValue = Double.toString(v);
        return this;
    }

    public String getMinValue() {
        return minValue;
    }

    public String getMaxValue() {
        return maxValue;
    }

    public Property setValidValues(String[] v) {
        validValues = v;
        return this;
    }

    public String[] getValidValues() {
        return validValues;
    }

    public String getString() {
        return value;
    }

    /** The value, else the default; an exception when neither is a number. */
    public int getInt() {
        return isIntValue() ? Integer.parseInt(value) : Integer.parseInt(defaultValue);
    }

    public int getInt(int fallback) {
        return isIntValue() ? Integer.parseInt(value) : fallback;
    }

    public boolean isIntValue() {
        try {
            Integer.parseInt(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public boolean getBoolean(boolean fallback) {
        return isBooleanValue() ? Boolean.parseBoolean(value) : fallback;
    }

    public boolean getBoolean() {
        return getBoolean(Boolean.parseBoolean(defaultValue));
    }

    public boolean isBooleanValue() {
        return "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value);
    }

    public boolean isDoubleValue() {
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public double getDouble(double fallback) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** The value, else the default; an exception when neither is a number. */
    public double getDouble() {
        return isDoubleValue() ? Double.parseDouble(value) : Double.parseDouble(defaultValue);
    }

    public String[] getStringList() {
        return values;
    }

    public int[] getIntList() {
        List<Integer> out = new ArrayList<>();
        for (String s : values) {
            try {
                out.add(Integer.parseInt(s));
            } catch (NumberFormatException ignored) {
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    public boolean isIntList() {
        if (!isList || type != Type.INTEGER) return false;
        for (String s : values) {
            try {
                Integer.parseInt(s);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    public boolean[] getBooleanList() {
        boolean[] out = new boolean[values.length];
        for (int i = 0; i < values.length; i++) out[i] = Boolean.parseBoolean(values[i]);
        return out;
    }

    public boolean isBooleanList() {
        if (!isList || type != Type.BOOLEAN) return false;
        for (String s : values) if (!"true".equalsIgnoreCase(s) && !"false".equalsIgnoreCase(s)) return false;
        return true;
    }

    public double[] getDoubleList() {
        List<Double> out = new ArrayList<>();
        for (String s : values) {
            try {
                out.add(Double.parseDouble(s));
            } catch (NumberFormatException ignored) {
            }
        }
        return out.stream().mapToDouble(Double::doubleValue).toArray();
    }

    public boolean isDoubleList() {
        if (!isList || type != Type.DOUBLE) return false;
        for (String s : values) {
            try {
                Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean wasRead() {
        return wasRead;
    }

    public Type getType() {
        return type;
    }

    public boolean isList() {
        return isList;
    }

    public boolean hasChanged() {
        return changed;
    }

    void resetChangedState() {
        changed = false;
    }

    /** Sets the value (Forge 1.7.10 returns the property so calls can be chained). */
    public Property setValue(String v) {
        value = v;
        changed = true;
        return this;
    }

    public Property setValue(int v) {
        return setValue(Integer.toString(v));
    }

    public Property setValue(boolean v) {
        return setValue(Boolean.toString(v));
    }

    public Property setValue(double v) {
        return setValue(Double.toString(v));
    }

    public Property setValues(String[] v) {
        set(v);
        return this;
    }

    public Property setValues(int[] v) {
        set(v);
        return this;
    }

    public Property setValues(boolean[] v) {
        set(v);
        return this;
    }

    public Property setValues(double[] v) {
        set(v);
        return this;
    }

    public void set(String v) {
        setValue(v);
    }

    public void set(String[] v) {
        values = Arrays.copyOf(v, v.length);
        changed = true;
    }

    public void set(int v) {
        setValue(Integer.toString(v));
    }

    public void set(boolean v) {
        setValue(Boolean.toString(v));
    }

    public void set(double v) {
        setValue(Double.toString(v));
    }

    public void set(int[] v) {
        String[] s = new String[v.length];
        for (int i = 0; i < v.length; i++) s[i] = Integer.toString(v[i]);
        set(s);
    }

    public void set(boolean[] v) {
        String[] s = new String[v.length];
        for (int i = 0; i < v.length; i++) s[i] = Boolean.toString(v[i]);
        set(s);
    }

    public void set(double[] v) {
        String[] s = new String[v.length];
        for (int i = 0; i < v.length; i++) s[i] = Double.toString(v[i]);
        set(s);
    }

    void setValueRaw(String v) {
        value = v;
    }

    void setValuesRaw(String[] v) {
        values = v;
    }

    // ------------------------------------------------------------------ what the config screen (GuiConfig) uses to edit the value

    private java.util.regex.Pattern validationPattern;
    private Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiConfigEntries.IConfigEntry> configEntryClass;
    private Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiEditArrayEntries.IArrayEntry> arrayEntryClass;

    public Property setValidationPattern(java.util.regex.Pattern pattern) {
        this.validationPattern = pattern;
        return this;
    }

    public java.util.regex.Pattern getValidationPattern() {
        return validationPattern;
    }

    public Property setConfigEntryClass(Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiConfigEntries.IConfigEntry> clazz) {
        this.configEntryClass = clazz;
        return this;
    }

    public Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiConfigEntries.IConfigEntry> getConfigEntryClass() {
        return configEntryClass;
    }

    public Property setArrayEntryClass(Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiEditArrayEntries.IArrayEntry> clazz) {
        this.arrayEntryClass = clazz;
        return this;
    }

    public Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.client.config.GuiEditArrayEntries.IArrayEntry> getArrayEntryClass() {
        return arrayEntryClass;
    }

    /** Forge: a single value that was read or not, with its language key. */
    public Property(String name, String value, Type type, boolean read, String langKey) {
        this(name, value, type, read, new String[0], langKey);
    }
}
