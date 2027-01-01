package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 drew a player with the renderer in {@code skinMap} and the model it has: another one of either is a mod's, and is drawn. */
class PlayerModelReplaced1122Test {
    @Test
    void anotherRendererOrAnotherModelIsTheMods() throws Exception {
        GameForTests.boot();
        var own = new RenderPlayer(null, false);
        var manager = Allocated.of(RenderManager.class);
        Set<Object> known = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        known.add(own);
        Allocated.set(manager, RenderManager.class, "mcc$ownPlayers", known);
        assertFalse(ClientEvents1122.drawnByMod(manager, own));
        assertFalse(ClientEvents1122.drawnByMod(null, own), "no mod has asked for the renderers yet");
        assertTrue(ClientEvents1122.drawnByMod(manager, new RenderPlayer(null, false)));
        var model = own.getMainModel();
        Allocated.set(own, RenderLivingBase.class, "mainModel", new ModelPlayer(0.0F, false));
        assertTrue(ClientEvents1122.drawnByMod(manager, own));
        Allocated.set(own, RenderLivingBase.class, "mainModel", model);
        assertFalse(ClientEvents1122.drawnByMod(manager, own), "a handler put the player's model back");
        var head = model.bipedHead;
        model.bipedHead = new legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer(model) {};
        assertTrue(ClientEvents1122.drawnByMod(manager, own), "a handler put its own head into the model");
        model.bipedHead = head;
        model.bipedHeadwear = new legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer(model) {};
        assertFalse(ClientEvents1122.drawnByMod(manager, own), "the hat layer alone leaves the player to the game");
    }
}
