package com.destinyui;

import com.destinyui.client.DestinyHudConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(DestinyUiMod.MOD_ID)
public final class DestinyUiMod {
    public static final String MOD_ID = "destinyui";

    public DestinyUiMod() {
        DestinyNetwork.register();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, DestinyHudConfig.SPEC));
    }
}
