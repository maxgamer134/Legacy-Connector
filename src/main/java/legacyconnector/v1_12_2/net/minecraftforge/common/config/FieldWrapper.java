package legacyconnector.v1_12_2.net.minecraftforge.common.config;

import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Forge's adapter between {@code @Config} fields and config properties: mods that keep config classes of their own walk them with it, and
 * so does {@link ConfigManager}.
 */
public abstract class FieldWrapper implements IFieldWrapper {
    private static final java.util.Set<Class<?>> SIMPLE = TypeAdapters.mcc$types();

    protected String category;
    protected String name;
    protected Field field;
    protected Object instance;

    /** For the layer's older shape of this class, which had no field to wrap. */
    @Deprecated
    public FieldWrapper() {
    }

    public FieldWrapper(String category, Field field, Object instance) {
        this.instance = instance;
        this.field = field;
        this.category = category;
        this.name = field.isAnnotationPresent(Config.Name.class) ? field.getAnnotation(Config.Name.class).value() : field.getName();
        field.setAccessible(true);
    }

    /** Whether a field is a value the config stores itself (simple values, enums and string-keyed maps; anything else is a sub-category). */
    public static boolean hasWrapperFor(Field field) {
        Class<?> t = field.getType();
        return SIMPLE.contains(t) || Enum.class.isAssignableFrom(t) || Map.class.isAssignableFrom(t);
    }

    /** The wrapper of a field in a category; {@code instance} is the object that holds it (null for a static field). */
    public static IFieldWrapper get(Object instance, Field field, String category) {
        Class<?> t = field.getType();
        if (TypeAdapters.mcc$forType(t) != null) return new PrimitiveWrapper(category, field, instance);
        if (Enum.class.isAssignableFrom(t)) return new EnumWrapper(category, field, instance);
        if (Map.class.isAssignableFrom(t)) return new MapWrapper(category, field, instance);
        if (t.getSuperclass() == Object.class) throw new RuntimeException("Objects should not be handled by field wrappers");
        throw new IllegalArgumentException(String.format("Fields of type '%s' are not supported!", t.getCanonicalName()));
    }

    /** A key and value that do not change. */
    public static class BeanEntry<K, V> implements Map.Entry<K, V> {
        private final K key;
        private final V value;

        public BeanEntry(K key, V value) {
            this.key = key;
            this.value = value;
        }

        @Override
        public K getKey() {
            return key;
        }

        @Override
        public V getValue() {
            return value;
        }

        @Override
        public V setValue(V value) {
            throw new UnsupportedOperationException("This is a static bean.");
        }
    }

