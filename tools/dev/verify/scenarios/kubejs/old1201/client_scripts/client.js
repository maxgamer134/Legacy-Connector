JEIEvents.hideItems(event => {
  event.hide('minecraft:barrier')
  event.hide(['minecraft:bedrock', /minecraft:.*_spawn_egg/])
})
JEIEvents.information(event => { event.addItem('kubejs:lc_gear', ['Made for a check']) })
ItemEvents.tooltip(event => {
  event.add('minecraft:dirt', Text.green('lc plain line'))
  event.addAdvanced('minecraft:stone', (item, advanced, text) => {
    if (!event.isShift()) text.add(1, [Text.of('lc hold '), Text.yellow('Shift')])
    else text.add(1, 'lc held')
  })
})
