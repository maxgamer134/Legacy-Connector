package org.kylebeep.legacyconnector.v1_14_4.client;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;

/** 1.14's {@code DefaultRenderer}: drew the bounding box of an entity without a renderer as a white box. Nothing is drawn here. */
public class DefaultRenderer1144 extends EntityRenderer<Entity> {
    public DefaultRenderer1144(EntityRenderDispatcher dispatcher) {
        super(Render1165.entityContext(dispatcher));
    }

    @Override
    public Identifier getTextureLocation(Entity entity) {
        return null;
    }
}
