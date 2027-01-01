package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** A mod's leaves on the game's class, with a flag of their own beside the game's, that nobody has told a graphics level yet. */
public class OwnFlagLeaves1710 extends BlockLeaves {
    private static final IIcon CUT_OUT = icon(), SOLID = icon();
    private int told = -1;
    /** The level by name, in an object, and one flag for all leaves of the mod. */
    private String name = "none";
    private static boolean anyTold;

    private static IIcon icon() {
        return (IIcon) java.lang.reflect.Proxy.newProxyInstance(IIcon.class.getClassLoader(), new Class<?>[] {IIcon.class}, (proxy, method, args) ->
                method.getName().equals("equals") ? (Object) (proxy == args[0]) : method.getName().equals("hashCode") ? (Object) 1 : null);
    }

    @Override
    public void setGraphicsLevel(boolean fancy) {
        super.setGraphicsLevel(fancy);
        told = fancy ? 1 : 0;
        name = fancy ? "fancy" : "fast";
        anyTold = true;
    }

    public String level() {
        return told < 0 && name.equals("none") && !anyTold ? "not told" : name;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return told == 0 ? SOLID : CUT_OUT;
    }
}
