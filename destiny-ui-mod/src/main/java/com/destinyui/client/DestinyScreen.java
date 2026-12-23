package com.destinyui.client;

import com.destinyui.DestinyData;
import com.destinyui.DestinyNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 命石独立界面（选系 / 二次确认 / 命格状态 / 定命结果）。
 *
 * 尺寸自适应：所有布局都在每帧 render 时由当前 GUI 缩放后的
 * width/height 现算（见 {@link #computeLayout()}），绘制与点击判定
 * 共用同一批计算结果（nodes / 按钮 Rect 在绘制时写入、点击时读取）。
 * 面板有最大尺寸上限（820×470），大窗口居中不过度拉伸；小窗口或
 * 大 GUI 缩放时面板随窗口收缩，字号、间距、节点半径、按钮尺寸按
 * 比例缩放，详情区自动切换为紧凑单行排版，文字超宽自动省略，
 * 不溢出、不重叠。
 */
public final class DestinyScreen extends Screen {
    public enum Mode {
        CHOOSE,
        CONFIRM,
        STATUS,
        RESULT
    }

    private record Rect(int x, int y, int w, int h) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
    }

    private record Node(DestinyData.School school, int cx, int cy, int radius) {
        boolean contains(double mouseX, double mouseY) {
            double dx = mouseX - cx;
            double dy = mouseY - cy;
            return dx * dx + dy * dy <= (double) radius * radius;
        }
    }

    /**
     * 一帧的布局参数，全部由当前 width/height 派生。
     *
     * @param ui        整体缩放比（面板相对设计尺寸 820×470），0.42~1
     * @param textScale 正文字号缩放，0.72~1
     * @param compact   紧凑模式（小窗口/大 GUI 缩放）：压缩行距、单行等阶行
     */
    private record Layout(int panelX, int panelY, int panelW, int panelH,
                          float ui, float textScale, int pad, boolean compact) {
        int s(double designPx) {
            return Math.max(1, (int) Math.round(designPx * ui));
        }

        int lineH() {
            return Math.max(7, Math.round(11 * textScale));
        }
    }

    private Mode mode;
    private DestinyData.School selected = DestinyData.School.METAL;
    private DestinyData.School hovered;
    private boolean waitingForResult;

    private final List<Node> nodes = new ArrayList<>();
    private Rect primaryButton;
    private Rect secondaryButton;
    private Rect closeButton;

    public DestinyScreen(Mode mode) {
        super(Component.literal("命石"));
        this.mode = mode;
        ClientDestinyData.state().school().ifPresent(school -> selected = school);
    }

    public void refreshFromSync() {
        DestinyData.State state = ClientDestinyData.state();
        state.school().ifPresent(school -> selected = school);
        if (mode == Mode.CHOOSE && state.chosen()) {
            mode = Mode.STATUS;
        }
        waitingForResult = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Layout computeLayout() {
        int margin = clamp(Math.min(width, height) / 40, 4, 16);
        int panelW = Math.min(820, Math.max(120, width - margin * 2));
        int panelH = Math.min(470, Math.max(90, height - margin * 2));
        // 窗口极小时面板也不能超出窗口
        panelW = Math.min(panelW, width);
        panelH = Math.min(panelH, height);
        float ui = clamp(Math.min(panelW / 820.0F, panelH / 470.0F), 0.42F, 1.0F);
        float textScale = clamp(ui * 1.25F, panelH < 170 ? 0.55F : 0.72F, 1.0F);
        int pad = clamp(Math.round(18 * ui), 6, 18);
        boolean compact = panelW < 560 || panelH < 320;
        return new Layout((width - panelW) / 2, (height - panelH) / 2,
                panelW, panelH, ui, textScale, pad, compact);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        nodes.clear();
        primaryButton = null;
        secondaryButton = null;
        closeButton = null;
        hovered = null;

        Layout l = computeLayout();
        drawBackdrop(graphics);
        drawPanel(graphics, l.panelX, l.panelY, l.panelW, l.panelH);

        int closeSize = clamp(l.s(20), 14, 20);
        closeButton = new Rect(l.panelX + l.panelW - closeSize - l.s(8),
                l.panelY + l.s(8), closeSize, closeSize);
        drawButton(graphics, l, closeButton, "×", closeButton.contains(mouseX, mouseY), 0xFFD8DEE9);

        switch (mode) {
            case CHOOSE -> renderChoose(graphics, l, mouseX, mouseY);
            case CONFIRM -> {
                renderChoose(graphics, l, -1000, -1000);
                renderConfirm(graphics, l, mouseX, mouseY);
            }
            case STATUS -> renderStatus(graphics, l, mouseX, mouseY, false);
            case RESULT -> renderStatus(graphics, l, mouseX, mouseY, true);
        }
    }

    /** 标题区高度：标题一行 + 可选副标题一行，随缩放收缩。 */
    private int headerH(Layout l, boolean subtitle) {
        int titleH = Math.round(16 * titleScale(l));
        return l.s(14) + titleH + (subtitle ? l.lineH() + l.s(6) : l.s(8));
    }

    private float titleScale(Layout l) {
        return clamp(1.6F * l.textScale, 0.95F, 1.6F);
    }

    private void drawHeader(Layout l, GuiGraphics graphics, String title, int color, String subtitle) {
        int cx = l.panelX + l.panelW / 2;
        float scale = fitScale(title, l.panelW - l.pad * 2 - l.s(28), titleScale(l));
        drawScaledCentered(graphics, title, cx, l.panelY + l.s(14), color, scale);
        if (subtitle != null) {
            int y = l.panelY + l.s(14) + Math.round(16 * titleScale(l)) + l.s(4);
            drawBodyCentered(graphics, l, subtitle, cx, y, 0xFF9AA7BD);
        }
    }

    private void renderChoose(GuiGraphics graphics, Layout l, int mouseX, int mouseY) {
        boolean subtitle = l.panelH >= 210;
        drawHeader(l, graphics, "✦  星盘 · 择定命格  ✦", 0xFFFFD76A,
                subtitle ? "悬停查看各系增减伤 · 点击感应命格 · 初始等阶随机抽取" : null);

        int contentY = l.panelY + headerH(l, subtitle);
        int contentH = Math.max(40, l.panelY + l.panelH - l.pad - contentY);
        int gap = l.s(16);
        // 星盘占左侧，详情占右侧；先保证详情有最低宽度，再定星盘边长
        int minDetailW = l.compact ? 96 : 210;
        int chartSize = Math.min(contentH,
                Math.min((int) (l.panelW * 0.54F), l.panelW - l.pad * 2 - gap - minDetailW));
        chartSize = Math.max(48, chartSize);
        int chartX = l.panelX + l.pad;
        int chartY = contentY + Math.max(0, (contentH - chartSize) / 2);
        int detailX = chartX + chartSize + gap;
        int detailW = Math.max(60, l.panelX + l.panelW - l.pad - detailX);
        int detailY = contentY;
        int detailH = contentH;

        drawStarChart(graphics, l, mouseX, mouseY, chartX, chartY, chartSize);
        DestinyData.School shown = hovered != null ? hovered : selected;
        drawSchoolDetail(graphics, l, shown, detailX, detailY, detailW, detailH);
    }

    private void drawStarChart(GuiGraphics graphics, Layout l, int mouseX, int mouseY,
                               int chartX, int chartY, int chartSize) {
        int cx = chartX + chartSize / 2;
        int cy = chartY + chartSize / 2;
        int orbit = (int) (chartSize * 0.36F);
        // 节点半径随星盘缩放，并保证轨道+半径不超出星盘范围
        int nodeRadius = clamp(Math.min(chartSize / 9, (int) (chartSize * 0.135F)), 9, 42);

        drawTaiji(graphics, cx, cy, (int) (chartSize * 0.30F), 0x18D8DEE9, 0x12070B18);
        drawRing(graphics, cx, cy, orbit, 0x665B6B8C);
        drawRing(graphics, cx, cy, (int) (orbit * 0.72F), 0x33455A7A);
        drawRing(graphics, cx, cy, (int) (orbit * 1.16F), 0x22455A7A);

        DestinyData.School[] ring = {
                DestinyData.School.METAL,
                DestinyData.School.WOOD,
                DestinyData.School.WATER,
                DestinyData.School.FIRE,
                DestinyData.School.EARTH
        };
        List<Node> ringNodes = new ArrayList<>();
        for (int i = 0; i < ring.length; i++) {
            double angle = Math.toRadians(-90.0D + i * 72.0D);
            int nx = cx + (int) Math.round(Math.cos(angle) * orbit);
            int ny = cy + (int) Math.round(Math.sin(angle) * orbit);
            ringNodes.add(new Node(ring[i], nx, ny, nodeRadius));
        }
        for (int i = 0; i < ringNodes.size(); i++) {
            Node a = ringNodes.get(i);
            Node b = ringNodes.get((i + 1) % ringNodes.size());
            drawLine(graphics, a.cx, a.cy, b.cx, b.cy, 0x445B6B8C);
            drawLine(graphics, cx, cy, a.cx, a.cy, 0x2E455A7A);
        }

        nodes.addAll(ringNodes);
        nodes.add(new Node(DestinyData.School.CHAOS, cx, cy,
                Math.min(nodeRadius + 4, Math.max(10, orbit - nodeRadius - 2))));
        for (Node node : nodes) {
            boolean isHovered = node.contains(mouseX, mouseY);
            if (isHovered) {
                hovered = node.school;
            }
            drawSchoolNode(graphics, node, isHovered || node.school == selected);
        }
    }

    private void drawSchoolNode(GuiGraphics graphics, Node node, boolean highlighted) {
        DestinyData.School school = node.school;
        int color = school.color;
        int glow = Math.max(3, node.radius / 6);
        if (highlighted) {
            drawCircle(graphics, node.cx, node.cy, node.radius + glow + 2, alpha(color, 0x38));
            drawRing(graphics, node.cx, node.cy, node.radius + glow, alpha(color, 0xAA));
        }
        drawCircle(graphics, node.cx, node.cy, node.radius, 0xE60A101F);
        drawRing(graphics, node.cx, node.cy, node.radius, alpha(color, 0xFF));
        drawRing(graphics, node.cx, node.cy, Math.max(3, node.radius - Math.max(3, node.radius / 8)),
                alpha(color, 0x55));

        // 字号随节点半径缩放，小节点不溢出、大节点不空荡
        float glyphScale = clamp(node.radius / 27.0F, 0.6F, 1.55F)
                * (school.glyph.length() > 1 ? 0.74F : 1.0F);
        float labelScale = clamp(node.radius / 34.0F, 0.62F, 1.0F);
        int glyphH = Math.round(9 * glyphScale);
        int labelH = Math.round(9 * labelScale);
        int blockTop = node.cy - (glyphH + labelH + 2) / 2;
        drawScaledCentered(graphics, school.glyph, node.cx, blockTop, color, glyphScale);
        drawScaledCentered(graphics, school.label, node.cx, blockTop + glyphH + 2, 0xFFE8EDF7, labelScale);
    }

    private void drawSchoolDetail(GuiGraphics graphics, Layout l, DestinyData.School school,
                                  int x, int y, int w, int h) {
        drawPanel(graphics, x, y, w, h);
        int inset = clamp(l.s(16), 6, 16);
        int textX = x + inset;
        int textW = Math.max(30, w - inset * 2);
        int cursorY = y + clamp(l.s(14), 5, 14);

        float nameScale = fitScale(school.label, textW, 1.55F * l.textScale);
        drawScaledText(graphics, school.label, textX, cursorY, school.color, nameScale);
        cursorY += Math.round(15 * nameScale) + l.s(6);
        drawBody(graphics, l, "对应法术：" + school.flows, textX, cursorY, textW, 0xFFB9C4D8);
        cursorY += l.lineH() + l.s(6);
        graphics.fill(textX, cursorY, x + w - inset, cursorY + 1, alpha(school.color, 0x88));
        cursorY += l.s(10);

        boolean showHint = h >= 170;
        int hintH = showHint ? l.lineH() * 2 + l.s(8) : 0;
        int rowsTop = cursorY;
        int rowsAvail = Math.max(28, y + h - inset - hintH - rowsTop);
        int rowH = rowsAvail / 4;
        boolean twoLine = rowH >= l.lineH() * 2 + 2 && w >= 170;

        for (DestinyData.Tier tier : DestinyData.Tier.values()) {
            int rowY = rowsTop + tier.ordinal() * rowH;
            if (twoLine) {
                drawBody(graphics, l, tier.symbol + " " + tier.label, textX, rowY, textW, tier.color);
                int barX = textX + Math.round(font.width(tier.symbol + " " + tier.label) * l.textScale)
                        + l.s(14);
                if (barX + font.width(tier.progressBar()) * l.textScale <= textX + textW) {
                    drawBody(graphics, l, tier.progressBar(), barX, rowY, textX + textW - barX, tier.color);
                }
                drawBody(graphics, l, DestinyData.buffText(school, tier),
                        textX, rowY + l.lineH(), textW, 0xFFE8EDF7);
            } else {
                // 紧凑单行：符号 等阶 增减伤，超宽省略
                String line = tier.symbol + " " + tier.label + "  " + DestinyData.buffText(school, tier);
                drawBody(graphics, l, line, textX, rowY + Math.max(0, (rowH - l.lineH()) / 2),
                        textW, tier.color);
            }
        }

        if (showHint) {
            int hintY = y + h - inset - l.lineH() * 2;
            drawBody(graphics, l, "点击星盘节点进入二次确认", textX, hintY, textW, 0xFFFFD76A);
            drawBody(graphics, l, "定命后系别不可更改", textX, hintY + l.lineH(), textW, 0xFF9AA7BD);
        }
    }

    private void renderConfirm(GuiGraphics graphics, Layout l, int mouseX, int mouseY) {
        graphics.fill(l.panelX, l.panelY, l.panelX + l.panelW, l.panelY + l.panelH, 0xB8050814);
        int boxW = Math.min(470, l.panelW - l.pad * 2);
        int boxH = Math.min(330, l.panelH - l.pad * 2);
        boxW = Math.min(boxW, l.panelW);
        boxH = Math.min(boxH, l.panelH);
        int boxX = l.panelX + (l.panelW - boxW) / 2;
        int boxY = l.panelY + (l.panelH - boxH) / 2;
        drawPanel(graphics, boxX, boxY, boxW, boxH);

        int inset = clamp(l.s(18), 7, 18);
        int buttonH = clamp(l.s(28), 20, 28);
        int buttonY = boxY + boxH - inset - buttonH;
        int titleY = boxY + clamp(l.s(16), 6, 16);
        float tScale = fitScale("确认定命", boxW - inset * 2, titleScale(l));
        drawScaledCentered(graphics, "确认定命", boxX + boxW / 2, titleY, 0xFFFFD76A, tScale);

        // 标题与按钮之间的可用高度，按比例分给徽记 / 等阶表 / 警告行
        int contentTop = titleY + Math.round(16 * tScale) + l.s(8);
        int contentAvail = Math.max(50, buttonY - l.s(10) - contentTop);
        int emblemR = clamp((int) (contentAvail * 0.20F), 8, 38);
        int emblemCy = contentTop + emblemR;
        drawCircle(graphics, boxX + boxW / 2, emblemCy, emblemR, 0xE60A101F);
        drawRing(graphics, boxX + boxW / 2, emblemCy, emblemR, alpha(selected.color, 0xFF));
        drawRing(graphics, boxX + boxW / 2, emblemCy,
                Math.max(4, emblemR - Math.max(3, emblemR / 6)), alpha(selected.color, 0x55));
        float glyphScale = clamp(emblemR / 21.0F, 0.65F, 1.8F)
                * (selected.glyph.length() > 1 ? 0.74F : 1.0F);
        drawScaledCentered(graphics, selected.glyph, boxX + boxW / 2,
                emblemCy - Math.round(4.5F * glyphScale), selected.color, glyphScale);

        int cursorY = emblemCy + emblemR + l.s(8);
        if (boxH >= 170) {
            drawBodyCentered(graphics, l, selected.label + "  ·  " + selected.flows,
                    boxX + boxW / 2, cursorY, 0xFFE8EDF7);
            cursorY += l.lineH() + l.s(8);
        }

        int warnLines = boxH >= 240 ? 2 : 1;
        int tableAvail = Math.max(28,
                buttonY - l.s(8) - warnLines * l.lineH() - l.s(6) - cursorY);
        int rowH = clamp(tableAvail / 4, l.lineH(), Math.round(18 * l.textScale) + 4);
        int labelColW = Math.round(boxW * 0.30F);
        for (DestinyData.Tier tier : DestinyData.Tier.values()) {
            int rowY = cursorY + tier.ordinal() * rowH;
            drawBody(graphics, l, tier.symbol + " " + tier.label,
                    boxX + inset + l.s(10), rowY, labelColW, tier.color);
            drawBody(graphics, l, DestinyData.buffText(selected, tier),
                    boxX + inset + labelColW, rowY, boxW - inset * 2 - labelColW, 0xFFE8EDF7);
        }
        int warnY = cursorY + 4 * rowH + l.s(6);
        if (warnY + l.lineH() <= buttonY - 2) {
            drawBodyCentered(graphics, l, "天命一经定下，终生不可更改系别！",
                    boxX + boxW / 2, warnY, 0xFFFF5555);
        }
        if (warnLines > 1) {
            drawBodyCentered(graphics, l, "本包没有换系道具，等阶可升、系别锁定 · 初始等阶随机抽取",
                    boxX + boxW / 2, warnY + l.lineH(), 0xFFFFB86B);
        }

        int gap = clamp(l.s(16), 8, 16);
        int buttonW = Math.min(118, (boxW - inset * 2 - gap) / 2);
        buttonW = Math.max(56, buttonW);
        primaryButton = new Rect(boxX + boxW / 2 - gap / 2 - buttonW, buttonY, buttonW, buttonH);
        secondaryButton = new Rect(boxX + boxW / 2 + gap / 2, buttonY, buttonW, buttonH);
        drawButton(graphics, l, primaryButton, waitingForResult ? "定命中…" : "确认定命",
                primaryButton.contains(mouseX, mouseY), 0xFF7DFF9A);
        drawButton(graphics, l, secondaryButton, "返回重选",
                secondaryButton.contains(mouseX, mouseY), 0xFFD8DEE9);
    }

    private void renderStatus(GuiGraphics graphics, Layout l, int mouseX, int mouseY, boolean result) {
        DestinyData.State state = ClientDestinyData.state();
        boolean subtitle = false;
        drawHeader(l, graphics, result ? "✦  命格已定  ✦" : "✦  命盘  ✦",
                result && state.tier() == 3 ? 0xFFFFD76A : 0xFFE8EDF7, null);

        int buttonH = clamp(l.s(30), 20, 30);
        int buttonY = l.panelY + l.panelH - l.pad - buttonH;
        int contentY = l.panelY + headerH(l, subtitle);
        int contentH = Math.max(40, buttonY - l.s(12) - contentY);

        if (!state.chosen()) {
            int cx = l.panelX + l.panelW / 2;
            int radius = clamp(Math.min((int) (contentH * 0.34F), (int) (l.panelW * 0.16F)), 18, 92);
            int cy = contentY + contentH / 2 - l.lineH();
            drawTaiji(graphics, cx, cy, radius, 0x33D8DEE9, 0x22070B18);
            drawRing(graphics, cx, cy, radius + clamp(l.s(12), 5, 12), 0x665B6B8C);
            drawBodyCentered(graphics, l, "尚未定命", cx, cy + radius + l.s(16), 0xFFE8EDF7);
            if (l.panelH >= 210) {
                drawBodyCentered(graphics, l, "右键命石，或在此前往星盘择定五行与混沌",
                        cx, cy + radius + l.s(16) + l.lineH() + 2, 0xFF9AA7BD);
            }
            int buttonW = Math.min(140, l.panelW - l.pad * 2);
            primaryButton = new Rect(cx - buttonW / 2, buttonY, buttonW, buttonH);
            drawButton(graphics, l, primaryButton, "前往择定",
                    primaryButton.contains(mouseX, mouseY), 0xFFFFD76A);
            return;
        }

        DestinyData.School school = state.school().orElse(DestinyData.School.METAL);
        DestinyData.Tier tier = state.tierValue();
        selected = school;

        int gap = clamp(l.s(22), 8, 22);
        int minDetailW = l.compact ? 110 : 230;
        int emblemSize = Math.min(contentH,
                Math.min((int) (l.panelW * 0.42F), l.panelW - l.pad * 2 - gap - minDetailW));
        emblemSize = Math.max(56, emblemSize);
        int emblemX = l.panelX + l.pad;
        int emblemY = contentY + Math.max(0, (contentH - emblemSize) / 2);
        int cx = emblemX + emblemSize / 2;
        int cy = emblemY + emblemSize / 2;
        int radius = Math.max(20, emblemSize / 2 - clamp(l.s(12), 4, 12));

        if (result && tier == DestinyData.Tier.SUPREME) {
            int rayIn = radius + clamp(l.s(8), 3, 8);
            int rayOut = radius + clamp(l.s(30), 10, 30);
            for (int i = 0; i < 24; i++) {
                double angle = i * Math.PI / 12.0D;
                int x1 = cx + (int) (Math.cos(angle) * rayIn);
                int y1 = cy + (int) (Math.sin(angle) * rayIn);
                int x2 = cx + (int) (Math.cos(angle) * rayOut);
                int y2 = cy + (int) (Math.sin(angle) * rayOut);
                drawLine(graphics, x1, y1, x2, y2, 0x88FFD76A);
            }
        }
        drawTaiji(graphics, cx, cy, radius, alpha(school.color, 0x2A), 0xD9070B18);
        drawRing(graphics, cx, cy, radius, alpha(school.color, 0xFF));
        drawRing(graphics, cx, cy, Math.max(6, radius - clamp(l.s(10), 3, 10)), alpha(tier.color, 0xAA));
        drawRing(graphics, cx, cy, Math.max(6, radius - clamp(l.s(22), 6, 22)), 0x445B6B8C);
        float glyphScale = clamp(radius / 34.0F, 0.8F, 3.0F)
                * (school.glyph.length() > 1 ? 0.67F : 1.0F);
        float labelScale = clamp(radius / 62.0F, 0.75F, 1.45F);
        int glyphH = Math.round(9 * glyphScale);
        int labelH = Math.round(9 * labelScale);
        int blockTop = cy - (glyphH + labelH + l.s(10)) / 2;
        drawScaledCentered(graphics, school.glyph, cx, blockTop, school.color, glyphScale);
        drawScaledCentered(graphics, school.label, cx, blockTop + glyphH + l.s(10),
                0xFFE8EDF7, labelScale);

        int detailX = emblemX + emblemSize + gap;
        int detailW = Math.max(70, l.panelX + l.panelW - l.pad - detailX);
        int detailY = contentY;
        int detailH = contentH;
        drawPanel(graphics, detailX, detailY, detailW, detailH);
        int inset = clamp(l.s(20), 7, 20);
        int textX = detailX + inset;
        int textW = Math.max(36, detailW - inset * 2);
        // 纵向按详情高度均分步距，内容再多也不溢出面板
        int step = clamp(detailH / 11, 7, 30);
        int cursorY = detailY + clamp(l.s(18), 6, 18);

        drawBody(graphics, l, result ? "定命结果" : "当前命格", textX, cursorY, textW, 0xFF9AA7BD);
        cursorY += step;
        float nameScale = fitScale(school.label, textW, 1.8F * l.textScale);
        drawScaledText(graphics, school.label, textX, cursorY, school.color, nameScale);
        cursorY += Math.max(step, Math.round(14 * nameScale));
        if (detailH >= 120) {
            drawBody(graphics, l, "对应法术：" + school.flows, textX, cursorY, textW, 0xFFB9C4D8);
        }
        cursorY += step;
        graphics.fill(textX, cursorY, detailX + detailW - inset, cursorY + 1, alpha(school.color, 0x88));
        cursorY += Math.max(6, step / 2);

        float tierScale = fitScale(tier.symbol + " " + tier.label, textW, 1.55F * l.textScale);
        drawScaledText(graphics, tier.symbol + " " + tier.label, textX, cursorY, tier.color, tierScale);
        cursorY += Math.max(step, Math.round(13 * tierScale));
        int segGap = clamp(l.s(8), 3, 8);
        int segW = Math.max(14, (textW - segGap * 3) / 4);
        int segH = clamp(l.s(8), 4, 8);
        for (int i = 0; i < 4; i++) {
            int segX = textX + i * (segW + segGap);
            int segColor = i <= tier.ordinal() ? alpha(tier.color, 0xFF) : 0xFF2A3448;
            graphics.fill(segX, cursorY, segX + segW, cursorY + segH, segColor);
        }
        cursorY += segH + Math.max(5, step / 2);
        if (cursorY + l.lineH() <= detailY + detailH - 4) {
            drawBody(graphics, l, tier.progressBar(), textX, cursorY, textW, tier.color);
        }
        cursorY += step;
        String buff = DestinyData.buffText(school, tier);
        float buffScale = fitScale(buff, textW, 1.18F * l.textScale);
        drawScaledText(graphics, buff, textX, cursorY, 0xFFE8EDF7, buffScale);
        cursorY += Math.max(step, Math.round(12 * buffScale));
        if (cursorY + l.lineH() * 2 <= detailY + detailH - 4) {
            drawBody(graphics, l, "下一阶", textX, cursorY, textW, 0xFF9AA7BD);
            cursorY += l.lineH() + 2;
            drawBody(graphics, l, DestinyData.nextTierHint(state.tier()),
                    textX, cursorY, textW, 0xFFFFD76A);
        }

        if (result) {
            int btnGap = clamp(l.s(16), 8, 16);
            int buttonW = Math.min(124, (l.panelW - l.pad * 2 - btnGap) / 2);
            buttonW = Math.max(56, buttonW);
            primaryButton = new Rect(l.panelX + l.panelW / 2 - btnGap / 2 - buttonW,
                    buttonY, buttonW, buttonH);
            secondaryButton = new Rect(l.panelX + l.panelW / 2 + btnGap / 2,
                    buttonY, buttonW, buttonH);
            drawButton(graphics, l, primaryButton, "查看命格",
                    primaryButton.contains(mouseX, mouseY), 0xFFFFD76A);
            drawButton(graphics, l, secondaryButton, "关闭",
                    secondaryButton.contains(mouseX, mouseY), 0xFFD8DEE9);
        } else {
            int buttonW = Math.min(140, l.panelW - l.pad * 2);
            primaryButton = new Rect(l.panelX + l.panelW / 2 - buttonW / 2, buttonY, buttonW, buttonH);
            drawButton(graphics, l, primaryButton, "关闭",
                    primaryButton.contains(mouseX, mouseY), 0xFFD8DEE9);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (closeButton != null && closeButton.contains(mouseX, mouseY)) {
            onClose();
            return true;
        }

        switch (mode) {
            case CHOOSE -> {
                for (Node node : nodes) {
                    if (node.contains(mouseX, mouseY)) {
                        selected = node.school;
                        mode = Mode.CONFIRM;
                        return true;
                    }
                }
            }
            case CONFIRM -> {
                if (!waitingForResult && primaryButton != null && primaryButton.contains(mouseX, mouseY)) {
                    waitingForResult = true;
                    DestinyNetwork.chooseFromClient(selected.id);
                    return true;
                }
                if (secondaryButton != null && secondaryButton.contains(mouseX, mouseY)) {
                    waitingForResult = false;
                    mode = Mode.CHOOSE;
                    return true;
                }
            }
            case STATUS -> {
                if (primaryButton != null && primaryButton.contains(mouseX, mouseY)) {
                    if (ClientDestinyData.state().chosen()) {
                        onClose();
                    } else {
                        mode = Mode.CHOOSE;
                    }
                    return true;
                }
            }
            case RESULT -> {
                if (primaryButton != null && primaryButton.contains(mouseX, mouseY)) {
                    mode = Mode.STATUS;
                    return true;
                }
                if (secondaryButton != null && secondaryButton.contains(mouseX, mouseY)) {
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void drawBackdrop(GuiGraphics graphics) {
        graphics.fillGradient(0, 0, width, height, 0xFF050914, 0xFF10182B);
        drawCircle(graphics, width / 5, height / 4, Math.max(width, height) / 4, 0x142B4A7A);
        drawCircle(graphics, width * 4 / 5, height * 3 / 4, Math.max(width, height) / 4, 0x122B1A4A);
        int stars = clamp(width * height / 9000, 60, 220);
        for (int i = 0; i < stars; i++) {
            int x = Math.floorMod(i * 197 + 31, Math.max(1, width));
            int y = Math.floorMod(i * 149 + 67, Math.max(1, height));
            int size = i % 13 == 0 ? 2 : 1;
            int alpha = 0x55 + (i % 5) * 0x22;
            graphics.fill(x, y, x + size, y + size, alpha << 24 | 0xD8E6FF);
        }
    }

    private void drawPanel(GuiGraphics graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0xD90A101F);
        graphics.fill(x, y, x + w, y + 1, 0xFF5B6B8C);
        graphics.fill(x, y + h - 1, x + w, y + h, 0xFF34425E);
        graphics.fill(x, y, x + 1, y + h, 0xFF5B6B8C);
        graphics.fill(x + w - 1, y, x + w, y + h, 0xFF34425E);
        if (w > 8 && h > 8) {
            graphics.fill(x + 3, y + 3, x + w - 3, y + 4, 0x335B6B8C);
        }
    }

    private void drawButton(GuiGraphics graphics, Layout l, Rect rect, String text,
                            boolean hovered, int textColor) {
        graphics.fill(rect.x, rect.y, rect.x + rect.w, rect.y + rect.h,
                hovered ? 0xE61B2A47 : 0xD90D1628);
        graphics.fill(rect.x, rect.y, rect.x + rect.w, rect.y + 1, hovered ? 0xFFFFD76A : 0xFF5B6B8C);
        graphics.fill(rect.x, rect.y + rect.h - 1, rect.x + rect.w, rect.y + rect.h, 0xFF34425E);
        graphics.fill(rect.x, rect.y, rect.x + 1, rect.y + rect.h, hovered ? 0xFFFFD76A : 0xFF5B6B8C);
        graphics.fill(rect.x + rect.w - 1, rect.y, rect.x + rect.w, rect.y + rect.h, 0xFF34425E);
        float scale = fitScale(text, rect.w - 6, l.textScale);
        drawScaledCentered(graphics, text, rect.x + rect.w / 2,
                rect.y + (rect.h - Math.round(9 * scale)) / 2, textColor, scale);
    }

    /** 正文绘制：按 textScale 缩放，超宽省略。 */
    private void drawBody(GuiGraphics graphics, Layout l, String text, int x, int y, int maxW, int color) {
        drawScaledText(graphics, ellipsize(text, maxW, l.textScale), x, y, color, l.textScale);
    }

    private void drawBodyCentered(GuiGraphics graphics, Layout l, String text, int cx, int y, int color) {
        int maxW = l.panelW - l.pad * 2;
        float scale = fitScale(text, maxW, l.textScale);
        drawScaledCentered(graphics, text, cx, y, color, scale);
    }

    private float fitScale(String text, int maxW, float desired) {
        int w = font.width(text);
        if (w <= 0 || maxW <= 0) {
            return desired;
        }
        return Math.min(desired, maxW / (float) w);
    }

    private String ellipsize(String text, int maxW, float scale) {
        if (font.width(text) * scale <= maxW) {
            return text;
        }
        String t = text;
        while (t.length() > 1 && font.width(t + "…") * scale > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "…";
    }

    private void drawScaledCentered(GuiGraphics graphics, String text, int cx, int y, int color, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawCenteredString(font, text, 0, 0, color);
        graphics.pose().popPose();
    }

    private void drawScaledText(GuiGraphics graphics, String text, int x, int y, int color, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private void drawCircle(GuiGraphics graphics, int cx, int cy, int radius, int color) {
        if (radius <= 0) {
            return;
        }
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.sqrt((double) radius * radius - (double) dy * dy);
            graphics.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private void drawRing(GuiGraphics graphics, int cx, int cy, int radius, int color) {
        if (radius <= 0) {
            return;
        }
        int steps = Math.max(48, radius * 5);
        for (int i = 0; i < steps; i++) {
            double angle = i * Math.PI * 2.0D / steps;
            int x = cx + (int) Math.round(Math.cos(angle) * radius);
            int y = cy + (int) Math.round(Math.sin(angle) * radius);
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void drawLine(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps == 0) {
            graphics.fill(x1, y1, x1 + 1, y1 + 1, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int x = x1 + (x2 - x1) * i / steps;
            int y = y1 + (y2 - y1) * i / steps;
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void drawTaiji(GuiGraphics graphics, int cx, int cy, int radius, int light, int dark) {
        if (radius <= 0) {
            return;
        }
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.sqrt((double) radius * radius - (double) dy * dy);
            int split = (int) Math.round(Math.sin((double) dy / radius * Math.PI / 2.0D) * radius * 0.42D);
            graphics.fill(cx - half, cy + dy, cx + split, cy + dy + 1, light);
            graphics.fill(cx + split, cy + dy, cx + half + 1, cy + dy + 1, dark);
        }
        drawCircle(graphics, cx, cy - radius / 2, Math.max(3, radius / 7), dark);
        drawCircle(graphics, cx, cy + radius / 2, Math.max(3, radius / 7), light);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int alpha(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0x00FFFFFF);
    }
}
