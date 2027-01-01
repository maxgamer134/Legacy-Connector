package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** A mod's leaves as most old mods wrote them: one icon with holes, one without, chosen by the graphics flag. */
public class GraphicsLeaves1710 extends BlockLeaves {
    public final IIcon holes = icon();
    public final IIcon solid;

    public GraphicsLeaves1710(boolean twoIcons) {
        solid = twoIcons ? icon() : holes;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return field_150121_P ? holes : solid;
    }

    private static IIcon icon() {
        return (IIcon) java.lang.reflect.Proxy.newProxyInstance(IIcon.class.getClassLoader(), new Class<?>[] {IIcon.class},
                (self, method, args) -> method.getName().equals("equals") ? self == args[0] : method.getName().equals("hashCode") ? 1 : null);
    }
}
