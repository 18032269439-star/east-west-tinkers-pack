// 放置路径: kubejs/server_scripts/destiny_stone_logic.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS)
// 设计规则:
// - 玩家首次进入世界自动获得 1 颗
// - 右键命石由 destinyui 附属 mod 打开独立全屏界面选系，
// 选定后随机抽取初始等阶: 普通(55%) / 卓越(30%) / 史诗(12%) / 极致(3%)
// - 【洗髓丹】最高只能洗到【史诗】，无法洗出【极致】
// - 【太初至宝】可将当前系别直接晋升至【极致】
// - 数值平衡 (混沌系无额外超模机制，主打全系 0 惩罚 + 稳定无克制):
// 五行: 本系 +10%/+30%/+60%/+100%，异系 -10%/-20%/-35%/-50%
// 混沌: 本系 +10%/+12%/+16%/+20%，异系 0% 惩罚，不触发五行克制/被克制
// - UI 方案: destinyui 独立全屏界面（选系/状态）+
// 命盘卡 (/destiny info) + 手持法杖 ActionBar 瞬显 + 反馈分级 (Title/音效/粒子)
// - 等阶色标全界面统一: 普通§7○ / 卓越§b◈ / 史诗§5❖ / 极致§6§l✦ + 进度格
// - 音效 ID 已对照原版 1.20.1 SoundEvents 逐个核实存在

const SCHOOL_META = {
metal: { label: '金行', color: 'white', code: '§f', flows: '雷霆 / 圣裁'},
wood: { label: '木行', color: 'green', code: '§a', flows: '自然 / 剧毒'},
water: { label: '水行', color: 'aqua', code: '§b', flows: '寒冰'},
fire: { label: '火行', color: 'red', code: '§c', flows: '烈焰 / 爆裂'},
earth: { label: '土行', color: 'gold', code: '§6', flows: '唤魔 / 两仪'},
chaos: { label: '混沌', color: 'dark_purple', code: '§5', flows: '末影 / 鲜血 / 邪术 / 东方魂灵'}
}

const TIER_META = [
{ key: 'common', label: '§7普通', symbol: '○', bar: '§7▪§8▫▫▫', elemBuff: 0.10, elemNerf: -0.10, chaosBuff: 0.10},
{ key: 'rare', label: '§b卓越', symbol: '◈', bar: '§b▪▪§8▫▫', elemBuff: 0.30, elemNerf: -0.20, chaosBuff: 0.12},
{ key: 'epic', label: '§5史诗', symbol: '❖', bar: '§5▪▪▪§8▫', elemBuff: 0.60, elemNerf: -0.35, chaosBuff: 0.16},
{ key: 'supreme', label: '§6§l极致', symbol: '✦', bar: '§6▪▪▪▪', elemBuff: 1.00, elemNerf: -0.50, chaosBuff: 0.20}
]

// 法杖类物品（手持时 ActionBar 瞬显命格；ID 已对照各 jar 核实）
const STAFF_ITEMS = [
'tinkers_spellbooks:arcane_staff',
'irons_spellbooks:staff_of_the_nines',
'irons_spellbooks:blood_staff',
'irons_spellbooks:improved_blood_staff',
'irons_spellbooks:pyrium_staff',
'irons_spellbooks:graybeard_staff',
'irons_spellbooks:ice_staff',
'irons_spellbooks:hither_thither_wand'
]

// 抽取初始等阶权重 (总和 100)
function rollInitialTier() {
const r = Math.random() * 100
if (r < 55) return 0 // 普通 55%
if (r < 85) return 1 // 卓越 30%
if (r < 97) return 2 // 史诗 12%
return 3 // 极致 3%
}

// 洗髓丹升级逻辑 (严格封顶 tier = 2 史诗)
function rollWashTier(currentTier) {
const r = Math.random()
if (currentTier === 0) return r < 0.65? 1: 0 // 普通 -> 65%升卓越
if (currentTier === 1) return r < 0.40? 2: 1 // 卓越 -> 40%升史诗，保底不掉级
return 2 // 史诗封顶
}

