package legacyconnector.v1_7_10.mcp.mobius.waila.api;

import java.util.regex.Pattern;

/** Waila's formatting characters. Colour codes are the vanilla "§" codes, which modern text still renders. */
public class SpecialChars {
    public static final String MCStyle = "§";
    public static final String BLACK = MCStyle + "0";
    public static final String DBLUE = MCStyle + "1";
    public static final String DGREEN = MCStyle + "2";
    public static final String DAQUA = MCStyle + "3";
    public static final String DRED = MCStyle + "4";
    public static final String DPURPLE = MCStyle + "5";
    public static final String GOLD = MCStyle + "6";
    public static final String GRAY = MCStyle + "7";
    public static final String DGRAY = MCStyle + "8";
    public static final String BLUE = MCStyle + "9";
    public static final String GREEN = MCStyle + "a";
    public static final String AQUA = MCStyle + "b";
    public static final String RED = MCStyle + "c";
    public static final String LPURPLE = MCStyle + "d";
    public static final String YELLOW = MCStyle + "e";
    public static final String WHITE = MCStyle + "f";
    public static final String OBF = MCStyle + "k";
    public static final String BOLD = MCStyle + "l";
    public static final String STRIKE = MCStyle + "m";
    public static final String UNDER = MCStyle + "n";
    public static final String ITALIC = MCStyle + "o";
    public static final String RESET = MCStyle + "r";
    public static final String WailaStyle = "¤";
    public static final String WailaIcon = "¥";
    public static final String WailaRenderer = "\u00a6";
    /** Between a renderer's name and its values; no text a player reads holds it. Waila 1.5.10 had a comma there, and mods that write the mark themselves do. */
    public static final String WailaRendererComma = "\u0082";
    public static final String TAB = WailaStyle + WailaStyle + "a";
    public static final String ALIGNRIGHT = WailaStyle + WailaStyle + "b";
    public static final String ALIGNCENTER = WailaStyle + WailaStyle + "c";
    public static final String HEART = WailaStyle + WailaIcon + "a";
    public static final String HHEART = WailaStyle + WailaIcon + "b";
    public static final String EHEART = WailaStyle + WailaIcon + "c";
    public static final String RENDER = WailaStyle + WailaRenderer + "a";
    public static final Pattern patternMinecraft = Pattern.compile("(?i)" + MCStyle + "[0-9A-FK-OR]");
    public static final Pattern patternWaila = Pattern.compile("(?i)(" + WailaStyle + "(?<type>..))");
    public static final Pattern patternRender = Pattern.compile(
            "(?i)(" + RENDER + "\\{(?<name>[^," + WailaRendererComma + "}]*)[," + WailaRendererComma + "]?(?<args>[^}]*)\\})");
    public static final Pattern patternTab = Pattern.compile("(?i)" + TAB);
    public static final Pattern patternRight = Pattern.compile("(?i)" + ALIGNRIGHT);
    public static final Pattern patternCenter = Pattern.compile("(?i)" + ALIGNCENTER);
    public static final Pattern patternIcon = Pattern.compile("(?i)(" + WailaStyle + WailaIcon + "(?<type>[0-9a-z]))");
    public static final Pattern patternLineSplit = Pattern.compile("(?i)(" + WailaStyle + WailaStyle + "[^" + WailaStyle + "]+|" + WailaStyle + WailaIcon + "[0-9A-Z]|"
            + WailaStyle + WailaRenderer + "a\\{(?<name>[^," + WailaRendererComma + "}]*)[," + WailaRendererComma + "]?(?<args>[^}]*)\\}|[^" + WailaStyle + "]+)");

    /** The values in a mark {@link #patternRender} found, apart at the sign its writer used. */
    public static String[] mcc$values(java.util.regex.Matcher render) {
        String args = render.group("args");
        int before = render.start("args") - 1 - render.start();
        return args.split(render.group().charAt(before) == ',' ? "," : WailaRendererComma);
    }

    /** The mark that has the renderer registered under {@code name} draw at its place in the line. */
    public static String getRenderString(String name, String... params) {
        StringBuilder s = new StringBuilder(RENDER + "{" + name);
        for (String p : params) s.append(WailaRendererComma).append(p);
        return s.append("}").toString();
    }
}
