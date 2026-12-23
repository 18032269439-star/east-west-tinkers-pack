package com.destinyui.client;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client config for the destiny/qimen HUD (config/destinyui-client.toml). */
public final class DestinyHudConfig {
    public enum Position {
        TOP_LEFT, BOTTOM_LEFT, TOP_RIGHT, BOTTOM_RIGHT
    }

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.EnumValue<Position> POSITION;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("hud");
        ENABLED = builder
                .comment("Show the destiny school/tier and qimen status HUD.")
                .define("enabled", true);
        POSITION = builder
                .comment("HUD corner: TOP_LEFT, BOTTOM_LEFT, TOP_RIGHT, BOTTOM_RIGHT.")
                .defineEnum("position", Position.TOP_LEFT);
        builder.pop();
        SPEC = builder.build();
    }

    private DestinyHudConfig() {
    }
}