function pct(v) {
const n = Math.round(v * 100)
return (n > 0? '+': '') + n + '%'
}

// 某系在某等阶的增减伤文案
function buffText(school, tierIdx) {
const t = TIER_META[tierIdx]
if (school === 'chaos') return '本系 ' + pct(t.chaosBuff) + ' §7｜异系 0%（无惩罚）'
return '本系 ' + pct(t.elemBuff) + ' §7｜异系 ' + pct(t.elemNerf)
}

// ---------- 反馈工具（音效/粒子/标题，均走原版命令，ID 已核实） ----------
function playSound(server, p, sound, volume, pitch) {
server.runCommandSilent('execute at ' + p.profile.name + ' run playsound minecraft:' + sound +
' player ' + p.profile.name + ' ~ ~ ~ ' + volume + ' ' + pitch)
}

function particles(server, p, particle, dy, spread, speed, count) {
server.runCommandSilent('execute at ' + p.profile.name + ' run particle minecraft:' + particle +
' ~ ~' + dy + ' ~ ' + spread + ' ' + spread + ' ' + spread + ' ' + speed + ' ' + count)
}

function showTitle(server, p, title, subtitle) {
const name = p.profile.name
server.runCommandSilent('title ' + name + ' times 10 50 20')
if (subtitle) server.runCommandSilent('title ' + name + ' subtitle {"text":"' + subtitle + '"}')
server.runCommandSilent('title ' + name + ' title {"text":"' + title + '"}')
}

function showActionBar(server, p, text) {
server.runCommandSilent('title ' + p.profile.name + ' actionbar {"text":"' + text + '"}')
}

// 洗髓升阶反馈（2026-12-20 Gemini 设计，我方整合）：
// Title「✦ 洗髓蜕变 ✦」等阶色 + 副标 + ActionBar + 三音效 + 双波粒子；史诗加挑战音效与个人播报
function washFeedback(server, p, school, cur, next) {
const tierColor = next === 2? '§5': '§b'
const oldBuff = school === 'chaos'? pct(TIER_META[cur].chaosBuff): pct(TIER_META[cur].elemBuff)
const newBuff = school === 'chaos'? pct(TIER_META[next].chaosBuff): pct(TIER_META[next].elemBuff)
showTitle(server, p, tierColor + '§l✦ 洗髓蜕变 ✦',
SCHOOL_META[school].code + SCHOOL_META[school].label + '命格 §7· 晋升 ' + TIER_META[next].label + ' ' + TIER_META[next].symbol)
showActionBar(server, p, '§7本系威力 ' + oldBuff + ' §f→ ' + tierColor + newBuff)
playSound(server, p, 'block.beacon.activate', 0.8, 1.1)
playSound(server, p, 'entity.player.levelup', 0.9, 1.1)
playSound(server, p, 'block.bell.resonate', 0.6, 1.2)
if (next === 2) {
playSound(server, p, 'ui.toast.challenge_complete', 1.0, 1.0)
p.tell('§5§l【洗髓蜕变】§f你的' + SCHOOL_META[school].label + '命格已晋升至 §5史诗 ❖§f，本系威力 ' + newBuff + '！')
}
particles(server, p, 'end_rod', 1.2, 0.35, 0.18, 36)
particles(server, p, 'totem_of_undying', 1, 0.5, 0.22, 32)
server.scheduleInTicks(10, () => {
particles(server, p, 'enchant', 1, 0.6, 0.5, 40)
particles(server, p, 'end_rod', 0.4, 0.45, 0.1, 24)
})
}

