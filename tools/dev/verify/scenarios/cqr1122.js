// Steps of the scenario cqr1122-dungeon: generates a dungeon of Chocolate Quest Repoured by its name and counts what stands there. Needs real1122.js (R).
var C = (function () {
    var BP = Java.type("net.minecraft.core.BlockPos"), Doors = Java.type("net.minecraft.world.level.block.DoorBlock");
    function generate(name, x, y, z) {
        return R.onServer(function (p) {
            var registry = R.type("team.cqr.cqrepoured.world.structure.generation.DungeonRegistry").getInstance();
            var dungeon = registry.getDungeon(name);
            if (!dungeon) return "NO DUNGEON " + name;
            var world = R.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122").wrap(p.serverLevel());
            var how = R.type("team.cqr.cqrepoured.world.structure.generation.DungeonDataManager$DungeonSpawnType").DUNGEON_PLACER_ITEM;
            var Random = Java.type("java.util.Random");
            dungeon.generate(world, x | 0, y | 0, z | 0, new Random(938), how);
            return "STARTED";
        });
    }
    /** Blocks from the ground up in the square of 160 around the place, and door halves that do not agree. */
    function count(x0, y0, z0) {
        return R.onServer(function (p) {
            var l = p.serverLevel(), at = new BP.MutableBlockPos(), blocks = 0, bad = 0;
            for (var x = x0 - 80; x < x0 + 80; x++) for (var z = z0 - 80; z < z0 + 80; z++) for (var y = y0; y < y0 + 150; y++) {
                var s = l.getBlockState(at.set(x | 0, y | 0, z | 0));
                if (s.isAir()) continue;
                blocks++;
                if (s.getBlock() instanceof Doors) {
                    var lower = String(s.getValue(Doors.HALF)) === "lower";
                    var o = l.getBlockState(at.set(x | 0, (y + (lower ? 1 : -1)) | 0, z | 0));
                    if (o.getBlock() !== s.getBlock() || String(o.getValue(Doors.HALF)) === String(s.getValue(Doors.HALF))
                            || o.getValue(Doors.FACING) !== s.getValue(Doors.FACING) || o.getValue(Doors.HINGE) !== s.getValue(Doors.HINGE)) bad++;
                }
            }
            return "BLOCKS " + blocks + " BADDOORS " + bad + " ";
        });
    }
    /** Whether the two counts are of the same building: within 2 in 100 (what grows, falls or flows differs). */
    function same(near, far) {
        var a = Number(String(near).split(" ")[1]), b = Number(String(far).split(" ")[1]);
        return String(a > 1000 && Math.abs(a - b) <= a / 50) + " NEAR " + a + " FAR " + b;
    }
    /**
     * One line for each link between a mob of the mod and the player, so that a run names the one that breaks: target, sight, faction, the tasks that
     * run, the navigator's way (read without the sync), the game's way, the move control and the speed. A link that throws says so.
     */
    function trace() {
        return R.onServer(function (p) {
            var mobs = p.serverLevel().getEntitiesOfClass(Java.type("net.minecraft.world.entity.Mob").class, p.getBoundingBox().inflate(40)), e = null;
            for (var i = 0; i < mobs.size(); i++) if (String(mobs.get(i).getType()).indexOf("cqrepoured") >= 0) e = mobs.get(i);
            if (e === null) return "TRACE no mob";
            var h = e["mcc$legacy"](), out = [];
            var lp = R.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(p);
            function link(name, f) { try { out.push(name + "=" + f()); } catch (x) { out.push(name + "=ERR " + x); } }
            function running(list) {
                var names = [], it = R.field(h, list)["mcc$executing"]().iterator();
                while (it.hasNext()) names.push(R.field(it.next(), "action").getClass().getSimpleName());
                return "[" + names.join(",") + "]";
            }
            function way(path) { return path === null ? "none" : path.getCurrentPathIndex() + "/" + path.getCurrentPathLength(); }
            link("pos", function () { return e.getX().toFixed(2) + "," + e.getY().toFixed(2) + "," + e.getZ().toFixed(2) + " age " + e.tickCount; });
            link("onGround", function () { return e.onGround(); });
            link("noAI", function () { return e.isNoAi(); });
            link("yawHead", function () { return e.getYHeadRot().toFixed(0); });
            link("faction", function () { var f = h.getFaction(); return f ? f.getName() : "none"; });
            link("enemy", function () { return R.type("team.cqr.cqrepoured.entity.ai.target.TargetUtil").isEnemyCheckingLeaders(h, lp); });
            link("sees", function () { return h.getEntitySenses().canSee(lp); });
            link("inView", function () { return h.isEntityInFieldOfView(lp); });
            link("inRange", function () { return h.isInSightRange(lp); });
            link("target", function () { var t = h.getAttackTarget(); return t ? t.getClass().getSimpleName() : "none"; });
            link("targetTasks", function () { return running("targetTasks"); });
            link("tasks", function () { return running("tasks"); });
            link("navigator", function () { return h.getNavigator().getClass().getSimpleName(); });
            link("canNavigate", function () { return h.getNavigator()["mcc$canNavigate"](); });
            link("legacyPath", function () { return way(R.field(h.getNavigator(), "currentPath")); });
            link("legacySpeed", function () { return R.field(h.getNavigator(), "speed"); });
            link("gamePath", function () { var g = e.getNavigation().getPath(); return g === null ? "none" : g.getNextNodeIndex() + "/" + g.getNodeCount(); });
            link("gameNav", function () { return e.getNavigation().getClass().getName(); });
            link("wanted", function () {
                var m = e.getMoveControl();
                return m.hasWanted() + " " + m.getWantedX().toFixed(1) + "," + m.getWantedZ().toFixed(1) + " x" + m.getSpeedModifier().toFixed(2);
            });
            link("speed", function () { return e.getSpeed().toFixed(3) + " zza " + e.zza.toFixed(3); });
            link("attribute", function () { return e.getAttributeValue(Java.type("net.minecraft.world.entity.ai.attributes.Attributes").MOVEMENT_SPEED); });
            // last, as it runs the mod's own search
            link("search", function () { return way(h.getNavigator().getPathToEntityLiving(lp)); });
            var line = "TRACE " + out.join(" | ");
            log.info(line);
            return line;
        });
    }
    /** Whether the player has lost health, with what the mob holds and what hurt him last (the game keeps that for 2 seconds). */
    function health() {
        return R.onServer(function (p) {
            var mobs = p.serverLevel().getEntitiesOfClass(Java.type("net.minecraft.world.entity.Mob").class, p.getBoundingBox().inflate(40)), e = null;
            for (var i = 0; i < mobs.size(); i++) if (String(mobs.get(i).getType()).indexOf("cqrepoured") >= 0) e = mobs.get(i);
            var source = p.getLastDamageSource(), by = source === null ? null : source.getEntity();
            return "HURT " + (p.getHealth() < p.getMaxHealth()) + " health " + p.getHealth().toFixed(1) + "/" + p.getMaxHealth().toFixed(0)
                + " held " + (e === null ? "no mob" : e.getMainHandItem().isEmpty() ? "nothing" : String(e.getMainHandItem()))
                + " lastDamage " + (source === null ? "none" : source.getMsgId() + " by " + (by === null ? "nobody" : String(by.getType())));
        });
    }
    return { generate: generate, count: count, same: same, trace: trace, health: health };
})();
