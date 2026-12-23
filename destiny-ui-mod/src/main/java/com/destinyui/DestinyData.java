package com.destinyui;

import java.util.Arrays;
import java.util.Optional;

public final class DestinyData {
    private DestinyData() {
    }

    public enum School {
        METAL("metal", "金行", "金", "雷霆 / 圣裁", 0xFFFFFF),
        WOOD("wood", "木行", "木", "自然 / 剧毒", 0x55FF55),
        WATER("water", "水行", "水", "寒冰", 0x55FFFF),
        FIRE("fire", "火行", "火", "烈焰 / 爆裂", 0xFF5555),
        EARTH("earth", "土行", "土", "唤魔 / 两仪", 0xFFAA00),
        CHAOS("chaos", "混沌", "混沌", "末影 / 鲜血 / 邪术 / 东方魂灵", 0xB45CFF);

        public final String id;
        public final String label;
        public final String glyph;
        public final String flows;
        public final int color;

        School(String id, String label, String glyph, String flows, int color) {
            this.id = id;
            this.label = label;
            this.glyph = glyph;
            this.flows = flows;
            this.color = color;
        }

        public boolean isChaos() {
            return this == CHAOS;
        }

        public static Optional<School> byId(String id) {
            return Arrays.stream(values()).filter(s -> s.id.equals(id)).findFirst();
        }
    }

    public enum Tier {
        COMMON("普通", "○", 0xAAAAAA, 10, -10, 10),
        RARE("卓越", "◈", 0x55FFFF, 30, -20, 12),
        EPIC("史诗", "❖", 0xAA00AA, 60, -35, 16),
        SUPREME("极致", "✦", 0xFFAA00, 100, -50, 20);

        public final String label;
        public final String symbol;
        public final int color;
        public final int elemBuff;
        public final int elemNerf;
        public final int chaosBuff;

        Tier(String label, String symbol, int color, int elemBuff, int elemNerf, int chaosBuff) {
            this.label = label;
            this.symbol = symbol;
            this.color = color;
            this.elemBuff = elemBuff;
            this.elemNerf = elemNerf;
            this.chaosBuff = chaosBuff;
        }

        public static Tier byIndex(int index) {
            if (index < 0 || index >= values().length) {
                return COMMON;
            }
            return values()[index];
        }

        public String progressBar() {
            int filled = ordinal() + 1;
            return "▪".repeat(filled) + "▫".repeat(4 - filled);
        }
    }

    public record State(String schoolId, int tier) {
        public static final State NONE = new State("", 0);

        public boolean chosen() {
            return School.byId(schoolId).isPresent();
        }

        public Optional<School> school() {
            return School.byId(schoolId);
        }

        public Tier tierValue() {
            return Tier.byIndex(tier);
        }
    }

    public static String buffText(School school, Tier tier) {
        if (school.isChaos()) {
            return "本系 +" + tier.chaosBuff + "%  ·  异系 0%（无惩罚）";
        }
        return "本系 +" + tier.elemBuff + "%  ·  异系 " + tier.elemNerf + "%";
    }

    public static String nextTierHint(int tierIndex) {
        return switch (tierIndex) {
            case 0 -> "可使用洗髓丹晋升（65% 升卓越，保底不掉级）";
            case 1 -> "可使用洗髓丹晋升（40% 升史诗，保底不掉级）";
            case 2 -> "史诗封顶，仅太初至宝可入极致";
            default -> "已臻极致，天命圆满";
        };
    }
}
