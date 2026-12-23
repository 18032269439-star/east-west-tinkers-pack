package com.destinyui;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;

/**
 * Reads the destiny state written by the pack's KubeJS scripts.
 *
 * KubeJS player.persistentData is not Forge's Entity#getPersistentData():
 * KubeJS keeps its own CompoundTag in a mixin-added Entity field and saves it
 * under the entity NBT key "KubeJSPersistentData". This reader therefore
 * reflects that live field first, then falls back to nested/direct Forge data
 * for robustness if the script side ever mirrors the values there.
 */
public final class DestinyStateReader {
    private static Field kubeJsPersistentDataField;
    private static boolean fieldLookupDone;

    private DestinyStateReader() {
    }

    public static DestinyData.State read(ServerPlayer player) {
        CompoundTag tag = kubeJsTag(player);
        DestinyData.State state = fromTag(tag);
        if (state.chosen()) {
            return state;
        }

        CompoundTag forgeData = ((net.minecraftforge.common.extensions.IForgeEntity) player).getPersistentData();
        state = fromTag(forgeData.getCompound("KubeJSPersistentData"));
        if (state.chosen()) {
            return state;
        }
        return fromTag(forgeData);
    }

    private static DestinyData.State fromTag(CompoundTag tag) {
        if (tag == null || !tag.contains("destinySchool")) {
            return DestinyData.State.NONE;
        }
        String school = tag.getString("destinySchool");
        int tier = Math.max(0, Math.min(3, tag.getInt("destinyTier")));
        return DestinyData.School.byId(school).isPresent()
                ? new DestinyData.State(school, tier)
                : DestinyData.State.NONE;
    }

    static CompoundTag kubeJsTag(ServerPlayer player) {
        Field field = kubeJsField();
        if (field == null) {
            return null;
        }
        try {
            Object value = field.get(player);
            return value instanceof CompoundTag compound ? compound : null;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return null;
        }
    }

    private static Field kubeJsField() {
        if (fieldLookupDone) {
            return kubeJsPersistentDataField;
        }
        fieldLookupDone = true;
        try {
            kubeJsPersistentDataField = Entity.class.getDeclaredField("kjs$persistentData");
            kubeJsPersistentDataField.setAccessible(true);
        } catch (NoSuchFieldException | RuntimeException ignored) {
            kubeJsPersistentDataField = null;
        }
        return kubeJsPersistentDataField;
    }
}
