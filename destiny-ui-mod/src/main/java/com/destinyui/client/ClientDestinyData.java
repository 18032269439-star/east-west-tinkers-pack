package com.destinyui.client;

import com.destinyui.DestinyData;
import com.destinyui.DestinyNetwork;
import com.destinyui.QimenState;
import net.minecraft.client.Minecraft;

public final class ClientDestinyData {
    private static DestinyData.State state = DestinyData.State.NONE;
    private static boolean qimenUnlocked;
    private static int qimenPhase = QimenState.PHASE_LOCKED;
    private static int qimenRemainingTicks;
    private static long qimenSyncMillis;

    private ClientDestinyData() {
    }

    public static DestinyData.State state() {
        return state;
    }

    public static boolean qimenUnlocked() {
        return qimenUnlocked;
    }

    public static int qimenPhase() {
        return qimenPhase;
    }

    /** Remaining active/cooldown ticks, interpolated between server syncs. */
    public static int qimenRemainingTicks() {
        if (qimenPhase != QimenState.PHASE_ACTIVE && qimenPhase != QimenState.PHASE_COOLDOWN) {
            return 0;
        }
        long elapsedTicks = (System.currentTimeMillis() - qimenSyncMillis) / 50L;
        return (int) Math.max(0L, qimenRemainingTicks - elapsedTicks);
    }

    public static void applySync(String schoolId, int tier, int openMode,
                                 boolean unlocked, int phase, int remainingTicks) {
        state = new DestinyData.State(schoolId == null ? "" : schoolId,
                Math.max(0, Math.min(3, tier)));
        qimenUnlocked = unlocked;
        qimenPhase = phase;
        qimenRemainingTicks = Math.max(0, remainingTicks);
        qimenSyncMillis = System.currentTimeMillis();

        Minecraft minecraft = Minecraft.getInstance();
        if (openMode == DestinyNetwork.OPEN_AUTO) {
            minecraft.setScreen(new DestinyScreen(state.chosen()
                    ? DestinyScreen.Mode.STATUS
                    : DestinyScreen.Mode.CHOOSE));
        } else if (openMode == DestinyNetwork.OPEN_STATUS) {
            minecraft.setScreen(new DestinyScreen(DestinyScreen.Mode.STATUS));
        } else if (openMode == DestinyNetwork.OPEN_RESULT) {
            minecraft.setScreen(new DestinyScreen(DestinyScreen.Mode.RESULT));
        } else if (minecraft.screen instanceof DestinyScreen screen) {
            screen.refreshFromSync();
        }
    }
}
