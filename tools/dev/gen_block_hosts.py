"""Generates the host classes of hosted legacy blocks (1.7.10 and 1.12.2) from their shared block logic (the "core").

A legacy block lives in the modern game as one of two host classes with the same logic: a plain one (a Block) and a rail (a BaseRailBlock,
for mods' tracks, so minecarts, dispensers, mob pathing and other mods see a real rail). Java has one superclass, so the logic lives in the
core and each host forwards to it every method the core marks @HostOverride; the core reaches the host's own (super) implementations through
mcc$super$ bridges. For each version this script writes:

  <base interface>   what the core asks of a host (bridges) and the core's public methods on every host
  <plain host>
  <rail host>

  1.7.10: LegacyBlockCore     -> LegacyBlockHostBase, LegacyPlainBlockAdapter, LegacyRailBlockAdapter (shared type LegacyBlockAdapter)
  1.12.2: Legacy1122BlockCore -> Legacy1122BlockHostBase, Legacy1122PlainBlock, Legacy1122RailBlock (shared type Legacy1122Block)

Run after adding, removing or changing a @HostOverride method of a core (LegacyBlockHostsTest / Legacy1122BlockHostsTest fail until then):

  py -3 tools/dev/gen_block_hosts.py            (--check: only report hosts that are out of date)
"""

import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import javamembers as jm  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
MODERN_BLOCK = 'net.minecraft.world.level.block.Block'

# What Block itself does where BaseRailBlock does rail work of its own: a rail host falls back to these, never to the vanilla rail logic
# (the legacy track keeps its own placement, connections and drops). Keys: method name; values: body given the argument names.
RAIL_BLOCK_DEFAULTS = {
    'getShape': lambda a: 'return net.minecraft.world.phys.shapes.Shapes.block();',
    'canSurvive': lambda a: 'return true;',
    'onPlace': lambda a: '',
    'neighborChanged': lambda a: f'net.minecraft.network.protocol.game.DebugPackets.sendNeighborsUpdatePacket({a[1]}, {a[2]});',
    'onRemove': lambda a: f'if ({a[0]}.hasBlockEntity() && !{a[0]}.is({a[3]}.getBlock())) {a[1]}.removeBlockEntity({a[2]});',
    # a track waterlogs as a vanilla rail does (its states carry the waterlogged property)
    'getFluidState': lambda a: f'return {a[0]}.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED) ? net.minecraft.world.level.material.Fluids.WATER.getSource(false) '
                               f': net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();',
    # the shape is brought in line with the metadata (states saved before tracks were rails); a waterlogged track keeps its water flowing
    'updateShape': lambda a: f'if ({a[0]}.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)) '
                             f'{a[3]}.scheduleTick({a[4]}, net.minecraft.world.level.material.Fluids.WATER, net.minecraft.world.level.material.Fluids.WATER.getTickDelay({a[3]}));\n'
                             f'        return @RAILS@.synced(rail, {a[0]});',
}

# The signatures of those methods (visibility, return type, parameters), for a core that does not forward one: the rail host then overrides
# it with Block's behaviour itself, so BaseRailBlock's rail logic never applies.
RAIL_BLOCK_SIGNATURES = {
    'getShape': ('protected', 'net.minecraft.world.phys.shapes.VoxelShape', 'BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, '
                 'net.minecraft.world.phys.shapes.CollisionContext context'),
    'canSurvive': ('protected', 'boolean', 'BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos'),
    'onPlace': ('protected', 'void', 'BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving'),
    'neighborChanged': ('protected', 'void', 'BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighborBlock, BlockPos from, '
                        'boolean moving'),
    'onRemove': ('protected', 'void', 'BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving'),
    'getFluidState': ('protected', 'net.minecraft.world.level.material.FluidState', 'BlockState state'),
    'updateShape': ('protected', 'BlockState', 'BlockState state, net.minecraft.core.Direction direction, BlockState neighbor, '
                    'net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos'),
}