// 太初晋升反馈（2026-12-20 Gemini 设计，我方整合，与原 supremeFeedback 合并为一套）：
// 红金 Title「✦ 太初晋升 · 极致 ✦」+ 副标 + ActionBar + 全服播报（announce 由调用方给文案，避免双份）
// + 四音效 + 双波粒子（dragon_breath/end_rod → totem/soul_fire_flame）
function supremeFeedback(server, p, school, announce) {
const t = TIER_META[3]
const buff = school === 'chaos'? pct(t.chaosBuff): pct(t.elemBuff)
showTitle(server, p, '§c§l✦ §6§l太初晋升 · 极致 §c§l✦',
SCHOOL_META[school].code + SCHOOL_META[school].label + '命格 §7· 本系威力 §6§l' + buff)
showActionBar(server, p, '§6§l✦ 极致 ✦ §7' + buffText(school, 3))
if (announce) server.runCommandSilent('tellraw @a {"text":"' + announce + '"}')
playSound(server, p, 'entity.ender_dragon.death', 0.5, 1.0)
playSound(server, p, 'ui.toast.challenge_complete', 1.0, 1.0)
playSound(server, p, 'block.beacon.activate', 0.9, 1.0)
playSound(server, p, 'block.bell.resonate', 0.7, 1.1)
particles(server, p, 'dragon_breath', 1, 0.55, 0.06, 36)
particles(server, p, 'end_rod', 0.6, 0.45, 0.14, 36)
server.scheduleInTicks(12, () => {
particles(server, p, 'totem_of_undying', 1, 0.55, 0.28, 48)
particles(server, p, 'soul_fire_flame', 0.3, 0.5, 0.05, 32)
})
}

// ---------- 命盘卡（状态展示） ----------
function nextTierHint(tierIdx) {
if (tierIdx === 0) return '可使用【洗髓丹】晋升（65% 升卓越，保底不掉级）'
if (tierIdx === 1) return '可使用【洗髓丹】晋升（40% 升史诗，保底不掉级）'
if (tierIdx === 2) return '史诗封顶，仅可借【太初至宝】晋入【极致】'
return '已臻极致，天命圆满'
}

// 五行克制环（与 startup_scripts/destiny_damage.js 一致，改一处同步另一处）
const WUXING_BEATS_INFO = { metal: 'wood', wood: 'earth', earth: 'water', water: 'fire', fire: 'metal' }
const WUXING_BEATEN_BY = { wood: 'metal', earth: 'wood', water: 'earth', fire: 'water', metal: 'fire' }

function showInfoCard(p) {
const school = p.persistentData.getString('destinySchool')
const tierIdx = p.persistentData.getInt('destinyTier')
const info = SCHOOL_META[school]
const t = TIER_META[tierIdx]
p.tell('§e§l✦ ═══ 命盘 ═══ ✦')
p.tell('§f命格：' + info.code + info.label + ' §7（' + info.flows + '）')
p.tell('§f等阶：' + t.label + ' ' + t.symbol + ' ' + t.bar)
p.tell('§f' + buffText(school, tierIdx))
if (school === 'chaos') {
p.tell('§f克制：§5混沌中性 §7（不克五行、亦不被克，恒定 ×1.00）')
} else {
const beats = SCHOOL_META[WUXING_BEATS_INFO[school]]
const beatenBy = SCHOOL_META[WUXING_BEATEN_BY[school]]
p.tell('§f克制：克 ' + beats.code + beats.label + ' §a×1.20§f ｜ 怕 ' + beatenBy.code + beatenBy.label + ' §c×0.85')
}
p.tell('§8下一阶：' + nextTierHint(tierIdx))
}

// ActionBar 瞬显文案
function actionBarText(school, tierIdx) {
const info = SCHOOL_META[school]
const t = TIER_META[tierIdx]
return info.code + '✦ ' + info.label + ' §7｜ ' + t.label + ' ' + t.symbol + ' ' + t.bar + ' §f' + buffText(school, tierIdx)
}

