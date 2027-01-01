// A quarry of QuarryPlus for 1.12.2 whose ticket holds only the chunk it stands in, with its whole area in the chunks beside it (quarry1122-edge-of-ticket.txt).
Q12 = (function () {
    var o = {}, BP = Java.type('net.minecraft.core.BlockPos'), AT = new BP(1007, 101, 0), TOP = 100, BOTTOM = 80, AT_CHUNK = Java.type('net.minecraft.world.level.ChunkPos').asLong(62, 0);
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.overworld()); } catch (e) { r = 'error ' + e; } });
        log.info('Q12 ' + r);
        return r;
    }
    function field(q, name) {
        for (var c = q.getClass(); c !== null; c = c.getSuperclass()) {
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f; } catch (e) { /* the next one up */ }
        }
        throw 'no field ' + name;
    }
    function of(q, name) { return field(q, name).get(q); }
    /** Loads nothing: the quarry's chunk has to be there by itself. */
    function quarry(level) {
        var chunk = level.getChunkSource().getChunkNow(AT.getX() >> 4, AT.getZ() >> 4);
        if (chunk === null) throw 'the chunk of the quarry is not loaded';
        var b = chunk.getBlockEntities().get(AT);
        if (b === null) throw 'no quarry, ' + chunk.getBlockState(AT);
        return b.legacy();
    }
    function beside(level) { return [-1, 0].map(function (z) { return level.getChunkSource().getChunkNow(63, z) !== null ? 'loaded' : 'not loaded'; }).join(', '); }
    function where(q) { return of(q, 'targetX') + ' ' + of(q, 'targetY') + ' ' + of(q, 'targetZ'); }
    o.power = function () {
        return call(function (level) {
            var q = quarry(level);
            q.setStoredEnergy(java.lang.Long.valueOf('1000000000000000'));
            field(q, 'yLevel').setInt(q, BOTTOM);
            field(q, 'efficiency').setByte(q, 3);
            return 'AREA ' + (of(q, 'xMin') > 1007 && of(q, 'xMin') >> 4 === 63 && of(q, 'xMax') >> 4 === 63 && of(q, 'zMin') >> 4 === -1 && of(q, 'zMax') >> 4 === 0 ? 'beside' : of(q, 'xMin') + '..' + of(q, 'xMax') + ' ' + of(q, 'zMin') + '..' + of(q, 'zMax'));
        });
    };
    /** Where the quarry is and what it does, without a look at the land. */
    o.state = function () {
        return call(function (level) {
            var q = quarry(level);
            q.setStoredEnergy(java.lang.Long.valueOf('1000000000000000'));
            return 'STATE ' + q.G_getNow() + ' at ' + where(q) + ', beside it ' + beside(level);
        });
    };
    /** The layers it is done with: what is left standing there was passed over. This look loads the land. */
    o.land = function () {
        return call(function (level) {
            var q = quarry(level), now = '' + q.G_getNow(), y = of(q, 'targetY'), left = 0, dug = 0, done = now === 'NONE' || now === 'NOT_NEED_BREAK';
            for (var x = of(q, 'xMin') + 1; x < of(q, 'xMax'); x++) for (var z = of(q, 'zMin') + 1; z < of(q, 'zMax'); z++) for (var h = BOTTOM; h <= TOP; h++) {
                if (level.getBlockState(new BP(x, h, z)).isAir()) dug++;
                else if (now !== 'NOT_NEED_BREAK' && (done || h > y)) left++;
            }
            return 'LAND ' + (dug > 0 ? 'dug' : 'nothing dug') + ', passed over ' + left + ' (' + now + ' at ' + where(q) + ', ' + dug + ' dug)';
        });
    };
    o.placed = function () { return call(function (level) { return 'PLACED ' + level.getBlockState(AT).getBlock(); }); };
    /** Gives its ticket back, so that its chunk can go. */
    o.letGo = function () {
        return call(function (level) {
            var q = quarry(level), f = field(q, 'chunkTicket'), t = f.get(q);
            if (t === null) return 'TICKET none';
            Java.type('legacyconnector.v1_12_2.net.minecraftforge.common.ForgeChunkManager').releaseTicket(t);
            f.set(q, null);
            return 'TICKET given back';
        });
    };
    o.gone = function () {
        return call(function (level) { return 'GONE quarry ' + (level.getChunkSource().getChunkNow(62, 0) === null) + ', beside it ' + beside(level); });
    };
    /**
     * Loads the chunk of the quarry alone and ticks it there 200 times at once, as a server does that is behind with its ticks: it takes no arriving chunk in meanwhile, so
     * the chunks of the area are not there. A chunk ticks only when its mobs are read as well, so that is waited for first. The quarry switched itself off as its
     * chunk went (TileBasic.onChunkUnload puts the tile entity back with its mode NONE), so it is switched on again before.
     */
    o.alone = function () {
        return call(function (level) {
            var source = level.getChunkSource();
            level.setChunkForced(62, 0, true);
            var m = source.getClass().getDeclaredMethod('runDistanceManagerUpdates');
            m.setAccessible(true);
            m.invoke(source);
            var q = quarry(level), now = field(q, 'now');
            now.set(q, now.getType().getField('MOVE_HEAD').get(null));
            q.setStoredEnergy(java.lang.Long.valueOf('1000000000000000'));
            var mobs = field(level, 'entityManager').get(level), ticks = null;
            for (var i = 0; i < 500 && !level.areEntitiesLoaded(AT_CHUNK); i++) { java.lang.Thread.sleep(10); mobs.tick(); }
            for (var c = level.getClass(); c !== null && ticks === null; c = c.getSuperclass()) {
                try { ticks = c.getDeclaredMethod('tickBlockEntities'); ticks.setAccessible(true); } catch (e) { /* the next one up */ }
            }
            var r = 'ALONE ' + q.G_getNow() + ', mobs ' + (level.areEntitiesLoaded(AT_CHUNK) ? 'read' : 'not read') + ', beside it ' + beside(level);
            for (var n = 0; n < 200; n++) ticks.invoke(level);
            r += ', then ' + q.G_getNow() + ' at ' + where(q) + ', beside it ' + beside(level);
            o.was = r;
            return r;
        });
    };
    return o;
})();
