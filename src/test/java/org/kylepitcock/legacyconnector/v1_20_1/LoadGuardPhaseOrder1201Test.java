package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * NeoForge posts mod bus events one priority phase at a time across all mods ({@code ModLoader.postEventWithWrapInModOrder}: for each
 * {@code EventPriority}, every mod's {@code acceptEvent(phase, event)}). The layer's replacements of that loop must do the same: posting each mod's
 * whole bus in turn let one mod's LOWEST listener (Registrate's {@code onRegisterLate}) run before another mod's NORMAL registrations, and native mods
 * then found blocks unbound when their items registered (a player's pack with Create add-ons, Pastel and Supplementaries). Checked on the bytecode,
 * since {@code ModList} cannot be built in a unit test: every container call in the three loops (lambdas included) is the phased overload.
 */
class LoadGuardPhaseOrder1201Test {
    private static final String CONTAINER = "net/neoforged/fml/ModContainer";
    private static final String PHASED = "(Lnet/neoforged/bus/api/EventPriority;Lnet/neoforged/bus/api/Event;)V";

    @Test
    void everyLoopPostsByPhase() throws Exception {
        ClassNode cls = new ClassNode();
        try (InputStream in = LoadGuard1201.class.getResourceAsStream("LoadGuard1201.class")) {
            new ClassReader(in).accept(cls, 0);
        }
        List<String> phased = new ArrayList<>();
        List<String> whole = new ArrayList<>();
        boolean readsPhases = false;
        for (MethodNode m : cls.methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.owner.equals("net/neoforged/bus/api/EventPriority") && call.name.equals("values")) readsPhases = true;
                if (!call.owner.equals(CONTAINER) || !call.name.equals("acceptEvent")) continue;
                (call.desc.equals(PHASED) ? phased : whole).add(m.name + call.desc);
            }
        }
        assertEquals(List.of(), whole, "a loop posts a mod's whole bus at once instead of one phase across all mods");
        assertEquals(3, phased.size(), "postInModOrder (both) and postToEachMod post by phase: " + phased);
        assertTrue(readsPhases, "the loops walk EventPriority.values()");
    }
}
