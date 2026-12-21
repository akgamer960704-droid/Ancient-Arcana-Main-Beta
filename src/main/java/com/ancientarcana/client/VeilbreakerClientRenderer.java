package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Collection;

/**
 * Renders Veilbreaker's two signature world visuals:
 * 1. Subtle glowing outer circle border (R = 25 blocks) visible for the 30-second active duration.
 * 2. See-through-blocks (X-ray) glowing spectral outline around every revealed hidden block inside the zone.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class VeilbreakerClientRenderer {

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Collection<VeilbreakerClientState.ActiveZone> zones = VeilbreakerClientState.getActiveZones();
        if (zones.isEmpty()) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        float partialTick = event.getPartialTick();
        long gameTime = mc.level.getGameTime();

        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = ps.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        // 1. Subtle Glowing Outer Border Ring (depth-tested so it rests cleanly in the world)
        RenderSystem.enableDepthTest();
        for (VeilbreakerClientState.ActiveZone zone : zones) {
            float alpha = computeZoneFade(zone, gameTime, partialTick);
            if (alpha <= 0.01F) {
                continue;
            }
            float pulse = 0.85F + 0.15F * Mth.sin((gameTime + partialTick) * 0.14F);
            renderOuterBorderRing(mat, zone.x(), zone.y() + 0.08D, zone.z(), zone.radius(), alpha * pulse);
        }

        // 2. Through-Blocks X-Ray Glow for Revealed Concealed Blocks (depth-test disabled -> visible through walls!)
        boolean anyBlocks = false;
        for (VeilbreakerClientState.ActiveZone zone : zones) {
            if (!zone.glowingBlocks().isEmpty()) {
                anyBlocks = true;
                break;
            }
        }
        if (anyBlocks) {
            RenderSystem.disableDepthTest();
            for (VeilbreakerClientState.ActiveZone zone : zones) {
                if (zone.glowingBlocks().isEmpty()) {
                    continue;
                }
                float alpha = computeZoneFade(zone, gameTime, partialTick);
                if (alpha <= 0.01F) {
                    continue;
                }
                float pulse = 0.80F + 0.20F * Mth.sin((gameTime + partialTick) * 0.22F);
                for (BlockPos pos : zone.glowingBlocks()) {
                    renderXRayBlockGlow(mat, pos, alpha * pulse);
                }
            }
            RenderSystem.enableDepthTest();
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        ps.popPose();
    }

    private static float computeZoneFade(VeilbreakerClientState.ActiveZone zone, long gameTime, float partialTick) {
        float elapsed = (gameTime - zone.startClientTick()) + partialTick;
        float remaining = (zone.expiresAtGameTime() - 4L - gameTime) - partialTick;
        float fadeIn = Mth.clamp(elapsed / 10.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp(remaining / 30.0F, 0.0F, 1.0F);
        return fadeIn * fadeOut;
    }

    /** Draws a sleek, subtle pale-gold & cyan glowing vertical ribbon right along the R = 25 outer border. */
    private static void renderOuterBorderRing(Matrix4f mat, double cx, double cy, double cz, float radius, float alpha) {
        int segs = 96;
        float bandHeight = 0.68F;
        float innerRibbonW = 0.28F;

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        // Soft vertical glowing outer wall ribbon (bright gold-cyan at base, fading softly to 0 at top)
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float aBot = 0.55F * alpha;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.PI * 2.0D;
            double a1 = ((i + 1) / (double) segs) * Math.PI * 2.0D;
            float x0 = (float) (cx + Math.cos(a0) * radius);
            float z0 = (float) (cz + Math.sin(a0) * radius);
            float x1 = (float) (cx + Math.cos(a1) * radius);
            float z1 = (float) (cz + Math.sin(a1) * radius);
            float y0 = (float) cy;
            float y1 = (float) (cy + bandHeight);

            buf.vertex(mat, x0, y0, z0).color(0.96F, 0.84F, 0.44F, aBot).endVertex();
            buf.vertex(mat, x1, y0, z1).color(0.96F, 0.84F, 0.44F, aBot).endVertex();
            buf.vertex(mat, x1, y1, z1).color(0.42F, 0.94F, 1.00F, 0.0F).endVertex();
            buf.vertex(mat, x0, y1, z0).color(0.42F, 0.94F, 1.00F, 0.0F).endVertex();

            // Subtle flat ground-edge halo band hugging the inside of the outer circle
            float ix0 = (float) (cx + Math.cos(a0) * (radius - innerRibbonW));
            float iz0 = (float) (cz + Math.sin(a0) * (radius - innerRibbonW));
            float ix1 = (float) (cx + Math.cos(a1) * (radius - innerRibbonW));
            float iz1 = (float) (cz + Math.sin(a1) * (radius - innerRibbonW));
            buf.vertex(mat, x0, y0 + 0.02F, z0).color(0.62F, 0.96F, 1.00F, 0.52F * alpha).endVertex();
            buf.vertex(mat, x1, y0 + 0.02F, z1).color(0.62F, 0.96F, 1.00F, 0.52F * alpha).endVertex();
            buf.vertex(mat, ix1, y0 + 0.02F, iz1).color(0.42F, 0.88F, 1.00F, 0.0F).endVertex();
            buf.vertex(mat, ix0, y0 + 0.02F, iz0).color(0.42F, 0.88F, 1.00F, 0.0F).endVertex();
        }
        tess.end();

        // Crisp luminous outer border ring line
        buf.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        float aLine = 0.85F * alpha;
        float yLine = (float) (cy + 0.05D);
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.PI * 2.0D;
            double a1 = ((i + 1) / (double) segs) * Math.PI * 2.0D;
            float x0 = (float) (cx + Math.cos(a0) * radius);
            float z0 = (float) (cz + Math.sin(a0) * radius);
            float x1 = (float) (cx + Math.cos(a1) * radius);
            float z1 = (float) (cz + Math.sin(a1) * radius);
            buf.vertex(mat, x0, yLine, z0).color(1.0F, 0.95F, 0.72F, aLine).endVertex();
            buf.vertex(mat, x1, yLine, z1).color(1.0F, 0.95F, 0.72F, aLine).endVertex();
        }
        tess.end();
    }

    /** Renders a bright spectral X-ray box outline & subtle translucent shell visible right through blocks. */
    private static void renderXRayBlockGlow(Matrix4f mat, BlockPos pos, float alpha) {
        float x0 = pos.getX() - 0.015F;
        float y0 = pos.getY() - 0.015F;
        float z0 = pos.getZ() - 0.015F;
        float x1 = pos.getX() + 1.015F;
        float y1 = pos.getY() + 1.015F;
        float z1 = pos.getZ() + 1.015F;

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        // Soft glowing translucent shell visible through terrain
        float fillA = 0.24F * alpha;
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // Bottom
        buf.vertex(mat, x0, y0, z0).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x1, y0, z0).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x1, y0, z1).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x0, y0, z1).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        // Top
        buf.vertex(mat, x0, y1, z0).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x0, y1, z1).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x1, y1, z1).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x1, y1, z0).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        // North
        buf.vertex(mat, x0, y0, z0).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x0, y1, z0).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x1, y1, z0).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x1, y0, z0).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        // South
        buf.vertex(mat, x0, y0, z1).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x1, y0, z1).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x1, y1, z1).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x0, y1, z1).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        // West
        buf.vertex(mat, x0, y0, z0).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x0, y0, z1).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x0, y1, z1).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x0, y1, z0).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        // East
        buf.vertex(mat, x1, y0, z0).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        buf.vertex(mat, x1, y1, z0).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x1, y1, z1).color(1.0F, 0.90F, 0.50F, fillA).endVertex();
        buf.vertex(mat, x1, y0, z1).color(0.45F, 0.94F, 1.0F, fillA).endVertex();
        tess.end();

        // Crisp 12-edge bright glowing outline
        float lineA = 0.95F * alpha;
        buf.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        // Bottom square
        edge(buf, mat, x0, y0, z0, x1, y0, z0, lineA);
        edge(buf, mat, x1, y0, z0, x1, y0, z1, lineA);
        edge(buf, mat, x1, y0, z1, x0, y0, z1, lineA);
        edge(buf, mat, x0, y0, z1, x0, y0, z0, lineA);
        // Top square
        edge(buf, mat, x0, y1, z0, x1, y1, z0, lineA);
        edge(buf, mat, x1, y1, z0, x1, y1, z1, lineA);
        edge(buf, mat, x1, y1, z1, x0, y1, z1, lineA);
        edge(buf, mat, x0, y1, z1, x0, y1, z0, lineA);
        // 4 vertical edges
        edge(buf, mat, x0, y0, z0, x0, y1, z0, lineA);
        edge(buf, mat, x1, y0, z0, x1, y1, z0, lineA);
        edge(buf, mat, x1, y0, z1, x1, y1, z1, lineA);
        edge(buf, mat, x0, y0, z1, x0, y1, z1, lineA);
        tess.end();
    }

    private static void edge(BufferBuilder buf, Matrix4f mat, float ax, float ay, float az, float bx, float by, float bz, float a) {
        buf.vertex(mat, ax, ay, az).color(0.76F, 0.98F, 1.0F, a).endVertex();
        buf.vertex(mat, bx, by, bz).color(1.0F, 0.94F, 0.66F, a).endVertex();
    }
}
