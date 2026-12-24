package com.destinyui.client;

import com.destinyui.DestinyData;
import com.destinyui.DestinyNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * 技能轮盘（1.3.0 三扇区：风后奇门 / 踏罡步斗 / 当前系专属）。
 *
 * 操作：按住轮盘键呼出，鼠标方向选取扇区，松开按键释放选中技能；
 * 也可直接点击扇区释放，Esc 取消。未解锁扇区灰显并在中心显示
 * 解锁条件（释放仍会发给服务端，由服务端权威拦截提示）。
 * 专属技能按客户端已知命格系别/等阶显示，未定命显示锁定占位。
 *
 * 尺寸自适应：轮盘半径由当前 GUI 缩放后的 width/height 现算，
 * 小窗口自动收缩；绘制与选取判定共用同一套角度计算。
 */
public final class SkillWheelScreen extends Screen {
    /** 轮盘技能定义：id 发给服务端校验，其余仅客户端展示。 */
    public record Skill(String id, String label, String desc, int color,
                        String icon, boolean locked, String lockText) {
    }

    private final List<Skill> skills;
    private int selected = 0;
    private boolean released;

    public SkillWheelScreen() {
        super(Component.literal("技能轮盘"));
        this.skills = buildSkills();
    }

    private static List<Skill> buildSkills() {
        DestinyData.State state = ClientDestinyData.state();
        boolean chosen = state.chosen();
        int tier = state.tier();

        Skill qimen = new Skill("qimen", "风后奇门", "定中宫 · 乱金柝（60秒 / 冷却25秒）",
                0xFFF0B941, "skill_qimen", !ClientDestinyData.qimenUnlocked(),
                "右键使用定盘道具解锁");
        Skill step = new Skill("step", "踏罡步斗", "朝准星方向瞬移 4 格（冷却6秒 / 蓝20）",
                0xFF9AD1FF, "skill_step", !chosen, "定命后解锁");

        Skill schoolSkill;
        if (!chosen) {
            schoolSkill = new Skill("step", "系别专属", "定命后按系别显示专属技能",
                    0xFF8FA3C8, "skill_step", true, "定命并升至史诗等阶解锁");
        } else {
            String id = state.schoolId();
            boolean locked = tier < 2;
            schoolSkill = switch (id) {
                case "metal" -> new Skill("metal", "庚金剑阵", "5 道飞剑点射（冷却18秒 / 蓝45）",
                        0xFFE8E8F0, "skill_metal", locked, "史诗等阶解锁");
                case "wood" -> new Skill("wood", "长生回春", "5 秒回复 + 清除负面（冷却22秒 / 蓝40）",
                        0xFF3FA34D, "skill_wood", locked, "史诗等阶解锁");
                case "water" -> new Skill("water", "玄冰凝域", "定身小怪 + 冰盾（冷却20秒 / 蓝45）",
                        0xFF2E6FD8, "skill_water", locked, "史诗等阶解锁");
                case "fire" -> new Skill("fire", "三昧真火", "环形爆发 + 灼烧击退（冷却16秒 / 蓝40）",
                        0xFFD83A2E, "skill_fire", locked, "史诗等阶解锁");
                case "earth" -> new Skill("earth", "不动明王", "抗性 III + 免击退 3 秒（冷却24秒 / 蓝35）",
                        0xFFB8862E, "skill_earth", locked, "史诗等阶解锁");
                default -> new Skill("chaos", "混元引爆", "耗 4 血范围击飞 + 重置瞬移（冷却18秒）",
                        0xFF7A3FD1, "skill_chaos", locked, "史诗等阶解锁");
            };
        }
        return List.of(qimen, step, schoolSkill);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int radius() {
        return Math.max(40, Math.min(120, Math.min(width, height) / 4));
    }

    /** 鼠标方向对应的扇区下标；鼠标在死区内保持当前选中。 */
    private int sectorAt(double mouseX, double mouseY) {
        double dx = mouseX - width / 2.0;
        double dy = mouseY - height / 2.0;
        if (dx * dx + dy * dy < 18 * 18) {
            return selected;
        }
        double angle = Math.atan2(dy, dx) + Math.PI / 2; // 0 = 正上方
        if (angle < 0) {
            angle += Math.PI * 2;
        }
        int sector = (int) Math.floor(angle / (Math.PI * 2) * skills.size());
        return Math.min(sector, skills.size() - 1);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        selected = sectorAt(mouseX, mouseY);
        int cx = width / 2;
        int cy = height / 2;
        int r = radius();

        graphics.fillGradient(0, 0, width, height, 0x66050914, 0x6610182B);

        // 扇区底盘：逐像素按角度/半径判定（轮盘不大，开销可忽略）
        for (int y = cy - r; y <= cy + r; y++) {
            for (int x = cx - r; x <= cx + r; x++) {
                double dx = x - cx;
                double dy = y - cy;
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist > r || dist < r * 0.38) {
                    continue;
                }
                int sector = sectorAt(x, y);
                int color = sector == selected ? 0xCC2A2110 : 0xB80A101F;
                graphics.fill(x, y, x + 1, y + 1, color);
            }
        }
        // 外环与内环描边
        drawRing(graphics, cx, cy, r, 0xFF5B6B8C);
        drawRing(graphics, cx, cy, (int) (r * 0.38), 0xFF34425E);
        // 扇区分隔线
        for (int i = 0; i < skills.size(); i++) {
            double a = i * Math.PI * 2 / skills.size() - Math.PI / 2;
            drawLine(graphics,
                    cx + (int) (Math.cos(a) * r * 0.38), cy + (int) (Math.sin(a) * r * 0.38),
                    cx + (int) (Math.cos(a) * r), cy + (int) (Math.sin(a) * r),
                    0xFF5B6B8C);
        }

        // 各扇区图标 + 标签（锁定灰显）
        int iconSize = Math.max(16, Math.min(32, r / 3));
        for (int i = 0; i < skills.size(); i++) {
            Skill skill = skills.get(i);
            double a = (i + 0.5) * Math.PI * 2 / skills.size() - Math.PI / 2;
            int lx = cx + (int) (Math.cos(a) * r * 0.69);
            int ly = cy + (int) (Math.sin(a) * r * 0.69);
            ResourceLocation icon = new ResourceLocation("destinyui",
                    "textures/gui/" + skill.icon + ".png");
            if (skill.locked) {
                graphics.setColor(0.35F, 0.35F, 0.4F, 0.75F);
            }
            graphics.blit(icon, lx - iconSize / 2, ly - iconSize / 2 - 8,
                    iconSize, iconSize, 0, 0, 32, 32, 32, 32);
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            int color = skill.locked ? 0xFF5B6B8C
                    : (i == selected ? skill.color : 0xFFB8C4DE);
            graphics.drawCenteredString(font, skill.label, lx, ly + iconSize / 2 - 6, color);
            if (skill.locked) {
                // 锁定文字放标签下方，不压图标
                graphics.drawCenteredString(font, "锁定", lx, ly + iconSize / 2 + 4, 0xFFB8C4DE);
            }
        }

        // 中心：选中技能说明 / 锁定条件
        Skill current = skills.get(selected);
        graphics.drawCenteredString(font, current.label, cx, cy - 10,
                current.locked ? 0xFF8FA3C8 : current.color);
        graphics.drawCenteredString(font,
                current.locked ? current.lockText : current.desc, cx, cy + 2,
                current.locked ? 0xFFFFB86B : 0xFF8FA3C8);
        graphics.drawCenteredString(font, "松开按键释放 · Esc 取消", cx, cy + r + 12, 0xFF5B6B8C);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawRing(GuiGraphics graphics, int cx, int cy, int r, int color) {
        int steps = Math.max(36, r * 4);
        for (int i = 0; i < steps; i++) {
            double a = i * Math.PI * 2 / steps;
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void drawLine(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + (x2 - x1) * i / Math.max(1, steps);
            int y = y1 + (y2 - y1) * i / Math.max(1, steps);
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    @Override
    public void tick() {
        super.tick();
        // 按住呼出、松开释放：轮盘键松开即释放当前选中并关闭
        if (!ClientModEvents.WHEEL_KEY.isDown() && !released) {
            cast();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            selected = sectorAt(mouseX, mouseY);
            cast();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void cast() {
        if (released) {
            return;
        }
        released = true;
        DestinyNetwork.castFromClient(skills.get(selected).id);
        onClose();
    }
}
