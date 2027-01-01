// Written for this check for KubeJS 2101 (Minecraft 1.21.1)
StartupEvents.registry('item', event => { event.create('lc_new').displayName('New Item').maxStackSize(8) })
StartupEvents.registry('block', event => { event.create('lc_new_block').soundType('stone').hardness(2) })
global.lcNew = { stone: 'minecraft:stone' }
