var OD = (function () {
    var J = Java.type, V = 'legacyconnector.v1_7_10.';
    var Old = J(V + 'net.minecraft.entity.Entity'), OldDragon = J(V + 'net.minecraft.entity.boss.EntityDragon'), OldWorld = J(V + 'net.minecraft.world.World');
    var Bridge = J('org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge'), Blocks = J('net.minecraft.world.level.block.Blocks'), Pos = J('net.minecraft.core.BlockPos');
    var kinds = {plain: V + 'net.minecraft.entity.boss.EntityDragon', own: 'com.brandon3055.draconicevolution.common.entity.EntityCustomDragon'}, all = {}, moments = [];
    var dragon = null, path = 0, last = null, farthest = 0, apart = 0, away = '', box = null, mixed = 0, stone = 0, grave = null;

    function onServer(work) {
        var out = null;
        server.executeBlocking(function () { out = work(server.getPlayerList().getPlayers().get(0)); });
        return out;
    }

    function at(x, y, z) {
        return new (Pos['(int,int,int)'])(Math.floor(x), Math.floor(y), Math.floor(z));
    }

    /** What a mod does that wants the game's dragon, new EntityDragon(world), or one of its own class. The steps after it are about this one. */
    function make(which, x) {
        return onServer(function (player) {
            var world = OldWorld.mcc$wrap(player.serverLevel());
            dragon = all[which] = new (J(kinds[which])['(legacyconnector.v1_7_10.net.minecraft.world.World)'])(world);
            path = farthest = 0;
            last = null;
            moments = [];
            dragon.setPosition(x, 100.0, 20.5);
            return 'ADDED ' + world.spawnEntityInWorld(dragon);
        });
    }

    function take(which) {
        dragon = all[which];
        return 'ok';
    }

    function file() {
        return server.getWorldPath(J('net.minecraft.world.level.storage.LevelResource').ROOT).resolve('dragons.txt');
    }

    function health() {
        return Math.round(all.plain.getHealth()) + ' ' + Math.round(all.own.getHealth());
    }

    /** Before the game ends: their health, written beside the world. */
    function remember() {
        return onServer(function () {
            J('java.nio.file.Files').writeString(file(), health());
            return 'KEPT ' + health();
        });
    }

    /** After the restart: the same two classes, one of each, the plain one as healthy as it was. The mod's own gives itself regeneration for its first 30 seconds: no less healthy. */
    function back() {
        return onServer(function (player) {
            var count = {plain: 0, own: 0}, it = player.serverLevel().getAllEntities().iterator();
            while (it.hasNext()) {
                var old = Bridge.wrap(it.next());
                for (var which in kinds) if (old !== null && String(old.getClass().getName()) === kinds[which]) {
                    all[which] = old;
                    count[which]++;
                }
            }
            if (count.plain !== 1 || count.own !== 1) return 'BACK plain ' + count.plain + ' own ' + count.own;
            var was = String(J('java.nio.file.Files').readString(file()));
            var then = was.split(' '), now = health().split(' ');
            return 'BACK both, health ' + (then[0] === now[0] && Number(now[1]) >= Number(then[1]) ? 'kept' : 'lost') + ' | was ' + was + ' is ' + health();
        });
    }

    function kind() {
        return onServer(function () {
            var e = dragon.mcc$entity, tag = new (J('net.minecraft.nbt.CompoundTag'))();
            return 'DRAGON seen as ' + Bridge.wrap(e).getClass().getSimpleName() + ' saved ' + (e.saveAsPassenger(tag) ? tag.getString('id') : 'not') + (e.isAddedToLevel() ? ' in the world' : ' nowhere');
        });
    }

    function place(e) {
        return [Old.mcc$get$posX(e), Old.mcc$get$posY(e), Old.mcc$get$posZ(e)];
    }

    function far(a, b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    /** Called every few ticks: how far it came, how far its head is ahead, and whether the player sees it where the server has it. */
    function watch() {
        return onServer(function (player) {
            var now = place(dragon);
            if (last !== null) path += far(now, last);
            last = now;
            farthest = Math.max(farthest, far(now, place(dragon.dragonPartHead)));
            var seen = mc.level.getEntity(dragon.mcc$entity.getId());
            apart = seen === null ? 999 : far(now, [seen.getX(), seen.getY(), seen.getZ()]);
            // the game tells a player of it up to this distance over the ground
            away = 'player ' + Math.sqrt((now[0] - player.getX()) * (now[0] - player.getX()) + (now[2] - player.getZ()) * (now[2] - player.getZ())).toFixed(0) + ' away of '
                + 16 * Math.min(player.requestedViewDistance(), server.getPlayerList().getViewDistance());
            if (seen !== null) moments.push({server: now, client: [seen.getX(), seen.getY(), seen.getZ()], head: far(place(dragon.dragonPartHead), place(Bridge.wrap(seen).dragonPartHead))});
            return 'ok';
        });
    }

    /** What the player's side of the game has, at the second and at the last look: how far it moved there in between, and how far it and its head are from the server's each time. */
    function screen() {
        if (moments.length < 3) return 'SCREEN looks ' + moments.length;
        var one = moments[1], two = moments[moments.length - 1], way = 0;
        for (var i = 2; i < moments.length; i++) way += far(moments[i - 1].client, moments[i].client);
        var a = far(one.server, one.client), b = far(two.server, two.client);
        return 'SCREEN ' + (way > 20 ? 'moved' : 'stands') + (a < 6 && b < 6 ? ' where the server has it' : ' elsewhere') + (one.head < 7 && two.head < 7 ? ' and its head' : ' but not its head')
            + ' | way ' + way.toFixed(1) + ' apart ' + a.toFixed(2) + ' ' + b.toFixed(2) + ' heads ' + one.head.toFixed(2) + ' ' + two.head.toFixed(2);
    }

    function flew() {
        return 'FLEW ' + (path > 20 ? 'on' : 'not') + ' head ' + (farthest > 4 && farthest < 9 ? 'ahead' : 'elsewhere') + ' seen ' + (apart < 8 ? 'there' : 'elsewhere')
            + ' | ' + path.toFixed(1) + ' ' + farthest.toFixed(2) + ' ' + apart.toFixed(2) + ' ' + away;
    }

    /** Stone and bedrock by turns all around it. */
    function wall() {
        return onServer(function (player) {
            var p = place(dragon), level = player.serverLevel();
            box = [Math.floor(p[0]), Math.floor(p[1]), Math.floor(p[2])];
            stone = mixed = 0;
            each(function (pos, rock) {
                level.setBlock(pos, (rock ? Blocks.BEDROCK : Blocks.STONE).defaultBlockState(), 2);
                if (rock) mixed++; else stone++;
            });
            return 'ok';
        });
    }

    function each(work) {
        for (var x = -9; x <= 9; x++) for (var y = -3; y <= 5; y++) for (var z = -9; z <= 9; z++) work(at(box[0] + x, box[1] + y, box[2] + z), (x + y + z & 1) === 0);
    }

    function broke() {
        return onServer(function (player) {
            var level = player.serverLevel(), s = 0, b = 0;
            each(function (pos, rock) {
                var is = level.getBlockState(pos).getBlock();
                if (rock && is === Blocks.BEDROCK) b++;
                if (!rock && is === Blocks.STONE) s++;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            });
            return 'BROKE ' + (s < stone ? 'stone' : 'nothing') + (b === mixed ? ' left the bedrock' : ' took bedrock') + ' | ' + (stone - s) + ' of ' + stone + ', ' + (mixed - b) + ' of ' + mixed;
        });
    }

    /** From the side, a little above. */
    function look() {
        return onServer(function (player) {
            var p = place(dragon), yaw = Old.mcc$get$rotationYaw(dragon) * Math.PI / 180.0;
            var x = p[0] + Math.cos(yaw) * 16.0 + Math.sin(yaw) * 6.0, z = p[2] + Math.sin(yaw) * 16.0 - Math.cos(yaw) * 6.0;
            player.teleportTo(player.serverLevel(), x, p[1] + 4.0, z, Math.atan2(-(p[0] - x), p[2] - z) * 180.0 / Math.PI, 18.0);
            return 'ok';
        });
    }

    /** One blast at the dragon itself, one at its head, one at its body: nothing, all of it, a quarter and one more. */
    function strike() {
        return onServer(function () {
            var blast = J(V + 'net.minecraft.util.DamageSource').setExplosionSource(null), out = 'STRUCK', on = {itself: dragon, head: dragon.dragonPartHead, body: dragon.dragonPartBody};
            for (var name in on) {
                var before = dragon.getHealth();
                dragon.mcc$entity.invulnerableTime = 0;
                on[name].attackEntityFrom(blast, 20.0);
                out += ' ' + name + ' ' + (before - dragon.getHealth()).toFixed(0);
            }
            return out;
        });
    }

    function slay() {
        return onServer(function () {
            dragon.mcc$entity.invulnerableTime = 0;
            dragon.dragonPartHead.attackEntityFrom(J(V + 'net.minecraft.util.DamageSource').setExplosionSource(null), 1000.0);
            return 'ok';
        });
    }

    function dying() {
        return onServer(function () {
            grave = place(dragon);
            return 'DYING ' + (dragon.mcc$entity.isRemoved() ? 'of one not in the world ' : '') + (OldDragon.mcc$get$deathTicks(dragon) > 0) + ' ' + dragon.getHealth();
        });
    }

    /** The way out with the egg on it, where it died, and its experience. */
    function gone() {
        return onServer(function (player) {
            var level = player.serverLevel(), eggs = 0, doors = 0, it = level.getAllEntities().iterator(), orbs = 0;
            for (var x = -6; x <= 6; x++) for (var z = -6; z <= 6; z++) for (var y = 55; y <= 75; y++) {
                var b = level.getBlockState(at(grave[0] + x, y, grave[2] + z)).getBlock();
                if (b === Blocks.DRAGON_EGG) eggs++;
                if (b === Blocks.END_PORTAL) doors++;
            }
            while (it.hasNext()) if (it.next() instanceof J('net.minecraft.world.entity.ExperienceOrb')) orbs++;
            return 'GONE ' + dragon.mcc$entity.isRemoved() + ' eggs ' + eggs + (doors > 0 ? ' way out' : ' no way out') + (orbs > 0 ? ' experience' : ' no experience');
        });
    }

    return {make: make, take: take, remember: remember, back: back, kind: kind, watch: watch, flew: flew, screen: screen, wall: wall, broke: broke, look: look, strike: strike, slay: slay, dying: dying, gone: gone};
})();