class Version:
    def __init__(self, label, pkg, core, base, shared, plain, rail, rails, legacy_rail, ctor_vis, no_super, plain_doc, rail_doc):
        self.label = label
        self.pkg = pkg
        self.pkg_dir = os.path.join(ROOT, 'src/main/java', pkg.replace('.', '/'))
        self.core = core            # the class holding the logic
        self.base = base            # generated interface: bridges + the core's public methods
        self.shared = shared        # the hand-written type both hosts implement
        self.plain = plain
        self.rail = rail
        self.rails = rails          # the rail answers of the version (shape, speed, pass callback...)
        self.legacy_rail = legacy_rail
        self.ctor_vis = ctor_vis
        # @HostOverride methods the host inherits only abstract (an interface method): no super to fall back to, no mcc$super$ bridge.
        # Values: the body run while the core is not yet set, given the argument names.
        self.no_super = no_super
        self.plain_doc = plain_doc
        self.rail_doc = rail_doc
        # a registry override (1.12's ForgeRegistry) can put another legacy block behind the host: the core is published again
        self.rebindable = label == '1.12.2'
        # 1.12's default state is the one the mod chose, and an item without subtypes still places metadata 0
        self.own_default = label == '1.12.2'
        self.banner = f'// Generated by tools/dev/gen_block_hosts.py from {core}. Do not edit: change the core and run the script.\n'


VERSIONS = [
    Version('1.7.10', 'org.kylebeep.legacyconnector.v1_7_10.adapter', 'LegacyBlockCore', 'LegacyBlockHostBase', 'LegacyBlockAdapter',
            'LegacyPlainBlockAdapter', 'LegacyRailBlockAdapter', 'LegacyRails', 'legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase',
            'protected', {},
            '/** A hosted 1.7.10 block as a plain modern block; the logic is {@link LegacyBlockCore}\'s. */\n',
            '/**\n * A hosted 1.7.10 track (a legacy {@code BlockRailBase}) as a modern rail: minecarts ride it (its shape, top speed and pass callback come\n'
            ' * from the legacy track, see {@link LegacyRails}), and dispensers, mob pathing and other mods see a rail. Its states hold the rail shape\n'
            ' * beside the metadata, kept in line both ways. Everything else is the shared logic of {@link LegacyBlockCore}.\n */\n'),
    Version('1.12.2', 'org.kylebeep.legacyconnector.v1_12_2.adapter', 'Legacy1122BlockCore', 'Legacy1122BlockHostBase', 'Legacy1122Block',
            'Legacy1122PlainBlock', 'Legacy1122RailBlock', 'Legacy1122Rails', 'legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase',
            'public', {
                # BonemealableBlock's
                'isValidBonemealTarget': lambda a: 'return false;',
                'isBonemealSuccess': lambda a: 'return false;',
                'performBonemeal': lambda a: '',
            },
            '/** A hosted 1.12.2 block as a plain modern block; the logic is {@link Legacy1122BlockCore}\'s. */\n',
            '/**\n * A hosted 1.12.2 track (a legacy {@code BlockRailBase}) as a modern rail: minecarts ride it (its shape, from the track\'s own\n'
            ' * {@code EnumRailDirection}, top speed and pass callback come from the legacy track, see {@link Legacy1122Rails}), and dispensers, mob\n'
            ' * pathing and other mods see a rail. Its states hold the rail shape beside the metadata, kept in line both ways. Everything else is the\n'
            ' * shared logic of {@link Legacy1122BlockCore}.\n */\n'),
]


def arg_names(params):
    names = []
    for p in jm.split_params(params):
        p = re.sub(r'@[\w.]+(\([^)]*\))?\s*', '', p).strip()
        names.append(p.split()[-1].replace('...', ''))
    return names


