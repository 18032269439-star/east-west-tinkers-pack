package com.destinyui;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DestinyUiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DestinyServerEvents {
    /** Last HUD signature sent per player, for change-only resync. */
    private static final java.util.Map<java.util.UUID, String> LAST_SIGNATURE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private DestinyServerEvents() {
    }

    /**
     * Once a second, resync players whose HUD state changed (tier up via
     * wash pill, qimen unlock/toggle/cooldown). Remaining time is bucketed
     * to whole seconds in the signature, so active/cooldown countdowns
     * refresh about once a second and the client interpolates in between.
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 20 != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            String signature = DestinyNetwork.hudSignature(player);
            if (!signature.equals(LAST_SIGNATURE.put(player.getUUID(), signature))) {
                DestinyNetwork.sync(player, DestinyNetwork.OPEN_NONE);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SIGNATURE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DestinyNetwork.sync(player, DestinyNetwork.OPEN_NONE);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DestinyNetwork.sync(player, DestinyNetwork.OPEN_NONE);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        String itemId = event.getItemStack().getItem().builtInRegistryHolder().key().location().toString();
        if (!"kubejs:destiny_stone".equals(itemId)) {
            return;
        }

        // Only cancel on the logical server. Cancelling the client event can
        // stop the use packet from ever reaching the server; the server then
        // authoritatively syncs state and asks the client to open the screen.
        if (event.getEntity() instanceof ServerPlayer player) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.0F);
            if (player.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1.0D, player.getZ(),
                        18, 0.45D, 0.45D, 0.45D, 0.02D);
            }
            DestinyNetwork.sync(player, DestinyNetwork.OPEN_AUTO);
        }
    }
}
