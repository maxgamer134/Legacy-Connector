package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.FieldPosition;
import java.text.Format;
import java.text.ParsePosition;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import legacyconnector.v1_20_1.Early1201;
import net.minecraft.locale.Language;
import net.neoforged.fml.ModList;
import net.neoforged.fml.i18n.FMLTranslations;
import net.neoforged.fml.i18n.I18nManager;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.ForgeFeature;
import org.apache.commons.lang3.text.ExtendedMessageFormat;
import org.apache.commons.lang3.text.FormatFactory;
import org.apache.maven.artifact.versioning.Restriction;
import org.apache.maven.artifact.versioning.VersionRange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge's text formatter ({@code ForgeI18n}) of 1.13.2 to 1.20.1, step by step as its class does it: every text goes through the same
 * {@link ExtendedMessageFormat} with Forge's own formats ({@code {0,modinfo,id}}, {@code {0,lower}}, ...), so quotes, percent signs, missing arguments and
 * broken patterns come out as there. {@code ForgeMessagesTest} compares it with the answers of Forge's own classes of twelve versions.
 *
 * <p>The versions differ in one result: up to 1.16.1 {@code exc,msg} gave only the message and {@code exc,cls} {@code "class a.B"}; later ones give
 * {@code "a.B: message"} and {@code "a.B"}. ({@code featurebound} is new in 1.20.1; the earlier versions refuse a text with it.)
 *
 * <p>The texts of the host itself (NeoForge, its loader) under keys Forge had too are written in another notation ({@code %s} where Forge had {@code {0}}), so
 * {@link #parseMessage} has those, and only those, read by NeoForge's own reader.
 */
@SuppressWarnings("deprecation") // the class Forge used, still part of the library NeoForge ships and uses itself
public final class ForgeMessages {
    /** Forge 1.13.2 to 1.16.1. */
    public static final ForgeMessages TO_1_16_1 = new ForgeMessages(false);
    /** Forge 1.16.5 to 1.20.1. */
    public static final ForgeMessages FROM_1_16_5 = new ForgeMessages(true);

    private static final Logger LOGGER = LoggerFactory.getLogger("legacyconnector");
    /** Texts already reported: a screen may ask for a broken one every frame. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private final Map<String, FormatFactory> formats = new HashMap<>();

    private ForgeMessages(boolean from1165) {
        format("modinfo", (args, out, value) -> {
            IModInfo info = (IModInfo) value;
            if ("id".equals(args)) out.append(info.getModId());
            else if ("name".equals(args)) out.append(Early1201.modInfoDisplayName(info));
        });
        format("lower", (args, out, value) -> out.append(String.valueOf(value).toLowerCase(Locale.ROOT)));
        format("upper", (args, out, value) -> out.append(String.valueOf(value).toUpperCase(Locale.ROOT)));
        format("exc", (args, out, value) -> {
            Throwable t = (Throwable) value;
            if ("msg".equals(args)) out.append(from1165 ? t.getClass().getName() + ": " + t.getMessage() : t.getMessage());
            else if ("cls".equals(args)) out.append(from1165 ? t.getClass().getName() : t.getClass().toString());
        });
        format("vr", (args, out, value) -> out.append(versionRange((VersionRange) value)));
        if (from1165) format("featurebound", (args, out, value) -> featureBound(out, value));
        format("i18n", (args, out, value) -> out.append(parseMessage(args, value)));
        format("ornull", (args, out, value) -> out.append("null".equals(String.valueOf(value)) ? parseMessage(args) : String.valueOf(value)));
    }

    public static String getPattern(String key) {
        return Language.getInstance().getOrDefault(key);
    }

    /** The text of {@code key} with its arguments; a text that is no message format comes back as it is written. */
    public String parseMessage(String key, Object... args) {
        String pattern = getPattern(key);
        try {
            return ofHost(key, pattern) ? FMLTranslations.parseFormat(pattern, args) : parseFormat(pattern, args);
        } catch (IllegalArgumentException e) {
            if (REPORTED.size() < 200 && REPORTED.add(String.valueOf(pattern))) LOGGER.error("Illegal format found `{}`", pattern);
            return pattern;
        }
    }

    /** As in Forge, a broken format throws an {@link IllegalArgumentException} here. */
    public String parseFormat(String format, Object... args) {
        if (format != null && format.indexOf('{') < 0 && format.indexOf('\'') < 0) return format;
        return new ExtendedMessageFormat(format, formats).format(args);
    }

    private static boolean ofHost(String key, String pattern) {
        if (key == null || pattern == null) return false;
        if (HostKeys.KEYS.contains(key)) return true;
        String now = ForgeLangKeys.keys().get(key);
        return now != null && !now.startsWith("=") && pattern.equals(getPattern(now));
    }

    // Forge's MavenVersionStringHelper
    private String versionRange(VersionRange range) {
        return ((List<Restriction>) range.getRestrictions()).stream().map(this::restriction).collect(Collectors.joining(", "));
    }

    private String restriction(Restriction r) {
        String key = "fml.messages.version.restriction.";
        var low = r.getLowerBound();
        var high = r.getUpperBound();
        if (low == null && high == null) return parseMessage(key + "any");
        if (low != null && high != null) {
            if (low.toString().equals(high.toString())) return low.toString();
            if (r.isLowerBoundInclusive() && r.isUpperBoundInclusive()) return parseMessage(key + "bounded.inclusive", low, high);
            if (r.isLowerBoundInclusive()) return parseMessage(key + "bounded.upperexclusive", low, high);
            if (r.isUpperBoundInclusive()) return parseMessage(key + "bounded.lowerexclusive", low, high);
            return parseMessage(key + "bounded.exclusive", low, high);
        }
        if (low != null) return parseMessage(key + (r.isLowerBoundInclusive() ? "lower.inclusive" : "lower.exclusive"), low);
        return parseMessage(key + (r.isUpperBoundInclusive() ? "upper.inclusive" : "upper.exclusive"), high);
    }

    private void featureBound(StringBuffer out, Object value) {
        if (!(value instanceof ForgeFeature.Bound b)) return;
        out.append(b.featureName());
        Object bound = b.bound();
        if (bound instanceof Boolean) out.append("=").append(bound);
        else if (bound instanceof VersionRange range) out.append(" ").append(versionRange(range));
        else out.append("=\"").append(b.featureBound()).append("\"");
    }

    @FunctionalInterface
    private interface Writer {
        void write(String args, StringBuffer out, Object value);
    }

    private void format(String name, Writer writer) {
        formats.put(name, (n, args, locale) -> new WriteOnly((out, value) -> writer.write(args, out, value)));
    }

    private static final class WriteOnly extends Format {
        private final transient BiConsumer<StringBuffer, Object> writer;

        WriteOnly(BiConsumer<StringBuffer, Object> writer) {
            this.writer = writer;
        }

        @Override
        public StringBuffer format(Object value, StringBuffer out, FieldPosition pos) {
            writer.accept(out, value);
            return out;
        }

        @Override
        public Object parseObject(String source, ParsePosition pos) {
            throw new UnsupportedOperationException("Parsing is not supported");
        }
    }

    /** The keys of NeoForge's and its loader's own English texts. */
    static final class HostKeys {
        static final Set<String> KEYS = read();

        private static Set<String> read() {
            Set<String> out = new HashSet<>(I18nManager.loadTranslations("en_us").keySet());
            try (InputStream in = open("assets/neoforge/lang/en_us.json")) {
                if (in != null) out.addAll(com.google.gson.JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().keySet());
            } catch (IOException e) {
                LOGGER.warn("NeoForge's language file cannot be read: {}", e.toString());
            }
            return Set.copyOf(out);
        }

        private static InputStream open(String name) throws IOException {
            var mod = ModList.get() == null ? null : ModList.get().getModFileById("neoforge");
            if (mod == null) return ForgeMessages.class.getResourceAsStream("/" + name);
            Path path = mod.getFile().findResource(name.split("/"));
            return Files.exists(path) ? Files.newInputStream(path) : null;
        }
    }
}