def read_core(v):
    path = os.path.join(v.pkg_dir, v.core + '.java')
    text = open(path, encoding='utf-8').read()
    imports = ''.join(l + '\n' for l in text.splitlines() if l.startswith('import '))
    bs, be = jm.class_body(text, v.core)
    mems, _ = jm.members(text[bs:be])
    overrides, api = [], []
    for m in mems:
        sig = jm.method_signature(m)
        if not sig:
            continue
        ann, mods, tparams, ret, name, params = sig
        if re.search(r'\bstatic\b', mods):
            continue
        entry = dict(mods=mods, tparams=tparams, ret=ret, name=name, params=' '.join(params.split()), args=arg_names(params))
        if re.search(r'@HostOverride\b', ann):
            entry['vis'] = 'public' if 'public' in mods else 'protected'
            overrides.append(entry)
        elif re.search(r'\bpublic\b', mods):
            api.append(entry)
    return imports, overrides, api


def tp(e):
    return (e['tparams'] + ' ') if e['tparams'] else ''


def call(e, target):
    return f"{target}{e['name']}({', '.join(e['args'])})"


def base_interface(v, imports, overrides, api):
    out = [f'package {v.pkg};\n\n', imports, '\n', v.banner,
           f'/**\n * What {{@link {v.core}}} asks of the modern block it is the logic of (the host\'s own implementations, as {{@code super}} gave\n'
           ' * them), and the core\'s public methods, on every host. Generated by {@code tools/dev/gen_block_hosts.py}.\n */\n',
           f'public interface {v.base} {{\n',
           '    /** The logic of this block; null only while the block is being constructed. */\n',
           f'    {v.core} mcc$core();\n\n',
           *([f'    /** Publishes another logic for this block (a registry override put another legacy block behind it). */\n',
              f'    void mcc$setCore({v.core} core);\n\n'] if v.rebindable else []),
           '    /** {@code Block.registerDefaultState}. */\n',
           '    void mcc$registerDefaultState(BlockState state);\n\n',
           '    /** A new host of this kind (entity block or not, rail or not) for another block of the same legacy block (a flattened member). */\n',
           f'    {v.shared} mcc$sibling(Block legacy, BlockBehaviour.Properties properties);\n\n',
           '    /** The state with what the host keeps beside the metadata (a rail\'s shape) brought in line with its metadata. */\n',
           '    default BlockState mcc$synced(BlockState state) {\n        return state;\n    }\n']
    seen = set()
    for e in overrides:
        key = (e['name'], e['params'])
        if key in seen or e['name'] in v.no_super:
            continue
        seen.add(key)
        out.append(f"\n    {tp(e)}{e['ret']} mcc$super${e['name']}({e['params']});\n")
    for e in api:
        ret = '' if e['ret'] == 'void' else 'return '
        if e['ret'] == 'boolean':  # the game asks block states such questions while the block is being constructed (no core yet)
            out.append(f"\n    default {tp(e)}boolean {e['name']}({e['params']}) {{\n        {v.core} c = mcc$core();\n"
                       f"        return c != null && {call(e, 'c.')};\n    }}\n")
            continue
        out.append(f"\n    default {tp(e)}{e['ret']} {e['name']}({e['params']}) {{\n        {ret}{call(e, 'mcc$core().')};\n    }}\n")
    out.append('}\n')
    return ''.join(out)


