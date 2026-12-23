package com.destinyui;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * Reads the 风后奇门 (qimen) state written by kubejs/server_scripts/qimen_logic.js.
 *
 * Unlock/cooldown/expiry live in Forge persistentData's PlayerPersisted
 * compound (qimenUnlocked / qimenReadyAtTick / qimenExpireAtTick), with a
 * KubeJS-persistentData fallback mirroring the script side. Tick values are
 * absolute server tick counts; after a server restart the counter resets, so
 * implausibly large remainders are treated as ready/inactive.
 */
public record QimenState(boolean unlocked, int phase, int remainingTicks) {
    public static final int PHASE_LOCKED = 0;
    public static final int PHASE_READY = 1;
    public static final int PHASE_ACTIVE = 2;
    public static final int PHASE_COOLDOWN = 3;

    private static final long DURATION_TICKS = 1200L; // 60s
    private static final long COOLDOWN_TICKS = 500L;  // 25s

    public static final QimenState LOCKED = new QimenState(false, PHASE_LOCKED, 0);

    public static QimenState read(ServerPlayer player) {
        CompoundTag persisted = persistedTag(player);
        if (persisted == null || !persisted.getBoolean("qimenUnlocked")) {
            return LOCKED;
        }
        long now = player.getServer() != null ? player.getServer().getTickCount() : 0L;

        long expireAt = persisted.getLong("qimenExpireAtTick");
        if (expireAt > now && expireAt - now <= DURATION_TICKS) {
            return new QimenState(true, PHASE_ACTIVE, (int) (expireAt - now));
        }
        long readyAt = persisted.getLong("qimenReadyAtTick");
        if (readyAt > now && readyAt - now <= COOLDOWN_TICKS) {
            return new QimenState(true, PHASE_COOLDOWN, (int) (readyAt - now));
        }
        return new QimenState(true, PHASE_READY, 0);
    }

    private static CompoundTag persistedTag(ServerPlayer player) {
        CompoundTag forgeData = ((net.minecraftforge.common.extensions.IForgeEntity) player).getPersistentData();
        if (forgeData.contains("PlayerPersisted")) {
            CompoundTag persisted = forgeData.getCompound("PlayerPersisted");
            if (persisted.contains("qimenUnlocked")) {
                return persisted;
            }
        }
        CompoundTag kubeJs = DestinyStateReader.kubeJsTag(player);
        if (kubeJs != null && kubeJs.contains("qimenUnlocked")) {
            return kubeJs;
        }
        return forgeData.contains("PlayerPersisted") ? forgeData.getCompound("PlayerPersisted") : null;
    }

    /** Change-detection signature; remaining time bucketed to whole seconds. */
    public String signature() {
        return unlocked + ":" + phase + ":" + (remainingTicks / 20);
    }
}
