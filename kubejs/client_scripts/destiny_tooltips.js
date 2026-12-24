// 放置路径: kubejs/client_scripts/destiny_tooltips.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS)
// 说明: 命石三道具的 Tooltip（平时简洁、按住 Shift 展开数值）+ JEI 说明页。
// API 核实 (2026-12-18 对照 kubejs-forge-2001.6.5-build.26.jar):
// - ItemEvents.tooltip / event.addAdvanced(物品, (item, advanced, text) =>...) 存在
// - Client.isShiftDown() 存在 (MinecraftClientKJS)
// - JEIEvents 是 KubeJS Forge 内置集成 (integration/forge/jei)，无需额外模组；
// JEIEvents.information(event => event.addItem(物品, [文本...])) 存在
// 等阶色标与 server_scripts/destiny_stone_logic.js 统一:
// 普通§7○ / 卓越§b◈ / 史诗§5❖ / 极致§6§l✦

ItemEvents.tooltip(event => {
event.addAdvanced('kubejs:destiny_stone', (item, advanced, text) => {
text.add(Text.of('§e「星轨锁天命，玉石定乾坤」'))
text.add(Text.of('§7右键展开星盘，择定五行或混沌命格'))
if (Client.isShiftDown()) {
text.add(Text.of('§7初始等阶：§7普通 ○ 55% · §b卓越 ◈ 30% · §5史诗 ❖ 12% · §6§l极致 ✦ 3%'))
text.add(Text.of('§7五行专精高爆发（本系 +10%~100%，异系 -10%~-50%）'))
text.add(Text.of('§7混沌全系无减益（本系 +10%~20%，异系 0%）'))
text.add(Text.of('§8选定后不可更改 · /destiny info 查看命盘'))
} else {
text.add(Text.of('§8按住 Shift 查看等阶与概率'))
}
})

event.addAdvanced('kubejs:marrow_wash_pill', (item, advanced, text) => {
text.add(Text.of('§b「褪凡骨，易经脉」'))
text.add(Text.of('§7右键重塑当前命格等阶（保底不掉级）'))
text.add(Text.of('§c上限：史诗（不可洗出极致）'))
if (Client.isShiftDown()) {
text.add(Text.of('§7普通 ○ → 卓越 ◈ 成功率 65%'))
text.add(Text.of('§7卓越 ◈ → 史诗 ❖ 成功率 40%'))
text.add(Text.of('§8失败不掉级，可反复服用'))
} else {
text.add(Text.of('§8按住 Shift 查看成功率'))
}
})

event.addAdvanced('kubejs:supreme_treasure', (item, advanced, text) => {
text.add(Text.of('§d「鸿蒙未判，至宝开天」'))
text.add(Text.of('§6右键使当前命格直接晋升至【极致】'))
text.add(Text.of('§8东西方终局战利品熔铸而成'))
if (Client.isShiftDown()) {
text.add(Text.of('§7五行极致：本系 +100%，异系 -50%'))
text.add(Text.of('§7混沌极致：本系 +20%，异系 0%'))
text.add(Text.of('§8洗髓丹无法洗出极致，唯开局抽取或此宝可至'))
} else {
text.add(Text.of('§8按住 Shift 查看极致数值'))
}
})
})

JEIEvents.information(event => {
event.addItem('kubejs:destiny_stone', [
Text.of('§e【命石】§f首次进入世界自动获得，右键展开星盘择定命格。'),
Text.of('§f五行（金/木/水/火/土）：本系法术增伤 +10%~100%，异系减伤 -10%~-50%。'),
Text.of('§f混沌：本系 +10%~20%，异系无惩罚，无克制。'),
Text.of('§f初始等阶随机抽取：普通 ○ 55% · 卓越 ◈ 30% · 史诗 ❖ 12% · 极致 ✦ 3%。'),
Text.of('§c天命一经定下，终生不可更改系别！本包没有换系道具，等阶可升（普通→卓越→史诗→极致）、系别锁定。'),
Text.of('§7用 /destiny info 查看命盘，手持法杖时快捷栏上方会瞬显命格。')
])
event.addItem('kubejs:marrow_wash_pill', [
Text.of('§b【洗髓丹】§f右键重塑命格等阶，保底不掉级。'),
Text.of('§f普通 ○ → 卓越 ◈ 成功率 65%；卓越 ◈ → 史诗 ❖ 成功率 40%。'),
Text.of('§c上限为史诗，无法洗出极致。')
])
event.addItem('kubejs:supreme_treasure', [
Text.of('§d【太初至宝】§f右键使当前命格直接晋升至【极致】。'),
Text.of('§f五行极致本系 +100%；混沌极致本系 +20% 且异系无惩罚。'),
Text.of('§7由传奇墨水、灵魂结晶、焰钢锭、凋灵合金锭等终局素材熔铸。')
])
})
