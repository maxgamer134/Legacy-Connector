// Block states as an earlier build of the layer saved them (the one property "meta"), read by each mod's own code.
var srT = Java.type, srMc = srT('net.minecraft.client.Minecraft').getInstance(), srNBT = srT('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound'),
    srList = srT('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList'), srBP = srT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'), srBlock = srT('legacyconnector.v1_12_2.net.minecraft.block.Block');
function srOn(f) {
    var out = 'not run', s = srMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s.overworld())); } catch (e) { out = 'error ' + e; } });
    return out;
}
function srWorld(level) { return srT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(level); }
function srTile(level, x, z) { return srWorld(level).getTileEntity(new srBP(x, 151, z)); }
// Immersive Engineering: three blocks of a feedthrough insulator along z, with a hay bale on its side as the block in the middle
function srFeedthrough(x) {
    return srOn(function(l) {
        var world = srWorld(l), M = srT('blusunrize.immersiveengineering.common.blocks.metal.BlockTypes_Connector'), S = srT('legacyconnector.v1_12_2.net.minecraft.util.EnumFacing').SOUTH;
        var state = srT('blusunrize.immersiveengineering.common.IEContent').blockConnectors.getStateFromMeta(M.FEEDTHROUGH.getMeta()).withProperty(srT('blusunrize.immersiveengineering.api.IEProperties').FACING_ALL, S);
        [-1, 0, 1].forEach(function(offset) {
            world.setBlockState(new srBP(x, 151, offset), state, 3);
            var t = srTile(l, x, offset);
            t.reference = srT('blusunrize.immersiveengineering.api.energy.wires.WireType').COPPER;
            t.stateForMiddle = srBlock.getBlockFromName('minecraft:hay_block').getStateFromMeta(0);
            t.offset = offset;
            t.setFacing(S);
            t.markDirty();
        });
        return 'built ' + srTile(l, x, 0).stateForMiddle;
    });
}
function srEarlierMiddle(x, name, meta) {
    return srOn(function(l) {
        [-1, 0, 1].forEach(function(z) {
            var t = srTile(l, x, z), tag = t.writeToNBT(new srNBT()), middle = new srNBT();
            middle.setString('block', name);
            middle.setString('meta', String(meta));
            tag.setTag('middle', middle);
            t.readFromNBT(tag);
            t.markDirty();
            t.markContainingBlockForUpdate(null);
        });
        return 'read ' + srTile(l, x, 0).stateForMiddle;
    });
}
function srMiddles(level, xs) { return xs.map(function(x) { return srTile(level, x, 0).stateForMiddle; }).join(' '); }
function srServer(xs) { return srOn(function(l) { return 'server ' + srMiddles(l, xs); }); }
function srClient(xs) { try { return 'client ' + srMiddles(srMc.level, xs); } catch (e) { return 'client error ' + e; } }
// Astral Sorcery: the blocks an architect wand holds, and the changes a structure keeps
function srAstral(name, meta) {
    var tag = new srNBT(), list = new srList(), property = new srNBT();
    property.setString('property', 'meta');
    property.setString('value', String(meta));
    list.appendTag(property);
    tag.setString('registryName', name);
    tag.setTag('properties', list);
    return tag;
}
function srWand() {
    return srOn(function(l) {
        var H = srT('hellfirepvp.astralsorcery.common.util.nbt.NBTHelper'), stack = new (srT('legacyconnector.v1_12_2.net.minecraft.item.ItemStack'))(srT('hellfirepvp.astralsorcery.common.lib.ItemsAS').architectWand), list = new srList();
        list.appendTag(srAstral('minecraft:carpet', 14));
        list.appendTag(srAstral('minecraft:hay_block', 8));
        H.getPersistentData(stack).setTag('storedStates', list);
        var out = [];
        srT('hellfirepvp.astralsorcery.common.item.ItemBlockStorage').getMappedStoredStates(stack).entrySet().forEach(function(e) { out.push(e.getKey() + ' ' + e.getValue().getItemDamage()); });
        return 'wand ' + out.join(' ');
    });
}
function srChanges() {
    return srOn(function(l) {
        var H = srT('hellfirepvp.astralsorcery.common.util.nbt.NBTHelper'), one = new srNBT(), list = new srList(), tag = new srNBT(), set = new (srT('hellfirepvp.astralsorcery.common.structure.change.BlockStateChangeSet'))();
        H.writeBlockPosToNBT(new srBP(1, 2, 3), one);
        one.setTag('oldState', srAstral('minecraft:hay_block', 4));
        one.setTag('newState', srAstral('minecraft:black_glazed_terracotta', 1));
        list.appendTag(one);
        tag.setTag('changeList', list);
        set.readFromNBT(tag);
        var out = [];
        set.getChanges().forEach(function(c) { out.push(c.oldState + ' ' + c.newState); });
        return 'changes ' + out.join(' ');
    });
}
// RTSBuilding: a state of a saved blueprint, and one of a job that takes blocks down
function srRts(type, method, name, meta) {
    return srOn(function(l) {
        var tag = new srNBT(), properties = new srNBT(), m = srT(type).class.getDeclaredMethod(method, srNBT.class);
        properties.setString('meta', String(meta));
        tag.setString('Name', name);
        tag.setTag('Properties', properties);
        m.setAccessible(true);
        var r = m.invoke(null, [tag]);
        if (method == 'readState') { var s = r.getClass().getDeclaredMethod('state'); s.setAccessible(true); r = s.invoke(r); }
        return 'rts ' + r;
    });
}
// Modular Machinery: a machine of a file in config, whose bonus block is a hay bale lying on its side (x), above the controller
function srMachineFile() {
    var F = srT('java.nio.file.Files'), dir = srMc.gameDirectory.toPath().resolve('config/modularmachinery/machinery');
    F.createDirectories(dir);
    F.writeString(dir.resolve('bale_press.json'), JSON.stringify({ registryname: 'bale_press', localizedname: 'Bale Press',
        modifiers: [{ elements: 'minecraft:hay_block@4', x: 0, y: 1, z: 0, description: 'A bale on its side', modifier: { io: 'output', target: 'item', operation: 1, multiplier: 2.0 } }],
        parts: [{ x: 0, y: -1, z: 0, elements: 'modularmachinery:blockcasing@0' }, { x: 0, y: 1, z: 0, elements: ['modularmachinery:blockcasing@0', 'minecraft:hay_block@4'] }] }));
    return 'written';
}
function srMachineBuild() {
    return srOn(function(l) {
        var w = srWorld(l), B = srT('hellfirepvp.modularmachinery.common.lib.BlocksMM');
        w.setBlockState(new srBP(0, 150, 0), B.blockCasing.getStateFromMeta(0), 3);
        w.setBlockState(new srBP(0, 152, 0), srBlock.getBlockFromName('minecraft:hay_block').getStateFromMeta(4), 3);
        w.setBlockState(new srBP(0, 151, 0), B.blockController.getDefaultState(), 3);
        return 'built ' + w.getBlockState(new srBP(0, 152, 0));
    });
}
function srBonuses(tile) {
    var f = srT('hellfirepvp.modularmachinery.common.tiles.TileMachineController').class.getDeclaredField('foundModifiers'), n = 0;
    f.setAccessible(true);
    f.get(tile).values().forEach(function(list) { n += list.size(); });
    return n;
}
function srMachine() {
    return srOn(function(l) {
        var t = srTile(l, 0, 0), m = t.getFoundMachine();
        return 'machine ' + (m == null ? 'none' : m.getRegistryName()) + ' bonuses ' + srBonuses(t);
    });
}
// why a machine is not found: what the mod's own comparison says of each part of its plan
function srMachineWhy() {
    return srOn(function(l) {
        var w = srWorld(l), t = srTile(l, 0, 0), at = new srBP(0, 151, 0), all = srT('hellfirepvp.modularmachinery.common.machine.MachineRegistry').getRegistry().iterator(), o = [];
        o.push('tile ' + t.getClass().getSimpleName() + ' power ' + w.getStrongPower(at) + ' status ' + t.getCraftingStatus());
        while (all.hasNext()) {
            var m = all.next();
            m.getPattern().getPattern().entrySet().forEach(function(e) { o.push(m.getRegistryName() + ' ' + e.getKey() + ' ' + w.getBlockState(at.add(e.getKey())) + ' ' + e.getValue().matches(w, at.add(e.getKey()), true)); });
            m.getModifiersAsMatchingReplacements().entrySet().forEach(function(e) { e.getValue().forEach(function(b) { o.push('instead ' + e.getKey() + ' ' + b.matches(w, at.add(e.getKey()), true)); }); });
        }
        srT('org.slf4j.LoggerFactory').getLogger('SavedReaders').info('WHY ' + o.join(' | '));
        return 'why ' + o.length;
    });
}
// what the controller's own saved tag says, and the same tag with the bale as an earlier build of the layer saved it, each read by a new controller
function srMachineEarlier(meta) {
    return srOn(function(l) {
        var C = srT('hellfirepvp.modularmachinery.common.tiles.TileMachineController'), tag = srTile(l, 0, 0).writeToNBT(new srNBT()), now = new C(), earlier = new C();
        now.readFromNBT(tag.copy());
        tag.getTagList('modifierOffsets', 10).getCompoundTagAt(0).setTag('state', srAstral('minecraft:hay_block', meta));
        earlier.readFromNBT(tag);
        return 'now ' + srBonuses(now) + ' earlier ' + srBonuses(earlier);
    });
}
'saved readers'