// 1. 玩家首次进入自动发放
PlayerEvents.loggedIn(event => {
const p = event.player
if (!p.persistentData.getBoolean('gotDestinyStone')) {
p.give('kubejs:destiny_stone')
p.persistentData.putBoolean('gotDestinyStone', true)
p.tell('§e§l【命石】§f你获得了一颗 §e§l命石§f，右键使用以择定五行或混沌命格！')
}
})

// 2. 右键命石由 destinyui 附属 mod 拦截并打开独立界面；此处不再弹聊天栏星盘。

ItemEvents.rightClicked('kubejs:marrow_wash_pill', event => {
if (String(event.hand).toLowerCase().indexOf('main') === -1) return
const p = event.player
const server = event.server
if (!p.persistentData.contains('destinySchool')) {
p.tell('§c请先使用【命石】选择命格！')
return
}
const school = p.persistentData.getString('destinySchool')
const cur = p.persistentData.getInt('destinyTier')
if (cur >= 2) {
p.tell('§e你的命格已达【史诗】或更高，洗髓丹无法再提升！（极致仅限开局抽取或太初至宝）')
return
}
event.item.shrink(1)
const next = rollWashTier(cur)
p.persistentData.putInt('destinyTier', next)
if (next > cur) {
washFeedback(server, p, school, cur, next)
p.tell('§b【洗髓丹】§f你的命格等阶提升至 ' + TIER_META[next].label + ' ' + TIER_META[next].symbol + ' ' + TIER_META[next].bar + '§f！')
} else {
p.setStatusMessage(Text.of('§7灵气未聚，命格仍停留于 ' + TIER_META[cur].label))
playSound(server, p, 'block.fire.extinguish', 0.8, 0.7)
particles(server, p, 'smoke', 1, 0.4, 0.02, 12)
p.tell('§7命格仍停留在 ' + TIER_META[cur].label + '§7，再接再厉。')
}
})

ItemEvents.rightClicked('kubejs:supreme_treasure', event => {
if (String(event.hand).toLowerCase().indexOf('main') === -1) return
const p = event.player
const server = event.server
if (!p.persistentData.contains('destinySchool')) {
p.tell('§c请先使用【命石】选择命格！')
return
}
const cur = p.persistentData.getInt('destinyTier')
if (cur >= 3) {
p.tell('§6你已是【极致】命格，无需再使用太初至宝。')
return
}
event.item.shrink(1)
p.persistentData.putInt('destinyTier', 3)
const school = p.persistentData.getString('destinySchool')
supremeFeedback(server, p, school,
'§6§l✦ §e' + p.profile.name + ' §f借太初至宝之力，将' + SCHOOL_META[school].label + '命格晋升至 §6§l极致 ✦§f！')
})

// 3. 手持法杖时 ActionBar 瞬显命格（切换到法杖时闪一次，不刷屏）
const lastHeldItem = {}
PlayerEvents.tick(event => {
  const p = event.player
  if (p.age % 10 !== 0) return // 每 0.5 秒检查一次
const held = String(p.mainHandItem.id)
const key = String(p.uuid)
if (lastHeldItem[key] === held) return
lastHeldItem[key] = held
if (STAFF_ITEMS.indexOf(held) === -1) return
if (!p.persistentData.contains('destinySchool')) return
p.setStatusMessage(Text.of(actionBarText(
p.persistentData.getString('destinySchool'),
p.persistentData.getInt('destinyTier'))))
})