def host_class(v, imports, overrides, cls, rail):
    sup = 'BaseRailBlock' if rail else MODERN_BLOCK
    out = [f'package {v.pkg};\n\n', imports]
    if rail:
        out.append('import net.minecraft.world.level.block.BaseRailBlock;\nimport net.minecraft.world.level.block.state.properties.RailShape;\n')
        for imp in RAIL_IMPORTS:  # what the rail methods below name, when the core does not import it
            if f'import {imp};' not in imports:
                out.append(f'import {imp};\n')
    out += ['\n', v.banner, v.rail_doc if rail else v.plain_doc]
    out.append(f'public class {cls} extends {sup} implements {v.shared} {{\n')
    mod = 'volatile' if v.rebindable else 'final'
    if rail:
        out.append(f'    private {mod} {v.legacy_rail} rail;\n')
    out.append(f'    private {mod} {v.core} core;\n\n')
    out.append(f'    {v.ctor_vis} {cls}(Block legacy, BlockBehaviour.Properties properties) {{\n')
    out.append(f'        super({v.rails}.straight(legacy), properties);\n' if rail else '        super(properties);\n')
    if rail:
        out.append(f'        this.rail = ({v.legacy_rail}) legacy;\n')
    out.append(f'        this.core = new {v.core}(this, legacy);\n    }}\n\n')
    out.append(f'    @Override\n    public {v.core} mcc$core() {{\n        return core;\n    }}\n\n')
    if v.rebindable:
        out.append(f'    @Override\n    public void mcc$setCore({v.core} core) {{\n')
        if rail:
            out.append(f'        if (core.legacy() instanceof {v.legacy_rail} r) this.rail = r;\n')
        out.append('        this.core = core;\n    }\n\n')
    out.append('    @Override\n    public void mcc$registerDefaultState(BlockState state) {\n'
               + ('        registerDefaultState(state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false));\n' if rail else '        registerDefaultState(state);\n')
               + '    }\n\n')
    out.append(f'    @Override\n    public {v.shared} mcc$sibling(Block legacy, BlockBehaviour.Properties properties) {{\n        return new {cls}(legacy, properties);\n    }}\n\n')
    out.append(f'    @Override\n    protected void createBlockStateDefinition(StateDefinition.Builder<{MODERN_BLOCK}, BlockState> builder) {{\n'
               f'        {v.core}.defineStates(builder);\n')
    if rail:
        out.append(f'        builder.add({v.rails}.SHAPE, net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);\n')
    out.append('    }\n')
    if rail:
        out.append(RAIL_EXTRAS.replace('LegacyRails', v.rails).replace('PLACED', 'stateForMeta(0)' if v.own_default else 'defaultBlockState()'))
    elif v.own_default:
        out.append(PLAIN_PLACEMENT)
    for e in overrides:
        a = e['args']
        void = e['ret'] == 'void'
        fallback = None
        if e['name'] in v.no_super:
            fallback = v.no_super[e['name']](a)
        elif rail and e['name'] in RAIL_BLOCK_DEFAULTS:
            fallback = RAIL_BLOCK_DEFAULTS[e['name']](a)
        out.append(f"\n    @Override\n    {e['vis']} {tp(e)}{e['ret']} {e['name']}({e['params']}) {{\n")
        if rail and e['name'] == 'onPlace':
            # a shape set without the metadata (vanilla's rail logic connecting a vanilla rail to the track) goes into the metadata first
            out.append(f"        if ({v.rails}.syncMetaToShape(this, {a[0]}, {a[1]}, {a[2]}, {a[3]})) return;\n")
        out.append(f'        {v.core} c = core;\n')
        if fallback is not None:
            out.append(f"        if (c == null) {{\n            {fallback}\n{'            return;' + chr(10) if void else ''}        }}\n" if fallback else
                       '        if (c == null) return;\n')
            out.append(f"        {'' if void else 'return '}{call(e, 'c.')};\n")
        elif void:
            out.append(f"        if (c == null) {call(e, 'super.')};\n        else {call(e, 'c.')};\n")
        else:
            out.append(f"        return c == null ? {call(e, 'super.')} : {call(e, 'c.')};\n")
        out.append('    }\n')
    forwarded = {e['name'] for e in overrides}
    for name in RAIL_BLOCK_DEFAULTS if rail else ():
        if name in forwarded:
            continue
        vis, ret, params = RAIL_BLOCK_SIGNATURES[name]
        a = arg_names(params)
        if name == 'onPlace':
            out.append(f"\n    /** Block's own (the core does not forward it), after a shape set without the metadata went into the metadata. */\n"
                       f"    @Override\n    {vis} {ret} {name}({params}) {{\n"
                       f"        {v.rails}.syncMetaToShape(this, {a[0]}, {a[1]}, {a[2]}, {a[3]});\n    }}\n")
        else:
            out.append(f"\n    /** Block's own (the core does not forward it), not BaseRailBlock's rail logic. */\n"
                       f"    @Override\n    {vis} {ret} {name}({params}) {{\n        {RAIL_BLOCK_DEFAULTS[name](a)}\n    }}\n")
    seen = set()
    for e in overrides:
        key = (e['name'], e['params'])
        if key in seen or e['name'] in v.no_super:
            continue
        seen.add(key)
        void = e['ret'] == 'void'
        if rail and e['name'] in RAIL_BLOCK_DEFAULTS:
            body = RAIL_BLOCK_DEFAULTS[e['name']](e['args'])
        else:
            body = f"{'' if void else 'return '}{call(e, 'super.')};"
        out.append(f"\n    @Override\n    public {tp(e)}{e['ret']} mcc$super${e['name']}({e['params']}) {{\n        {body}\n    }}\n")
    out.append('}\n')
    return ''.join(out).replace('@RAILS@', v.rails)


