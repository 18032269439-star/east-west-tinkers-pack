package com.destinyui.client;

import com.destinyui.DestinyData;
import com.destinyui.QimenState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * 常驻 HUD：命格系别+等阶色标，及风后奇门状态（展开/冷却/就绪）。
 * 未定命不显示命格行，未解锁不显示奇门行，两者皆无则整块不画。
 * 深色底+金边，与命格界面/轮盘风格一致；位置由客户端配置决定。
 */
public final class DestinyHud implements IGuiOverlay {
    private static final int BG = 0xB8050814;
    private static final int BORDER = 0xFF8A6A2A;
    private static final int TEXT = 0xFFE8EDF7;
    private static final int MUTED = 0xFF9AA7BD;
    private static final int GOLD = 0xFFFFD76A;
    private static final int READY = 0xFF7DFF9A;

    private static ItemStack destinyStoneIcon;
    private static ItemStack qimenIcon;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!DestinyHudConfig.ENABLED.get()
                || minecraft.player == null
                || minecraft.options.hideGui
                || minecraft.screen != null) {
            return;
        }

        DestinyData.State state = ClientDestinyData.state();
        boolean showDestiny = state.chosen();
        boolean showQimen = ClientDestinyData.qimenUnlocked();
        if (!showDestiny && !showQimen) {
            return;
        }

        Font font = minecraft.font;
        String destinyText = "";
        int destinyColor = TEXT;
        if (showDestiny) {
            DestinyData.School school = state.school().orElseThrow();
            DestinyData.Tier tier = state.tierValue();
            destinyText = school.label + " " + tier.symbol + " " + tier.label;
            destinyColor = 0xFF000000 | tier.color;
        }
        String qimenText = "";
        int qimenColor = TEXT;
        if (showQimen) {
            int seconds = (ClientDestinyData.qimenRemainingTicks() + 19) / 20;
            switch (ClientDestinyData.qimenPhase()) {
                case QimenState.PHASE_ACTIVE -> {
                    qimenText = "风后奇门 · 展开中 " + seconds + "s";
                    qimenColor = GOLD;
                }
                case QimenState.PHASE_COOLDOWN -> {
                    qimenText = "风后奇门 · 冷却 " + seconds + "s";
                    qimenColor = MUTED;
                }
                default -> {
                    qimenText = "风后奇门 · 就绪";
                    qimenColor = READY;
                }
            }
        }

        int lines = (showDestiny ? 1 : 0) + (showQimen ? 1 : 0);
        int textW = Math.max(font.width(destinyText), font.width(qimenText));
        int panelW = 6 + 18 + textW + 6;
        int panelH = 5 + lines * 18 + 3;
        // 小窗口收缩：面板不超过屏幕宽度的 60%
        panelW = Math.min(panelW, Math.max(60, (int) (screenWidth * 0.6)));

        int x;
        int y;
        switch (DestinyHudConfig.POSITION.get()) {
            case BOTTOM_LEFT -> {
                x = 4;
                y = screenHeight - panelH - 4;
            }
            case TOP_RIGHT -> {
                x = screenWidth - panelW - 4;
                y = 4;
            }
            case BOTTOM_RIGHT -> {
                x = screenWidth - panelW - 4;
                y = screenHeight - panelH - 4;
            }
            default -> {
                x = 4;
                y = 4;
            }
        }

        graphics.fill(x, y, x + panelW, y + panelH, BG);
        graphics.fill(x, y, x + panelW, y + 1, BORDER);
        graphics.fill(x, y + panelH - 1, x + panelW, y + panelH, BORDER);
        graphics.fill(x, y, x + 1, y + panelH, BORDER);
        graphics.fill(x + panelW - 1, y, x + panelW, y + panelH, BORDER);

        int rowY = y + 4;
        if (showDestiny) {
            drawRow(graphics, font, destinyStoneIcon(), destinyText, destinyColor, x + 5, rowY);
            rowY += 18;
        }
        if (showQimen) {
            drawRow(graphics, font, qimenIcon(), qimenText, qimenColor, x + 5, rowY);
        }
    }

    private static void drawRow(GuiGraphics graphics, Font font, ItemStack icon,
                                String text, int color, int x, int y) {
        if (icon != null && !icon.isEmpty()) {
            graphics.renderItem(icon, x, y);
        }
        graphics.drawString(font, text, x + 19, y + 4, color, true);
    }

    private static ItemStack destinyStoneIcon() {
        if (destinyStoneIcon == null) {
            destinyStoneIcon = iconOf("kubejs:destiny_stone");
        }
        return destinyStoneIcon;
    }

    private static ItemStack qimenIcon() {
        if (qimenIcon == null) {
            qimenIcon = iconOf("kubejs:qimen_compass");
        }
        return qimenIcon;
    }

    private static ItemStack iconOf(String itemId) {
        Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(itemId));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }
}
