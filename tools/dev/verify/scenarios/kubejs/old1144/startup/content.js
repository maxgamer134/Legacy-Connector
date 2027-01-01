// Written for this check in the style of KubeJS 1 for Minecraft 1.14.4 and 1.15.2: no *_scripts folders yet
events.listen('item.registry', function (event) {
  event.create('lc_gear').displayName('Check Gear').maxStackSize(16).add()
})
