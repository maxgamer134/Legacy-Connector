import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Asks Forge's own ForgeI18n (any version from 1.13.2 to 1.20.1) for the cases of src/test/resources/forge-texts.tsv; ForgeMessagesTest compares the layer's
 * formatter with the answers. Java 8 source, run per version with that version's universal jar, launcher (fmlloader), forgespi, commons-lang3, guava, log4j and
 * maven-artifact on the class path: java -cp ... ForgeTexts cases.tsv answers.txt. One answer per case line, in order.
 */
public final class ForgeTexts {
    public static void main(String[] a) throws Exception {
        Locale.setDefault(Locale.US);
        Class<?> forge = null;
        for (String n : new String[] {"common", "fmllegacy", "fml"}) {
            try {
                forge = Class.forName("net.minecraftforge." + n + ".ForgeI18n");
                break;
            } catch (ClassNotFoundException e) {
                // another version's package
            }
        }
        Map<String, String> texts = new HashMap<String, String>();
        List<String[]> cases = new ArrayList<String[]>();
        for (String line : Files.readAllLines(new File(a[0]).toPath(), StandardCharsets.UTF_8)) {
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            String[] c = line.split("\t", -1);
            if (c[0].equals("text")) texts.put(c[1], c[2].replace("\\n", "\n"));
            else cases.add(c);
        }
        for (Method m : forge.getMethods()) if (m.getName().equals("loadLanguageData")) m.invoke(null, texts);
        StringBuilder out = new StringBuilder();
        for (String[] c : cases) {
            String answer;
            try {
                Object r;
                if (c[0].equals("component")) r = component(c[1].replace("\\n", "\n"), args(c[2]));
                else if (c[0].equals("strip")) r = forge.getMethod("stripSpecialChars", String.class).invoke(null, c[1]);
                else r = forge.getMethod(c[0].equals("message") ? "parseMessage" : "parseFormat", String.class, Object[].class)
                        .invoke(null, c[1].equals("<null>") ? null : c[1].replace("\\n", "\n"), args(c[2]));
                answer = String.valueOf(r).replace("\n", "\\n");
            } catch (InvocationTargetException e) {
                Throwable t = e.getCause();
                answer = "!" + (t instanceof IllegalArgumentException ? IllegalArgumentException.class : t.getClass()).getName();
            } catch (NoSuchMethodException e) {
                answer = "-";
            }
            out.append(answer).append('\n');
        }
        Files.write(new File(a[1]).toPath(), out.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * What Forge's TextComponentMessageFormatHandler puts into a translatable text, "(left)" when it leaves the text to the game. Needs stand-ins for the few
     * text classes of the game it names, whose toString is their text.
     */
    private static Object component(String text, Object[] args) throws Exception {
        for (String n : new String[] {"internal", "fmllegacy", "fml"}) {
            Class<?> handler;
            try {
                handler = Class.forName("net.minecraftforge." + n + ".TextComponentMessageFormatHandler");
            } catch (ClassNotFoundException e) {
                continue;
            }
            for (Method m : handler.getMethods()) {
                if (!m.getName().equals("handle")) continue;
                final List<Object> parts = new ArrayList<Object>();
                Object sink = m.getParameterTypes()[1] == List.class ? parts : new java.util.function.Consumer<Object>() {
                    @Override
                    public void accept(Object part) {
                        parts.add(part);
                    }
                };
                int end = (Integer) m.invoke(null, m.getParameterTypes()[0].getConstructor().newInstance(), sink, args, text);
                if (end == 0 && parts.isEmpty()) return "(left)";
                if (end != text.length() || parts.size() != 1) throw new AssertionError(end + " " + parts);
                return parts.get(0);
            }
        }
        throw new ClassNotFoundException("TextComponentMessageFormatHandler");
    }

    private static Object[] args(String spec) throws Exception {
        if (spec.isEmpty()) return new Object[0];
        String[] parts = spec.split("\\|", -1);
        Object[] out = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = arg(parts[i]);
        return out;
    }

    private static Object arg(String p) throws Exception {
        if (p.equals("null")) return null;
        String v = p.substring(2);
        switch (p.charAt(0)) {
            case 'i': return Integer.valueOf(v);
            case 'd': return Double.valueOf(v);
            case 'z': return Boolean.valueOf(v);
            case 'x': return new IllegalStateException(v.isEmpty() ? null : v);
            case 'r': return Class.forName("org.apache.maven.artifact.versioning.VersionRange").getMethod("createFromVersionSpec", String.class).invoke(null, v);
            case 'm': return mod(v.substring(0, v.indexOf(':')), v.substring(v.indexOf(':') + 1));
            case 'b': return bound(v.substring(0, v.indexOf(':')), v.substring(v.indexOf(':') + 1));
            default: return v;
        }
    }

    private static Object mod(final String id, final String name) throws Exception {
        try {
            // up to 1.16.5 the format casts to the class
            Class<?> info = Class.forName("net.minecraftforge.fml.loading.moddiscovery.ModInfo");
            Field u = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            u.setAccessible(true);
            Object o = Class.forName("sun.misc.Unsafe").getMethod("allocateInstance", Class.class).invoke(u.get(null), info);
            set(info, o, "modId", id);
            set(info, o, "displayName", name);
            return o;
        } catch (Throwable e) {
            final Class<?> info = Class.forName("net.minecraftforge.forgespi.language.IModInfo");
            return Proxy.newProxyInstance(info.getClassLoader(), new Class<?>[] {info}, new InvocationHandler() {
                @Override
                public Object invoke(Object self, Method m, Object[] x) {
                    return m.getName().equals("getModId") ? id : m.getName().equals("getDisplayName") ? name : null;
                }
            });
        }
    }

    private static void set(Class<?> c, Object o, String field, Object value) throws Exception {
        Field f = c.getDeclaredField(field);
        f.setAccessible(true);
        f.set(o, value);
    }

    private static boolean registered;

    /** flag (a Boolean) and range (a VersionRange) are registered features, any other is unknown to Forge. */
    private static Object bound(String feature, String value) throws Exception {
        String features = "net.minecraftforge.forgespi.locating.ForgeFeature";
        Class<?> bound;
        try {
            bound = Class.forName(features + "$Bound");
            if (bound.getConstructors()[0].getParameterTypes().length != 3) return value;
            if (registered) return bound.getConstructors()[0].newInstance(feature, value, null);
            registered = true;
            Object both = null;
            for (Object o : Class.forName("net.minecraftforge.forgespi.language.IModInfo$DependencySide").getEnumConstants()) if (o.toString().equals("BOTH")) both = o;
            Object flag = Class.forName(features + "$BooleanFeatureTest").getConstructors()[0].newInstance(both, true);
            Object range = Class.forName(features + "$VersionFeatureTest").getMethod("forVersionString", both.getClass(), String.class).invoke(null, both, "1.0");
            Method register = Class.forName(features).getMethod("registerFeature", String.class, Class.forName(features + "$IFeatureTest"));
            register.invoke(null, "flag", flag);
            register.invoke(null, "range", range);
        } catch (ClassNotFoundException e) {
            return value; // no such format in these versions either
        }
        return bound.getConstructors()[0].newInstance(feature, value, null);
    }
}