PLAIN_PLACEMENT = '''
    /** The state of metadata 0, which 1.12.2's {@code Block.getStateForPlacement} makes of an item without subtypes: not always the default state. */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return stateForMeta(0);
    }
'''


RAIL_IMPORTS = ['net.minecraft.core.BlockPos', 'net.minecraft.core.Direction', 'net.minecraft.world.level.BlockGetter', 'net.minecraft.world.level.Level',
                'net.minecraft.world.level.LevelAccessor', 'net.minecraft.world.level.block.state.BlockState']

RAIL_EXTRAS = '''
    private static final com.mojang.serialization.MapCodec<BaseRailBlock> CODEC = com.mojang.serialization.MapCodec.unit(() -> {
        throw new UnsupportedOperationException("a legacy track is built by its mod, not decoded");
    });

    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseRailBlock> codec() {
        return CODEC;
    }

    @Override
    public net.minecraft.world.level.block.state.properties.Property<RailShape> getShapeProperty() {
        return LegacyRails.SHAPE;
    }

    @Override
    public BlockState mcc$synced(BlockState state) {
        return LegacyRails.synced(rail, state);
    }

    @Override
    public RailShape getRailDirection(BlockState state, BlockGetter level, BlockPos pos, @javax.annotation.Nullable net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        return LegacyRails.shape(rail, state, level, pos, cart);
    }

    @Override
    public boolean isValidRailShape(RailShape shape) {
        return !isStraight() || !LegacyRails.isCurve(shape);
    }

    @Override
    public float getRailMaxSpeed(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        return LegacyRails.maxSpeed(rail, level, pos, cart);
    }

    @Override
    public void onMinecartPass(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        LegacyRails.pass(rail, level, pos, cart);
    }

    @Override
    public boolean isFlexibleRail(BlockState state, BlockGetter level, BlockPos pos) {
        return LegacyRails.flexible(rail, level, pos);
    }

    @Override
    public boolean canMakeSlopes(BlockState state, BlockGetter level, BlockPos pos) {
        return LegacyRails.slopes(rail, level, pos);
    }

    /**
     * Block's own placement (the legacy track's item places it and its code shapes it), not the vanilla rail's; waterlogged in water, as a
     * vanilla rail is.
     */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return PLACED.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,
                context.getLevel().getFluidState(context.getClickedPos()).getType() == net.minecraft.world.level.material.Fluids.WATER);
    }

'''


def main():
    check = '--check' in sys.argv
    stale = []
    for v in VERSIONS:
        imports, overrides, api = read_core(v)
        files = {
            v.base + '.java': base_interface(v, imports, overrides, api),
            v.plain + '.java': host_class(v, imports, overrides, v.plain, False),
            v.rail + '.java': host_class(v, imports, overrides, v.rail, True),
        }
        changed = []
        for name, text in files.items():
            path = os.path.join(v.pkg_dir, name)
            old = open(path, encoding='utf-8', newline='').read().replace('\r\n', '\n') if os.path.exists(path) else None  # checkouts may be CRLF
            if old != text:
                changed.append(name)
                if not check:
                    with open(path, 'w', encoding='utf-8', newline='\n') as f:
                        f.write(text)
        stale += changed
        print(f'{v.label}: {len(overrides)} forwarded methods, {len(api)} core methods on the hosts; ' + (
            ('out of date: ' + ', '.join(changed)) if check and changed else ('written: ' + ', '.join(changed)) if changed else 'up to date'))
    sys.exit(1 if check and stale else 0)


if __name__ == '__main__':
    main()
