package com.destinyui.client;

import com.destinyui.DestinyNetwork;
import com.destinyui.DestinyUiMod;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DestinyUiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientForgeEvents {
    private ClientForgeEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        while (ClientModEvents.OPEN_KEY.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                DestinyNetwork.requestFromClient(DestinyNetwork.OPEN_STATUS);
            }
        }
        if (ClientModEvents.WHEEL_KEY.isDown()
                && minecraft.player != null && minecraft.screen == null) {
            minecraft.setScreen(new SkillWheelScreen());
        }
    }
}
