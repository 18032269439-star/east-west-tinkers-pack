package com.destinyui.client;

import com.destinyui.DestinyUiMod;
import com.destinyui.QimenState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * 风后奇门八卦地盘渲染（1.3.0，用户拍板②贴图地盘）。
 *
 * 双层 512 贴图贴地旋转：外环古金八卦爻纹顺时针 12°/s，中环半透
 * 逆时针 20°/s；半径 6.5 格、内圈空 2.2 格避脚底法阵（贴图中心掏空）。
 * 展开 0.55s 缩放 0.15→1（easeOutBack）+淡入，维持呼吸透明度，
 * 收起 0.45s 淡出。状态走现有 HUD 同步通道（ClientDestinyData）。
 * 同步数据只含自己，故只渲染自己的地盘；其他玩家展开时本地不渲染。
 */
@Mod.EventBusSubscriber(modid = DestinyUiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class QimenDiscRenderer {
    private static final ResourceLocation OUTER =
            new ResourceLocation("destinyui", "textures/gui/qimen_disc_outer.png");
    private static final ResourceLocation INNER =
            new ResourceLocation("destinyui", "textures/gui/qimen_disc_inner.png");
    private static final float RADIUS = 6.5F;
    private static final long OPEN_MS = 550L;
    private static final long CLOSE_MS = 450L;

    private static int lastPhase = QimenState.PHASE_LOCKED;
    private static long phaseSinceMillis = System.currentTimeMillis();
    private static Vec3 lastPos = Vec3.ZERO;

    private QimenDiscRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }

        int phase = ClientDestinyData.qimenPhase();
        long now = System.currentTimeMillis();
        if (phase != lastPhase) {
            lastPhase = phase;
            phaseSinceMillis = now;
        }
        boolean active = phase == QimenState.PHASE_ACTIVE;
        long sinceChange = now - phaseSinceMillis;
        if (!active && sinceChange > CLOSE_MS) {
            return;
        }

        float partial = event.getPartialTick();
        Vec3 pos = player.getPosition(partial);
        if (active) {
            lastPos = pos;
        } else {
            pos = lastPos;
        }

        float scale;
        float alpha;
        if (active) {
            float t = Mth.clamp(sinceChange / (float) OPEN_MS, 0.0F, 1.0F);
            scale = 0.15F + 0.85F * easeOutBack(t);
            float breath = 0.88F + 0.12F * (float) Math.sin(now / 900.0);
            alpha = t * breath;
        } else {
            float t = Mth.clamp(sinceChange / (float) CLOSE_MS, 0.0F, 1.0F);
            scale = 1.0F - 0.25F * t;
            alpha = 1.0F - t;
        }
        if (alpha <= 0.01F) {
            return;
        }

        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(pos.x - camera.x, pos.y - camera.y + 0.04, pos.z - camera.z);
        float diameter = RADIUS * 2.0F * scale;
        pose.scale(diameter, 1.0F, diameter);

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        double seconds = now / 1000.0;
        // 外环顺时针（俯视）12°/s：绕 Y 轴负向；中环逆时针 20°/s
        drawLayer(pose, buffers, OUTER, (float) (-seconds * 12.0), alpha);
        drawLayer(pose, buffers, INNER, (float) (seconds * 20.0), alpha * 0.9F);
        buffers.endBatch(RenderType.entityTranslucent(OUTER));
        buffers.endBatch(RenderType.entityTranslucent(INNER));
        pose.popPose();
    }

    private static void drawLayer(PoseStack pose, MultiBufferSource buffers,
                                  ResourceLocation texture, float yawDegrees, float alpha) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yawDegrees));
        Matrix4f matrix = pose.last().pose();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(texture));
        int a = (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);
        // 贴地四边形（-0.5..0.5，UV 全图），法线朝上、全亮
        vertex(consumer, matrix, -0.5F, -0.5F, 0.0F, 0.0F, a);
        vertex(consumer, matrix, -0.5F, 0.5F, 0.0F, 1.0F, a);
        vertex(consumer, matrix, 0.5F, 0.5F, 1.0F, 1.0F, a);
        vertex(consumer, matrix, 0.5F, -0.5F, 1.0F, 0.0F, a);
        pose.popPose();
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix,
                               float x, float z, float u, float v, int alpha) {
        consumer.vertex(matrix, x, 0.0F, z)
                .color(255, 255, 255, alpha)
                .uv(u, v)
                .overlayCoords(0, 10)
                .uv2(0xF0, 0xF0)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float u = t - 1.0F;
        return 1.0F + c3 * u * u * u + c1 * u * u;
    }
}
