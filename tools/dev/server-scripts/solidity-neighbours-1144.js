// Holes in the world and light behind blocks of 1.13.2 / 1.14.4 mods (v1_14_4/migrate/Occlusion1144), for -PserverTickScript. No client needed: the
// question "is the face of the stone beside it drawn" is Block.shouldRenderFace, which a server answers too, and light is the server's own engine.
// Run: MINECRAFT_EULA=true python3 tools/dev/verify/ci_suite.py owed-solidity1144 (verify.sh alone does not start a suite's script)
//  1. every state of every such block: BlockState.canOcclude must be the block's own old answer (its isSolid method, else Minecraft 1.14.4's rule).
//  2. the default state of each, placed in a sealed stone box: glowstone | block | air. A block that is not solid must leave all four stone faces beside
//     it drawn (else a hole); a solid full cube must hide them. The light in the air cell must be what the block's own light value lets through.
// Six vanilla blocks go through part 2 as a control: when one of them fails, the script or the box is wrong, not the layer.
// Not covered: a block that calls itself solid although its texture has holes (only a client shows that; the mod did the same on 1.14.4).
// Logs "SOLIDITY FAIL ..." per defect (at most 60), "SOLIDITY <mod>: ..." per mod and "SOLIDITY TOTAL ... PASS|FAIL"; "SOLIDITY NOTHING" without such mods.
var SOL = typeof SOL === 'undefined' ? null : SOL;
(function () {
  var Pos = Java.type('net.minecraft.core.BlockPos'), Dir = Java.type('net.minecraft.core.Direction');
  var Blocks = Java.type('net.minecraft.world.level.block.Blocks'), Block = Java.type('net.minecraft.world.level.block.Block');
  var Liquid = Java.type('net.minecraft.world.level.block.LiquidBlock'), Layer = Java.type('net.minecraft.world.level.LightLayer');
  var Reg = Java.type('net.minecraft.core.registries.BuiltInRegistries');
  var Rule = Java.type('org.kylebeep.legacyconnector.v1_14_4.migrate.Occlusion1144');
  var Source = Java.type('org.kylebeep.legacyconnector.v1_14_4.migrate.Occlusion1144$Source');
  var Callers = Java.type('org.kylebeep.legacyconnector.util.LegacyCallers');
  // A block's own class is never looked into by the script: for a call on it Nashorn loads every public class nested in it, and Cyclic's BlockSound nests a
  // client sound, which a server refuses (as it did on 1.14.4). So calls on a mod's block go through the method of the game's class.
  var ObjectClass = Java.type('java.lang.Object').class, StateClass = Java.type('net.minecraft.world.level.block.state.BlockState').class;
  var GET_CLASS = ObjectClass.getMethod('getClass'), DEFAULT_STATE = Block.class.getMethod('defaultBlockState');
  var DEFINITION = Block.class.getMethod('getStateDefinition'), OWN_ANSWER = Source.class.getMethod('canOcclude', StateClass);
  function defaultState(block) { return DEFAULT_STATE.invoke(block); }
  var BATCH = 256, WAIT = 30, Y = 220;
  var level = server.overworld(), stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
  function per(id) { var ns = id.split(':')[0]; return SOL.per[ns] || (SOL.per[ns] = { blocks: 0, solid: 0, placed: 0, gone: 0, bad: 0 }); }
  function fail(id, text) { per(id).bad++; if (SOL.fails++ < 60) log.info('SOLIDITY FAIL ' + id + ': ' + text); }
  function own(block, state) {
    if (block instanceof Source) {
      try { return OWN_ANSWER.invoke(block, state); } catch (e) {
        if (!(e instanceof Java.type('java.lang.AbstractMethodError')) && !(e.getCause && e.getCause() instanceof Java.type('java.lang.AbstractMethodError'))) throw e;
      }
    }
    return Rule.superCanOcclude(block, state);
  }
  // cells of 5 x 3 x 3 (the box), 8 per row, 8 rows, 4 floors: chunks 0..2 only
  function cell(i) { return new Pos(1 + (i % 8) * 5, Y + Math.floor(i / 64) * 3, 1 + (Math.floor(i / 8) % 8) * 3); }

  if (tick === 0) {
    SOL = { list: [], per: {}, fails: 0, at: 0, placed: [], due: 20, done: false };
    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), 'forceload add 0 0 47 47');
    [Blocks.STONE, Blocks.GLASS, Blocks.OAK_LEAVES, Blocks.ICE, Blocks.STONE_SLAB, Blocks.OAK_FENCE].forEach(function (b) {
      SOL.list.push({ id: '' + Reg.BLOCK.getKey(b), block: b, want: b.defaultBlockState().canOcclude() });
    });
    var it = Reg.BLOCK.iterator();
    while (it.hasNext()) {
      var block = it.next(), v = '' + Callers.sourceVersion(GET_CLASS.invoke(block));
      if (v.indexOf('1.14') !== 0 && v.indexOf('1.13') !== 0) continue;
      var id = '' + Reg.BLOCK.getKey(block);
      per(id).blocks++;
      try {
        var states = DEFINITION.invoke(block).getPossibleStates().iterator(), wrong = 0, first = null;
        while (states.hasNext()) {
          var s = states.next();
          if (s.canOcclude() !== own(block, s)) { wrong++; if (first === null) first = s; }
        }
        if (wrong > 0) fail(id, wrong + ' states do not have the block\'s own answer, first ' + first);
        var want = own(block, defaultState(block));
        if (want) per(id).solid++;
        if (!(block instanceof Liquid)) SOL.list.push({ id: id, block: block, want: want });
      } catch (e) { fail(id, 'asking it threw ' + e); }
    }
    if (SOL.list.length === 6) log.info('SOLIDITY NOTHING: no block of a 1.13.2 or 1.14.4 mod');
    return;
  }
  if (SOL === null || SOL.done || tick < SOL.due) return;

  SOL.placed.forEach(function (c) {
    var state = level.getBlockState(c.pos);
    if (state !== c.state) { per(c.id).gone++; return; } // it fell, burned out or replaced itself: nothing to ask
    try {
      per(c.id).placed++;
      var full = Block.isShapeFullBlock(state.getOcclusionShape(level, c.pos)), hidden = [];
      [Dir.UP, Dir.DOWN, Dir.NORTH, Dir.SOUTH].forEach(function (d) {
        var beside = c.pos.relative(d);
        if (!Block.shouldRenderFace(stone, level, beside, d.getOpposite(), c.pos)) hidden.push('' + d);
      });
      if (!c.want && hidden.length > 0) fail(c.id, 'hole, not solid but hides the stone ' + hidden.join(', '));
      if (c.want && full && hidden.length < 4) fail(c.id, 'solid full cube but hides only ' + hidden.length + ' of 4 stone faces');
      var blocks = state.getLightBlock(level, c.pos), shines = state.getLightEmission(level, c.pos);
      if (c.want && full && blocks < 15 && c.id.indexOf('minecraft:') === 0) fail(c.id, 'control: solid full cube lets light through');
      // a solid block with a partial shape may stop light by its faces: only the two clear cases are compared
      if (!c.want || (full && blocks >= 15)) {
        var light = level.getBrightness(Layer.BLOCK, c.pos.east()), expect = Math.max(0, shines - 1, 15 - Math.max(1, blocks) - 1);
        if (light !== expect) fail(c.id, 'light behind it is ' + light + ', its own values (blocks ' + blocks + ', shines ' + shines + ') give ' + expect);
      }
    } catch (e) { fail(c.id, 'the check threw ' + e); }
  });
  SOL.placed = [];

  for (var i = 0; i < BATCH; i++) {
    var p = cell(i), entry = SOL.at < SOL.list.length ? SOL.list[SOL.at++] : null;
    for (var x = 0; x < 5; x++) for (var y = 0; y < 3; y++) for (var z = 0; z < 3; z++) level.setBlock(p.offset(x, y, z), stone, 18);
    if (entry === null) continue;
    var at = p.offset(2, 1, 1), put = defaultState(entry.block);
    level.setBlock(at.west(), Blocks.GLOWSTONE.defaultBlockState(), 18);
    level.setBlock(at.east(), air, 18);
    try {
      level.setBlock(at, put, 18);
      SOL.placed.push({ id: entry.id, pos: at, state: put, want: entry.want });
    } catch (e) { fail(entry.id, 'placing it threw ' + e); }
  }
  SOL.due = tick + WAIT;
  if (SOL.placed.length > 0) return;
  SOL.done = true;
  var checked = 0;
  for (var ns in SOL.per) {
    var r = SOL.per[ns];
    checked += r.placed;
    log.info('SOLIDITY ' + ns + ': ' + r.blocks + ' blocks, ' + r.solid + ' solid, ' + r.placed + ' placed and checked, ' + r.gone + ' gone, ' + r.bad + ' defects');
  }
  log.info('SOLIDITY TOTAL ' + (SOL.list.length - 6) + ' blocks and 6 controls, ' + checked + ' checked in the world, ' + SOL.fails + ' defects: ' + (SOL.fails === 0 && checked > 6 ? 'PASS' : 'FAIL'));
})();
