package com.destinyui;

import com.destinyui.client.ClientDestinyData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public final class DestinyNetwork {
    private static final String PROTOCOL = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(DestinyUiMod.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    public static final int OPEN_NONE = 0;
    public static final int OPEN_AUTO = 1;
    public static final int OPEN_STATUS = 2;
    public static final int OPEN_RESULT = 3;

    private static int nextId;

    private DestinyNetwork() {
    }

    public static void register() {
        CHANNEL.registerMessage(nextId++, SyncStatePacket.class,
                SyncStatePacket::encode, SyncStatePacket::decode, SyncStatePacket::handle);
        CHANNEL.registerMessage(nextId++, RequestStatePacket.class,
                RequestStatePacket::encode, RequestStatePacket::decode, RequestStatePacket::handle);
        CHANNEL.registerMessage(nextId++, ChooseSchoolPacket.class,
                ChooseSchoolPacket::encode, ChooseSchoolPacket::decode, ChooseSchoolPacket::handle);
        CHANNEL.registerMessage(nextId++, CastSkillPacket.class,
                CastSkillPacket::encode, CastSkillPacket::decode, CastSkillPacket::handle);
    }

    public static void sync(ServerPlayer player, int openMode) {
        DestinyData.State state = DestinyStateReader.read(player);
        QimenState qimen = QimenState.read(player);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncStatePacket(state.schoolId(), state.tier(), openMode,
                        qimen.unlocked(), qimen.phase(), qimen.remainingTicks()));
    }

    /** Signature of everything the HUD shows; used for change-only resync. */
    public static String hudSignature(ServerPlayer player) {
        DestinyData.State state = DestinyStateReader.read(player);
        return state.schoolId() + ":" + state.tier() + ":" + QimenState.read(player).signature();
    }

    public static void requestFromClient(int openMode) {
        CHANNEL.sendToServer(new RequestStatePacket(openMode));
    }

    public static void chooseFromClient(String schoolId) {
        CHANNEL.sendToServer(new ChooseSchoolPacket(schoolId));
    }

    public static void castFromClient(String skillId) {
        CHANNEL.sendToServer(new CastSkillPacket(skillId));
    }

    public record SyncStatePacket(String schoolId, int tier, int openMode,
                                  boolean qimenUnlocked, int qimenPhase, int qimenRemainingTicks) {
        static void encode(SyncStatePacket packet, FriendlyByteBuf buf) {
            buf.writeUtf(packet.schoolId, 32);
            buf.writeVarInt(packet.tier);
            buf.writeVarInt(packet.openMode);
            buf.writeBoolean(packet.qimenUnlocked);
            buf.writeVarInt(packet.qimenPhase);
            buf.writeVarInt(packet.qimenRemainingTicks);
        }

        static SyncStatePacket decode(FriendlyByteBuf buf) {
            return new SyncStatePacket(buf.readUtf(32), buf.readVarInt(), buf.readVarInt(),
                    buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
        }

        static void handle(SyncStatePacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientDestinyData.applySync(packet.schoolId, packet.tier, packet.openMode,
                                packet.qimenUnlocked, packet.qimenPhase, packet.qimenRemainingTicks)));
            }
            context.setPacketHandled(true);
        }
    }

    public record RequestStatePacket(int openMode) {
        static void encode(RequestStatePacket packet, FriendlyByteBuf buf) {
            buf.writeVarInt(packet.openMode);
        }

        static RequestStatePacket decode(FriendlyByteBuf buf) {
            return new RequestStatePacket(buf.readVarInt());
        }

        static void handle(RequestStatePacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player != null) {
                    int mode = packet.openMode >= OPEN_NONE && packet.openMode <= OPEN_STATUS
                            ? packet.openMode : OPEN_NONE;
                    sync(player, mode);
                }
            });
            context.setPacketHandled(true);
        }
    }

    public record ChooseSchoolPacket(String schoolId) {
        static void encode(ChooseSchoolPacket packet, FriendlyByteBuf buf) {
            buf.writeUtf(packet.schoolId, 32);
        }

        static ChooseSchoolPacket decode(FriendlyByteBuf buf) {
            return new ChooseSchoolPacket(buf.readUtf(32));
        }

        static void handle(ChooseSchoolPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null) {
                    return;
                }
                if (DestinyData.School.byId(packet.schoolId).isEmpty()) {
                    sync(player, OPEN_AUTO);
                    return;
                }
                if (DestinyStateReader.read(player).chosen()) {
                    sync(player, OPEN_STATUS);
                    return;
                }
                if (!hasDestinyStone(player)) {
                    player.displayClientMessage(Component.literal("§c需要持有命石才能定命。"), false);
                    sync(player, OPEN_AUTO);
                    return;
                }

                // Reuse the pack's verified KubeJS logic for tier rolling,
                // stone consumption and feedback instead of duplicating it.
                player.getServer().getCommands().performPrefixedCommand(
                        player.createCommandSourceStack(),
                        "destiny choose " + packet.schoolId);

                DestinyData.State after = DestinyStateReader.read(player);
                sync(player, after.chosen() ? OPEN_RESULT : OPEN_AUTO);
            });
            context.setPacketHandled(true);
        }

        private static boolean hasDestinyStone(ServerPlayer player) {
            for (ItemStack stack : player.getInventory().items) {
                if (isDestinyStone(stack)) {
                    return true;
                }
            }
            for (ItemStack stack : player.getInventory().offhand) {
                if (isDestinyStone(stack)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isDestinyStone(ItemStack stack) {
            return !stack.isEmpty()
                    && "kubejs:destiny_stone".equals(stack.getItem().builtInRegistryHolder().key().location().toString());
        }
    }

    /** 技能轮盘释放：服务端白名单校验后以玩家身份执行对应指令。 */
    public record CastSkillPacket(String skillId) {
        static void encode(CastSkillPacket packet, FriendlyByteBuf buf) {
            buf.writeUtf(packet.skillId, 32);
        }

        static CastSkillPacket decode(FriendlyByteBuf buf) {
            return new CastSkillPacket(buf.readUtf(32));
        }

        static void handle(CastSkillPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null) {
                    return;
                }
                String command = switch (packet.skillId) {
                    case "qimen" -> "qimen toggle";
                    case "step", "metal", "wood", "water", "fire", "earth", "chaos" ->
                            "skill " + packet.skillId;
                    default -> null;
                };
                if (command != null) {
                    player.getServer().getCommands().performPrefixedCommand(
                            player.createCommandSourceStack(), command);
                    // Refresh HUD immediately instead of waiting for the periodic check.
                    sync(player, OPEN_NONE);
                }
            });
            context.setPacketHandled(true);
        }
    }
}
