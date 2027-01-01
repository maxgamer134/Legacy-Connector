var OB = (function () {
    var J = Java.type, V = 'legacyconnector.v1_7_10.';
    var Old = J(V + 'net.minecraft.entity.Entity'), OldBoat = J(V + 'net.minecraft.entity.item.EntityBoat'), OldWorld = J(V + 'net.minecraft.world.World');
    var Bridge = J('org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge'), Context = J('org.kylebeep.legacyconnector.v1_7_10.client.RenderContext');
    var Manager = J(V + 'net.minecraft.client.renderer.entity.RenderManager'), OldRenderer = J(V + 'net.minecraft.client.renderer.entity.RenderBoat');
    var Boat = J('net.minecraft.world.entity.vehicle.Boat'), Pose = J('com.mojang.blaze3d.vertex.PoseStack');
    var Buffers = J('net.minecraft.client.renderer.MultiBufferSource'), none = J('net.minecraft.client.renderer.texture.OverlayTexture').NO_OVERLAY, bright = 15728880;
    var Blocks = J('net.minecraft.world.level.block.Blocks'), Pos = J('net.minecraft.core.BlockPos');
    var from = null, worldless = null, original = null, drew = '', shown = false, showing = '', items = null;

    function onServer(work) {
        var out = null;
        server.executeBlocking(function () { out = work(server.getPlayerList().getPlayers().get(0)); });
        return out;
    }

    function dimension() {
        var id = J('jajo_11.ShadowWorld.ShadowWorld').DimID, it = server.getAllLevels().iterator();
        while (it.hasNext()) {
            var level = it.next();
            if (new RegExp('dim_' + id + '$').test(String(level.dimension().location()))) return level;
        }
        return null;
    }

    function set(level, x, y, z, block) {
        level.setBlock(new (Pos['(int,int,int)'])(x | 0, y | 0, z | 0), block.defaultBlockState(), 2);
    }

    /** To the mod's dimension, above a pool whose end in the direction +x is marked with gold. */
    function go() {
        return onServer(function (player) {
            var level = dimension();
            if (level === null) return 'no dimension';
            for (var x = -8; x <= 24; x++) for (var z = -8; z <= 10; z++) for (var y = 148; y <= 168; y++) {
                var edge = x < -6 || x > 22 || z < -6 || z > 8;
                set(level, x, y, z, y === 148 || y <= 150 && edge ? (x > 22 ? Blocks.GOLD_BLOCK : Blocks.STONE) : y <= 150 ? Blocks.WATER : Blocks.AIR);
            }
            player.teleportTo(level, 0.5, 152.0, 0.5, 0.0, 0.0);
            return 'ok';
        });
    }

    function boats(level) {
        var out = [], it = level.getAllEntities === undefined ? level.entitiesForRendering().iterator() : level.getAllEntities().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (e instanceof Boat || /boat/i.test(String(e.getClass().getName())) || Bridge.wrap(e) instanceof OldBoat) out.push(e);
        }
        return out;
    }

    /** The player respawned in the mod's sea: the mod's own handler puts a boat there. */
    function respawn() {
        return onServer(function (player) {
            var world = OldWorld.mcc$wrap(player.serverLevel());
            world.setBlock(0, 157, 0, J('jajo_11.ShadowWorld.ShadowWorld').quicksilverStill);
            J(V + 'cpw.mods.fml.common.FMLCommonHandler').instance().firePlayerRespawnEvent(Bridge.wrap(player));
            set(player.serverLevel(), 0, 157, 0, Blocks.AIR);
            return 'ok';
        });
    }

    function boat() {
        return onServer(function (player) {
            var all = boats(player.serverLevel());
            if (all.length !== 1) return 'BOATS ' + all.length;
            var tag = new (J('net.minecraft.nbt.CompoundTag'))();
            return 'BOAT ' + all[0].getClass().getName() + ' seen as ' + Bridge.wrap(all[0]).getClass().getSimpleName() + ' saved ' + (all[0].saveAsPassenger(tag) ? tag.getString('id') : 'not')
                + (all[0].isInWater() ? ' on water' : ' falling');
        });
    }

    /** 1.7.10's own numbers for a boat that goes to +x: yaw atan2(0, -1) = 180. */
    function row() {
        return onServer(function (player) {
            var e = boats(player.serverLevel())[0], old = Bridge.wrap(e);
            from = [e.getX(), e.getZ()];
            Old.mcc$set$rotationYaw(old, 180.0);
            Old.mcc$set$prevRotationYaw(old, 180.0);
            Old.mcc$set$motionX(old, 0.6);
            Old.mcc$set$motionZ(old, 0.0);
            return 'ok';
        });
    }

    function bow() {
        return onServer(function (player) {
            var e = boats(player.serverLevel())[0], dx = e.getX() - from[0], dz = e.getZ() - from[1], length = Math.sqrt(dx * dx + dz * dz);
            var a = e.getYRot() * Math.PI / 180.0;
            return 'BOW ' + ((-Math.sin(a) * dx + Math.cos(a) * dz) / length).toFixed(2) + (length > 1.0 ? ' moved' : ' stands') + (dx > Math.abs(dz) ? ' to the gold' : ' elsewhere');
        });
    }

    function mine() {
        var all = boats(mc.level);
        return all.length === 1 ? all[0] : null;
    }

    /** Length along x, length along z and lowest point of what is drawn. */
    function measure(draw) {
        var parts = {}, low = [1e9, 1e9, 1e9], high = [-1e9, -1e9, -1e9], n = 0;
        draw(new Pose(), new Buffers({getBuffer: function (type) {
            var key = String(type);
            if (!parts[key]) {
                var bytes = new (J('com.mojang.blaze3d.vertex.ByteBufferBuilder'))(65536);
                parts[key] = {bytes: bytes, stride: type.format().getVertexSize(), builder: new (J('com.mojang.blaze3d.vertex.BufferBuilder'))(bytes, type.mode(), type.format())};
            }
            return parts[key].builder;
        }}));
        drew = Object.keys(parts).join(' ');
        for (var key in parts) {
            var part = parts[key], mesh = part.builder.build();
            if (mesh !== null) {
                var v = mesh.vertexBuffer().order(J('java.nio.ByteOrder').nativeOrder()), count = mesh.drawState().vertexCount();
                for (var i = 0; i < count && !/shadow/.test(key); i++, n++) for (var k = 0; k < 3; k++) {
                    var at = v.getFloat(i * part.stride + 4 * k);
                    low[k] = Math.min(low[k], at);
                    high[k] = Math.max(high[k], at);
                }
                mesh.close();
            }
            part.bytes.close();
        }
        return n === 0 ? null : [high[0] - low[0], high[2] - low[2], low[1]];
    }

    function inOld(pose, buffers, draw) {
        Context.beginWorld(pose, buffers, bright, none);
        try { draw(); } finally { Context.end(); }
    }

    function byGame(e) {
        return measure(function (pose, buffers) { mc.getEntityRenderDispatcher().render(e, 0.0, 0.0, 0.0, e.getYRot(), 1.0, pose, buffers, bright); });
    }

    function byOld(draw) {
        return measure(function (pose, buffers) { inOld(pose, buffers, draw); });
    }

    function compare(name, is, want) {
        if (is === null || want === null) return name + ' nothing drawn ' + is + ' ' + want;
        var same = true, text = [];
        for (var k = 0; k < 3; k++) {
            same = same && Math.abs(is[k] - want[k]) < 0.02;
            text.push(is[k].toFixed(2) + '/' + want[k].toFixed(2));
        }
        return name + (same ? ' same ' : ' other ') + text.join(' ');
    }

    function noWorld(yaw) {
        if (worldless === null) worldless = new (OldBoat['(legacyconnector.v1_7_10.net.minecraft.world.World)'])(null);
        Old.mcc$set$rotationYaw(worldless, yaw);
        Old.mcc$set$prevRotationYaw(worldless, yaw);
        return worldless;
    }

    function oldOne() {
        if (original === null) {
            original = new OldRenderer();
            original.setRenderManager(Manager.instance);
        }
        return original;
    }

    /** A mod has the boat in the world drawn, and one it made without a world: both are to lie as the game draws the boat itself. The second stands three eighths
     * of a block lower than asked, as in 1.7.10, whose renderer did not lift the model as today's does. */
    function drawn() {
        var e = mine();
        if (e === null) return 'no boat';
        var old = Bridge.wrap(e), yaw = Old.mcc$get$rotationYaw(old), above = Old.mcc$get$posY(old) - e.getY(), want = byGame(e);
        return compare('WORLD', byOld(function () { Manager.instance.renderEntityWithPosYaw(old, 0.0, above, 0.0, yaw, 1.0); }), want) + ' | '
            + compare('WORLDLESS', byOld(function () { Manager.instance.renderEntityWithPosYaw(noWorld(yaw), 0.0, 0.375, 0.0, yaw, 1.0); }), want);
    }

    /** With 1.7.10's own boat renderer registered by a mod, the boat in the world lies as that renderer draws it with the boat's own numbers. */
    function registered() {
        var e = mine();
        if (e === null) return 'no boat';
        var old = Bridge.wrap(e), yaw = Old.mcc$get$rotationYaw(old), above = Old.mcc$get$posY(old) - e.getY();
        return compare('MOD ' + mc.getEntityRenderDispatcher().getRenderer(e).getClass().getSimpleName(), byGame(e), byOld(function () { oldOne().doRender(old, 0.0, above, 0.0, yaw, 1.0); }));
    }

    function register() {
        J(V + 'cpw.mods.fml.client.registry.RenderingRegistry').registerEntityRenderingHandler(OldBoat.class, oldOne());
        return 'ok';
    }

    /** A falling block, a splash potion of poison and a charged wither skull as a mod makes them only to have them drawn. */
    function things() {
        if (items === null) {
            var at = V + 'net.minecraft.entity.';
            var Sand = J(at + 'item.EntityFallingBlock'), Potion = J(at + 'projectile.EntityPotion'), Skull = J(at + 'projectile.EntityWitherSkull'), world = 'legacyconnector.v1_7_10.net.minecraft.world.World';
            var skull = new (Skull['(' + world + ')'])(null);
            skull.setInvulnerable(true);
            items = [new (Sand['(' + world + ',double,double,double,legacyconnector.v1_7_10.net.minecraft.block.Block)'])(null, 0.0, 0.0, 0.0, J(V + 'net.minecraft.init.Blocks').sand),
                new (Potion['(' + world + ',double,double,double,int)'])(null, 0.0, 0.0, 0.0, 16388), skull];
        }
        return items;
    }

    function thingsDrawn() {
        var all = things(), Parts = J('net.minecraft.core.component.DataComponents'), out = 'THINGS ';
        var size = byOld(function () { Manager.instance.renderEntityWithPosYaw(all[0], 0.0, 0.0, 0.0, 0.0, 1.0); });
        out += size === null ? 'no block' : 'block ' + size[0].toFixed(2) + ' from ' + size[2].toFixed(2);
        var potion = J('org.kylebeep.legacyconnector.v1_7_10.client.DrawOnly1710').of(all[1]), bottle = byOld(function () { Manager.instance.renderEntityWithPosYaw(all[1], 0.0, 0.0, 0.0, 0.0, 1.0); });
        out += ' | ' + (bottle === null ? 'no potion' : 'potion ' + potion.getItem().get(Parts.POTION_CONTENTS).is(J('net.minecraft.world.item.alchemy.Potions').POISON));
        var head = byOld(function () { Manager.instance.renderEntityWithPosYaw(all[2], 0.0, 0.0, 0.0, 0.0, 1.0); });
        return out + ' | ' + (head === null ? 'no skull' : 'skull ' + (/wither_invulnerable/.test(drew) ? 'blue' : 'black'));
    }

    /** In the world, over the boat: the same boat drawn by a mod (2 above), one without a world (4 above), 1.7.10's own renderer (6 above). */
    function show(what) {
        showing = what;
        if (shown) return 'ok';
        shown = true;
        var Stage = J('net.neoforged.neoforge.client.event.RenderLevelStageEvent');
        J('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(J('net.neoforged.bus.api.EventPriority').NORMAL, false, Stage.class, new (J('java.util.function.Consumer'))({accept: function (event) {
            if (event.getStage() !== J('net.neoforged.neoforge.client.event.RenderLevelStageEvent$Stage').AFTER_ENTITIES) return;
            var e = mine();
            if (e === null) return;
            var old = Bridge.wrap(e), yaw = Old.mcc$get$rotationYaw(old), c = event.getCamera().getPosition(), buffers = mc.renderBuffers().bufferSource();
            var x = e.getX() - c.x, y = Old.mcc$get$posY(old) - c.y, z = e.getZ() - c.z;
            if (showing === 'things') {
                var all = things();
                inOld(new Pose(), buffers, function () {
                    for (var i = 0; i < 3; i++) Manager.instance.renderEntityWithPosYaw(all[i], x + 1.5 * (i - 1), y + 4.2, z, 0.0, 1.0);
                });
                buffers.endBatch();
                return;
            }
            inOld(new Pose(), buffers, function () {
                Manager.instance.renderEntityWithPosYaw(old, x, y + 2.0, z, yaw, 1.0);
                Manager.instance.renderEntityWithPosYaw(noWorld(yaw), x, y + 4.0, z, yaw, 1.0);
                oldOne().doRender(old, x, y + 6.0, z, yaw, 1.0);
            });
            buffers.endBatch();
        }}));
        return 'ok';
    }

    /** From the side and above, the gold end to the right. */
    function look(height, back, pitch) {
        return onServer(function (player) {
            var e = boats(player.serverLevel())[0];
            player.teleportTo(player.serverLevel(), e.getX(), e.getY() + height, e.getZ() + back, 180.0, pitch);
            return 'ok';
        });
    }

    return {go: go, respawn: respawn, boat: boat, row: row, bow: bow, drawn: drawn, registered: registered, thingsDrawn: thingsDrawn, register: register, show: show, look: look,
        where: function () { return 'IN ' + mc.level.dimension().location() + (mc.screen === null ? '' : ' screen'); }};
})();
