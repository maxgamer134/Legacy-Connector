// The text every state of the game's own blocks has for a 1.12.2 mod (Forge Multipart names its materials by it): for all sixteen metadata values, into the log.
function snAll() {
    var key = Java.type('codechicken.microblock.BlockMicroMaterial'), fields = Java.type('legacyconnector.v1_12_2.net.minecraft.init.Blocks').class.getFields(), n = 0;
    for (var i = 0; i < fields.length; i++) {
        var out = [], b;
        try { b = fields[i].get(null); if (b == null || !b.getStateFromMeta) continue; } catch (e) { continue; }
        try { out.push('D=' + key.materialKey(b.getDefaultState())); } catch (e) { out.push('D=THROWS'); }
        for (var m = 0; m < 16; m++) try { out.push(m + '=' + key.materialKey(b.getStateFromMeta(m))); } catch (e) { out.push(m + '=THROWS'); }
        log.info('STATENAMES ' + b.getRegistryName() + '\t' + out.join('\t'));
        n++;
    }
    return 'names of ' + n;
}
function snMaterials() {
    var all = Java.type('codechicken.microblock.MicroMaterialRegistry').getIdMap(), out = [];
    for (var i = 0; i < all.length; i++) out.push(String(all[i]._1()));
    log.info('MATERIALS ' + out.join('\t'));
    return 'materials ' + all.length;
}
'state names'