    private static Object read(Field field, Object instance) {
        try {
            return field.get(instance);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    private static void write(Field field, Object instance, Object value) {
        try {
            field.set(instance, value);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    /** A field with one value under one key. */
    private abstract static class SingleValueFieldWrapper extends FieldWrapper {
        private SingleValueFieldWrapper(String category, Field field, Object instance) {
            super(category, field, instance);
        }

        @Override
        public String[] getKeys() {
            return new String[] {category + "." + name};
        }

        @Override
        public boolean hasKey(String key) {
            return (category + "." + name).equals(key);
        }

        @Override
        public boolean handlesKey(String key) {
            return hasKey(key);
        }

        @Override
        public void setupConfiguration(Configuration cfg, String desc, String langKey, boolean requiresMcRestart, boolean requiresWorldRestart) {
            setupConfiguration(cfg, desc, langKey, requiresMcRestart, requiresWorldRestart, false);
        }

        /** The property must be in the category already. */
        @Override
        public void setupConfiguration(Configuration cfg, String desc, String langKey, boolean requiresMcRestart, boolean requiresWorldRestart, boolean hasSlidingControl) {
            Property prop = cfg.getCategory(category).get(name);
            prop.setComment(desc);
            prop.setLanguageKey(langKey);
            prop.setRequiresMcRestart(requiresMcRestart);
            prop.setRequiresWorldRestart(requiresWorldRestart);
            prop.setHasSlidingControl(hasSlidingControl);
        }

        @Override
        public String getCategory() {
            return category;
        }
    }

    private static class PrimitiveWrapper extends SingleValueFieldWrapper {
        private PrimitiveWrapper(String category, Field field, Object instance) {
            super(category, field, instance);
        }

        @Override
        public ITypeAdapter getTypeAdapter() {
            return TypeAdapters.mcc$forType(field.getType());
        }

        @Override
        public Object getValue(String key) {
            if (!hasKey(key)) throw new IllegalArgumentException("Unknown key!");
            return read(field, instance);
        }

        @Override
        public void setValue(String key, Object value) {
            if (!hasKey(key)) throw new IllegalArgumentException("Unknown key: " + key);
            write(field, instance, value);
        }

        @Override
        public void setupConfiguration(Configuration cfg, String desc, String langKey, boolean requiresMcRestart, boolean requiresWorldRestart, boolean hasSlidingControl) {
            super.setupConfiguration(cfg, desc, langKey, requiresMcRestart, requiresWorldRestart, hasSlidingControl);
            Property prop = cfg.getCategory(category).get(name);
            Config.RangeInt whole = field.getAnnotation(Config.RangeInt.class);
            if (whole != null) {
                prop.setMinValue(whole.min());
                prop.setMaxValue(whole.max());
                prop.setComment(range(desc, "Min: " + whole.min(), "Max: " + whole.max()));
                prop.setHasSlidingControl(hasSlidingControl);
            }
            Config.RangeDouble fraction = field.getAnnotation(Config.RangeDouble.class);
            if (fraction != null) {
                prop.setMinValue(fraction.min());
                prop.setMaxValue(fraction.max());
                prop.setComment(range(desc, "Min: " + fraction.min(), "Max: " + fraction.max()));
                prop.setHasSlidingControl(hasSlidingControl);
            }
        }

        private static String range(String desc, String min, String max) {
            return desc == null ? min + "\n" + max : desc + "\n" + min + "\n" + max;
        }
    }

    /** An enum is stored as its constant's name. */
    private static class EnumWrapper extends SingleValueFieldWrapper {
        private EnumWrapper(String category, Field field, Object instance) {
            super(category, field, instance);
        }

        @Override
        public ITypeAdapter getTypeAdapter() {
            return TypeAdapters.Str;
        }

        @Override
        public Object getValue(String key) {
            if (!hasKey(key)) throw new IllegalArgumentException("Unsupported Key!");
            return ((Enum<?>) read(field, instance)).name();
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void setValue(String key, Object value) {
            if (!hasKey(key)) throw new IllegalArgumentException("Unsupported Key!");
            write(field, instance, Enum.valueOf((Class) field.getType(), (String) value));
        }

        @Override
        public void setupConfiguration(Configuration cfg, String desc, String langKey, boolean requiresMcRestart, boolean requiresWorldRestart, boolean hasSlidingControl) {
            super.setupConfiguration(cfg, desc, langKey, requiresMcRestart, requiresWorldRestart, hasSlidingControl);
            Property prop = cfg.getCategory(category).get(name);
            Object[] constants = field.getType().getEnumConstants();
            String[] names = new String[constants.length], shown = new String[constants.length];
            for (int i = 0; i < constants.length; i++) {
                names[i] = ((Enum<?>) constants[i]).name();
                shown[i] = constants[i].toString();
            }
            prop.setValidationPattern(Pattern.compile(String.join("|", names)));
            prop.setValidValues(names);
            prop.setValidValuesDisplay(shown);
            String valid = "Valid values:\n" + String.join("\n", names);
            prop.setComment(desc == null ? valid : desc + "\n" + valid);
        }
    }

    /** A map with text keys: a category of its own, with one property per entry. */
    private static class MapWrapper extends FieldWrapper {
        private final Map<String, Object> theMap;
        private final String baseName;
        private final ITypeAdapter adapter;

        @SuppressWarnings("unchecked")
        private MapWrapper(String category, Field field, Object instance) {
            super(category, field, instance);
            this.baseName = category == null ? "" : getCategory() + ".";
            this.theMap = (Map<String, Object>) read(field, instance);
            Type valueType = ((ParameterizedType) field.getGenericType()).getActualTypeArguments()[1];
            ITypeAdapter found = TypeAdapters.mcc$forType(valueType);
            if (found == null && valueType instanceof GenericArrayType array && array.getGenericComponentType() instanceof Class<?> element) {
                found = TypeAdapters.mcc$forType(element.arrayType());
            }
            if (valueType instanceof Class<?> c && Enum.class.isAssignableFrom(c)) found = TypeAdapters.Str;
            if (found == null) {
                throw new IllegalArgumentException(String.format("The map '%s' of class '%s' has target values which are neither primitive nor an enum!",
                        field.getName(), field.getDeclaringClass().getCanonicalName()));
            }
            this.adapter = found;
        }

        @Override
        public ITypeAdapter getTypeAdapter() {
            return adapter;
        }

        @Override
        public String[] getKeys() {
            return theMap.keySet().stream().map(key -> baseName + key).toArray(String[]::new);
        }

        @Override
        public Object getValue(String key) {
            return theMap.get(suffix(key));
        }

        @Override
        public void setValue(String key, Object value) {
            theMap.put(suffix(key), value);
        }

        @Override
        public boolean hasKey(String key) {
            return theMap.containsKey(suffix(key));
        }

        @Override
        public boolean handlesKey(String key) {
            return key != null && key.startsWith(baseName);
        }

        @Override
        public void setupConfiguration(Configuration cfg, String desc, String langKey, boolean requiresMcRestart, boolean requiresWorldRestart) {
            ConfigCategory own = cfg.getCategory(getCategory());
            own.setComment(desc);
            own.setLanguageKey(langKey);
            own.setRequiresMcRestart(requiresMcRestart);
            own.setRequiresWorldRestart(requiresWorldRestart);
        }

        @Override
        public String getCategory() {
            return category == null ? "" : category + "." + name.toLowerCase(Locale.ENGLISH);
        }

        private String suffix(String key) {
            return org.apache.commons.lang3.StringUtils.replaceOnce(key, baseName, "");
        }
    }
}
