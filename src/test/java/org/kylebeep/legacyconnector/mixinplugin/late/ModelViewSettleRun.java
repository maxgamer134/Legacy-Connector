package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat;

/** Edits the kept model-view stack after the game moved its own, lets the game apply it and prints x and z of the matrices. In a JVM of its own. */
public final class ModelViewSettleRun {
    private ModelViewSettleRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        var thread = RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        thread.set(null, Thread.currentThread());
        var kept = ClientCompat.getModelViewStack();
        RenderSystem.getModelViewStack().translate(0, 0, -11000);
        kept.last().pose().translate(5, 0, 0);
        String before = text(RenderSystem.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        System.out.println("before " + before + " applied " + text(RenderSystem.getModelViewMatrix()) + " kept " + text(kept.last().pose()));
        System.exit(0);
    }

    private static String text(Matrix4f matrix) {
        return matrix.m30() + " " + matrix.m32();
    }
}
