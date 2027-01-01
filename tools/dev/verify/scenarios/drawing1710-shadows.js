var Shadows1710 = (function () {
    var J = Java.type, registry = J('net.minecraft.core.registries.BuiltInRegistries').ENTITY_TYPE;
    var Pos = J('net.minecraft.core.BlockPos'), ByteOrder = J('java.nio.ByteOrder');

    function key(entity) { return String(registry.getKey(entity.getType())); }

    function put(type, x, y, z, yaw, nbt) {
        return server.submit(new (J('java.util.function.Supplier'))({get: function () {
            var id = type;
            if (typeof type !== 'string') {
                var keys = registry.keySet().iterator();
                id = null;
                while (keys.hasNext() && id === null) {
                    var candidate = String(keys.next());
                    if (type.test(candidate)) id = candidate;
                }
                if (id === null) return 'missing ' + type;
            }
            var level = server.overworld();
            var tag = J('net.minecraft.nbt.TagParser').parseTag('{id:"' + id + '",Invulnerable:1b,NoGravity:1b,PersistenceRequired:1b' + nbt + '}');
            var entity = J('net.minecraft.world.entity.EntityType').loadEntityRecursive(tag, level,
                new (J('java.util.function.Function'))({apply: function (q) { return q; }}));
            if (entity === null) return 'cannot load ' + id;
            entity.moveTo(x, y, z, yaw, 0);
            entity.setYHeadRot(yaw);
            entity.setYBodyRot(yaw);
            entity.yBodyRotO = entity.yHeadRotO = yaw;
            return level.addFreshEntity(entity) ? 'ok' : 'cannot add ' + id;
        }})).join();
    }

    function carts() {
        return [put(/botania.*pool_?minecart/i, 11.5, 149.5625, 6.5, 0, ''),
            put('minecraft:minecart', 15.5, 149.5625, 6.5, 0, '')].join(' ');
    }

    function shade(name, type, cart, shifted, allowExtraFade) {
        var it = mc.level.entitiesForRendering().iterator(), entity = null;
        while (it.hasNext()) {
            var candidate = it.next();
            if (!type.test(key(candidate))) continue;
            if (entity !== null) return name + ' duplicate';
            entity = candidate;
        }
        if (entity === null) return name + ' missing';
        var d = mc.getEntityRenderDispatcher(), renderer = d.getRenderer(entity);
        var format = J('com.mojang.blaze3d.vertex.DefaultVertexFormat').NEW_ENTITY;
        var bytes = new (J('com.mojang.blaze3d.vertex.ByteBufferBuilder'))(65536);
        var mesh = null, drawn = 0, grounded = true, n = 0;
        try {
            var b = new (J('com.mojang.blaze3d.vertex.BufferBuilder'))(bytes, J('com.mojang.blaze3d.vertex.VertexFormat$Mode').QUADS, format);
            var own = mc.renderBuffers().bufferSource();
            d.render(entity, 0, 0, 0, 0, 1, new (J('com.mojang.blaze3d.vertex.PoseStack'))(),
                new (J('net.minecraft.client.renderer.MultiBufferSource'))({getBuffer: function (t) {
                    return String(t).indexOf('entity_shadow') >= 0 ? b : own.getBuffer(t);
                }}), 15728880);
            own.endBatch();
            mesh = b.build();
            if (mesh !== null) {
                var v = mesh.vertexBuffer().order(ByteOrder.nativeOrder()), stride = format.getVertexSize();
                n = mesh.drawState().vertexCount();
                for (var i = 0; i < n; i++) {
                    drawn = Math.max(drawn, v.get(i * stride + 15) & 255);
                    var height = v.getFloat(i * stride + 4) + entity.getY();
                    grounded = grounded && (Math.abs(height - 149) < 0.001 || (cart && Math.abs(height - 150) < 0.001));
                }
            }
        } finally {
            try { if (mesh !== null) mesh.close(); } finally { bytes.close(); }
        }
        var f = J('net.minecraft.client.renderer.entity.EntityRenderer').class.getDeclaredField('shadowStrength');
        f.setAccessible(true);
        var shift = shifted ? J('org.kylebeep.legacyconnector.v1_7_10.client.ShadowOffset1710').offset(entity.mcc$legacy()) : 0;
        var p = new Pos(Math.floor(entity.getX()), Math.floor(entity.getY()), Math.floor(entity.getZ()));
        var above = entity.getY() + shift - p.getY();
        var weight = (1 - d.distanceToSqr(entity.getX(), entity.getY(), entity.getZ()) / 256) * f.getFloat(renderer) - above / 2;
        var brightness = J('net.minecraft.client.renderer.LightTexture').getBrightness(mc.level.dimensionType(), mc.level.getMaxLocalRawBrightness(p));
        function alpha(w) { return Math.floor(255 * Math.max(0, Math.min(1, w * 0.5 * brightness))); }
        var asked = alpha(weight), extraFade = alpha(weight - above / 2);
        var correctAlpha = drawn > 0 && (Math.abs(drawn - asked) <= 2 || (allowExtraFade && Math.abs(drawn - extraFade) <= 2));
        return name + ' ' + (correctAlpha && n > 0 && grounded ? 'right' : 'WRONG') + ' drawn ' + drawn + ' asked ' + asked
            + ' above ' + above.toFixed(2) + ' grounded ' + (n > 0 && grounded) + ' vertices ' + n;
    }

    return {
        start: function () {
            return [put(/natura.*nitro/i, 1, 149, 6, 150, ',NoAI:1b'),
                put('minecraft:creeper', -1, 149, 6, 150, ',NoAI:1b'), carts()].join(' ');
        },
        carts: carts,
        modCreeper: function () { return shade('mod creeper', /natura.*nitro/i, false, true, false); },
        gameCreeper: function () { return shade('game creeper', /^minecraft:creeper$/, false, false, false); },
        modCart: function () { return shade('mod cart', /botania.*pool_?minecart/i, true, true, false); },
        // The fast renderer may still make an unshifted cart on a slope fainter than the vanilla formula.
        gameCart: function () { return shade('game cart', /^minecraft:minecart$/, true, false, true); }
    };
})();