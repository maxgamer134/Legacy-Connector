package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements;

import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProgressStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;

public class ElementProgress extends BaseElement {
    private final long current;
    private final long max;
    private final IProgressStyle style;

    public ElementProgress(long current, long max, IProgressStyle style) {
        this.current = current;
        this.max = max;
        this.style = style;
    }

    public long getCurrent() {
        return current;
    }

    public long getMax() {
        return max;
    }

    public IProgressStyle getStyle() {
        return style;
    }

    @Override
    public int getID() {
        return 3;
    }

    /** TOP's number formatting for progress bars ("1.5 k RF", "12,345 mB"). */
    public static String format(long in, NumberFormat style, String suffix) {
        String sfx = suffix == null ? "" : suffix;
        switch (style) {
            case COMPACT: {
                int unit = 1000;
                if (in < unit) return in + " " + sfx;
                int exp = (int) (Math.log(in) / Math.log(unit));
                double shown = in / Math.pow(unit, exp);
                if (sfx.startsWith("m")) { // thousandths, as in mB: one step less
                    sfx = sfx.substring(1);
                    return String.format(java.util.Locale.ROOT, "%.1f %s", shown, exp < 2 ? "" : "kMGTPE".charAt(exp - 2)) + sfx;
                }
                return String.format(java.util.Locale.ROOT, "%.1f %s", shown, "kMGTPE".charAt(exp - 1)) + sfx;
            }
            case COMMAS:
                return java.text.NumberFormat.getInstance(java.util.Locale.ROOT).format(in) + sfx;
            case NONE:
                return sfx;
            case FULL:
            default:
                return in + sfx;
        }
    }
}
