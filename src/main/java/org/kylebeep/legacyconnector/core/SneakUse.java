package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.InputStream;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockHostBase;
import org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Block;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Sneaking with something in hand used the block before 1.4.6 (since then it uses the item). A mod of that time could therefore act on a sneak click with an
 * item in the block's right-click code: Equivalent Exchange, IndustrialCraft, Forestry and others read the sneak key there. Such a click is passed to the block
 * again, only when the block's own class asks for the sneak key in that code; a block that does not keeps today's rule, so one can still build against it.
 * A block that answers "not used" leaves the item to be used, as before.
 */
public final class SneakUse {
    private SneakUse() {}

    private static final ClassValue<Boolean> ASKS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return asksForSneak(type);
        }
    };

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerInteractEvent.RightClickBlock.class, SneakUse::click);
    }

    private static void click(PlayerInteractEvent.RightClickBlock e) {
        Player player = e.getEntity();
        if (e.getUseBlock() != TriState.DEFAULT || !player.isSecondaryUseActive()
                || player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()) {
            return;
        }
        var block = e.getLevel().getBlockState(e.getPos()).getBlock();
        Object legacy = block instanceof LegacyBlockHostBase host && host.mcc$core() != null ? host.mcc$core().legacy()
                : block instanceof LegacyB173Block beta ? beta.legacy() : null;
        if (legacy != null && ASKS.get(legacy.getClass())) e.setUseBlock(TriState.TRUE);
    }

    /** Whether the version used the block on a sneak click: Beta, and the releases up to 1.3.2. */
    static boolean beforeSneakSkipped(String writtenFor) {
        return LegacyMods.isPre13(writtenFor) || "1.3.2".equals(writtenFor) || writtenFor.startsWith("b1.");
    }

    private static boolean asksForSneak(Class<?> type) {
        if (!beforeSneakSkipped(LegacyCallers.writtenFor(type))) return false;
        // the mod's own classes only: what the shim's vanilla blocks do is not the mod's rule
        for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            String resource = c.getName().replace('.', '/') + ".class";
            ClassLoader loader = c.getClassLoader();
            if (loader == null) break;
            try (InputStream in = loader.getResourceAsStream(resource)) {
                if (in != null && rightClickAsksForSneak(in.readAllBytes())) return true;
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    /** Whether the class's right-click method ({@code onBlockActivated}, in Beta {@code onUse}) calls {@code isSneaking()}. */
    static boolean rightClickAsksForSneak(byte[] classBytes) {
        boolean[] asks = new boolean[1];
        new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!name.equals("onBlockActivated") && !name.equals("onUse")) return null;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String called, String desc, boolean itf) {
                        if (called.equals("isSneaking") && desc.equals("()Z")) asks[0] = true;
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return asks[0];
    }
}