// 4. 注册指令: /destiny menu|preview|choose|info
ServerEvents.commandRegistry(event => {
const { commands: Commands, arguments: Arguments} = event

event.register(
Commands.literal('destiny')
.then(Commands.literal('menu')
.executes(ctx => {
const p = ctx.source.player
if (!p) return 0
if (p.persistentData.contains('destinySchool')) {
p.tell('§c你已定下命格！请使用 §f/destiny info §c查看当前状态。')
return 0
}
p.tell('§e请右键使用命石打开独立命格界面。')
return 1
})
)
.then(Commands.literal('preview')
.then(Commands.argument('school', Arguments.WORD.create(event))
.executes(ctx => {
const p = ctx.source.player
if (!p) return 0
if (p.persistentData.contains('destinySchool')) {
p.tell('§c你已经选择过命格了！')
return 0
}
const school = Arguments.WORD.getResult(ctx, 'school')
if (!SCHOOL_META[school]) {
p.tell('§c无效的系别！')
return 0
}
p.tell('§e请右键使用命石，在独立界面中感应并确认命格。')
return 1
})
)
)
.then(Commands.literal('choose')
.then(Commands.argument('school', Arguments.WORD.create(event))
.executes(ctx => {
const p = ctx.source.player
const server = ctx.source.server
if (!p) return 0
if (p.persistentData.contains('destinySchool')) {
p.tell('§c你已经选择过命格了！')
return 0
}
const school = Arguments.WORD.getResult(ctx, 'school')
if (!SCHOOL_META[school]) {
p.tell('§c无效的系别！')
return 0
}
const tier = rollInitialTier()
p.persistentData.putString('destinySchool', school)
p.persistentData.putInt('destinyTier', tier)

// 扣除玩家背包中的 1 颗命石
p.inventory.clear('kubejs:destiny_stone')

const info = SCHOOL_META[school]
const t = TIER_META[tier]
p.tell('§e【命石】§f你选择了 ' + info.code + info.label + '§f，初始等阶：' + t.label + ' ' + t.symbol + ' ' + t.bar + '§f！')
if (tier === 3) {
supremeFeedback(server, p, school,
'§6§l✦ §e' + p.profile.name + ' §f开启命石竟直接抽中了 §6§l极致 ✦·' + info.label + '§f！')
} else {
playSound(server, p, 'block.amethyst_block.chime', 1.0, 1.2)
particles(server, p, 'enchant', 1, 0.6, 0.5, 30)
}

// 风后奇门·先天伴生（2026-12-20 用户拍板）：首次定命只抽一次机会，
// 无论品系高低都消耗；史诗/极致时先在 0~5% 随机抽概率再判定，
// 通过才额外发放定盘。标记存 Forge PlayerPersisted（死亡保留）。
try {
const forgeData = p.getPersistentData()
if (!forgeData.contains('PlayerPersisted')) {
const CompoundTag = Java.loadClass('net.minecraft.nbt.CompoundTag')
forgeData.put('PlayerPersisted', new CompoundTag())
}
const persisted = forgeData.getCompound('PlayerPersisted')
if (!persisted.getBoolean('qimenAwakeningTried')) {
persisted.putBoolean('qimenAwakeningTried', true)
if (tier >= 2) {
const chance = Math.random() * 0.05
const chanceText = (chance * 100).toFixed(2)
if (Math.random() < chance) {
p.give('kubejs:qimen_compass')
p.tell('§6§l【先天伴生】§f天机垂青（本次概率 ' + chanceText + '%），你获赐 §6§l风后奇门·定盘 §f×1！右键使用即可解锁奇门。')
} else {
p.tell('§7【先天伴生】天机未至（本次概率 ' + chanceText + '%），未获定盘。仍可通过 Boss 掉落或终局合成获得。')
}
}
}
} catch (e) {
console.warn('[EastWest-Tinkers] 定盘先天伴生判定异常: ' + e)
}
return 1
})
)
)
.then(Commands.literal('info')
.executes(ctx => {
const p = ctx.source.player
if (!p) return 0
if (!p.persistentData.contains('destinySchool')) {
p.tell('§7你尚未选定命格。右键命石打开独立界面择定五行或混沌。')
return 1
}
showInfoCard(p)
return 1
})
)
)
})

// 5. 战斗伤害实时结算在 startup_scripts/destiny_damage.js
// （ForgeEvents 只在 startup 脚本可用，且 EntityEvents.hurt 的 damage 只读）
