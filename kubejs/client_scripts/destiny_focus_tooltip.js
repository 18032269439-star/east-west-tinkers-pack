// 放置路径: kubejs/client_scripts/destiny_focus_tooltip.js
// 说明: 六枚系别道印 tooltip + JEI 说明。

const FOCUS_TOOLTIPS = [
  { id: 'kubejs:focus_metal', school: '金行', line: '§f「庚金肃杀，雷霆圣裁」' },
  { id: 'kubejs:focus_wood',  school: '木行', line: '§a「青木长生，自然剧毒」' },
  { id: 'kubejs:focus_water', school: '水行', line: '§b「玄水至寒，冰封万里」' },
  { id: 'kubejs:focus_fire',  school: '火行', line: '§c「离火燎原，爆裂焚天」' },
  { id: 'kubejs:focus_earth', school: '土行', line: '§6「厚土载物，唤魔两仪」' },
  { id: 'kubejs:focus_chaos', school: '混沌', line: '§5「混元无极，末影鲜血」' }
]

ItemEvents.tooltip(event => {
  FOCUS_TOOLTIPS.forEach(f => {
    event.add(f.id, [
      Text.of(f.line),
      Text.of('§7佩戴（副手 / Curios 护符槽）且命格为' + f.school + '时：'),
      Text.of('§7同系法术法强 §a+10%§7，法力消耗 §a-5%')
    ])
  })
})

JEIEvents.information(event => {
  FOCUS_TOOLTIPS.forEach(f => {
    event.addItem(f.id, [
      Text.of('§e【系别道印】§f佩戴于副手或 Curios 护符槽。'),
      Text.of('§f命格为' + f.school + '时，同系法术法强 +10%、法力消耗 -5%。'),
      Text.of('§7金锭边框 + 精炼玉 + 系别核心合成。')
    ])
  })
})
