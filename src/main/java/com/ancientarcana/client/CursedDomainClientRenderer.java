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
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Collection;

/**
 * Renders the Cursed Wizard's Domain Expansion Dome:
 * - Solid pitch-black curved cosmic dome shell enclosing the flat unbreakable ground.
 * - Inside the dome: hundreds of crisp twinkling stars (white, pale gold, soft violet) across
 *   the curved black sky + subtle cosmic horizon border ring.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class CursedDomainClientRenderer {
    private static final int STAR_COUNT = 460;
    private static final float[] STAR_NX = new float[STAR_COUNT];
    private static final float[] STAR_NY = new float[STAR_COUNT];
    private static final float[] STAR_NZ = new float[STAR_COUNT];
    private static final float[] STAR_SIZE = new float[STAR_COUNT];
    private static final float[] STAR_PHASE = new float[STAR_COUNT];
    private static final float[] STAR_R = new float[STAR_COUNT];
    private static final float[] STAR_G = new float[STAR_COUNT];
    private static final float[] STAR_B = new float[STAR_COUNT];

    static {
        RandomSource rng = RandomSource.create(9021077L);
        for (int i = 0; i < STAR_COUNT; i++) {
            float u = rng.nextFloat();
            float theta = u * (float) (Math.PI * 2.0D);
            // Distribute evenly across the upper hemisphere (sinPhi from 0.03 to 0.995)
            float sinPhi = 0.03F + rng.nextFloat() * 0.965F;
            float cosPhi = Mth.sqrt(Math.max(0.0F, 1.0F - sinPhi * sinPhi));

            STAR_NX[i] = cosPhi * Mth.cos(theta);
            STAR_NY[i] = sinPhi;
            STAR_NZ[i] = cosPhi * Mth.sin(theta);
            STAR_SIZE[i] = 0.075F + rng.nextFloat() * 0.135F;
            STAR_PHASE[i] = rng.nextFloat() * 6.283F;

            int tint = i % 10;
            if (tint < 6) {
                // Crisp starlight white-blue
                STAR_R[i] = 0.92F; STAR_G[i] = 0.95F; STAR_B[i] = 1.00F;
            } else if (tint < 8) {
                // Pale celestial gold
                STAR_R[i] = 1.00F; STAR_G[i] = 0.92F; STAR_B[i] = 0.72F;
            } else {
                // Soft cursed violet-indigo star
                STAR_R[i] = 0.84F; STAR_G[i] = 0.68F; STAR_B[i] = 1.00F;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Collection<CursedDomainClientState.ActiveDomain> domains = CursedDomainClientState.getActiveDomains();
        if (domains.isEmpty()) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        float timeSec = (mc.level.getGameTime() + event.getPartialTick()) * 0.05F;

        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = ps.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        for (CursedDomainClientState.ActiveDomain d : domains) {
            float expandT = Mth.clamp((System.currentTimeMillis() - d.openedAtMs()) / 650.0F, 0.05F, 1.0F);
            float eased = 1.0F - (float) Math.pow(1.0F - expandT, 3.0D);
            float r = (d.radius() - 0.15F) * eased;

            // 1. Solid Pitch-Black Curved Dome Shell (opaque depth-writing so outside sun/clouds never bleed in!)
            RenderSystem.depthMask(true);
            renderPitchBlackDome(mat, d.cx(), d.cy() - 0.15D, d.cz(), r);

            // 2. Twinkling Starfield across the inside of the black dome!
            RenderSystem.depthMask(false);
            renderInteriorStars(mat, d.cx(), d.cy() - 0.10D, d.cz(), r - 0.25F, timeSec, eased);
            renderHorizonRing(mat, d.cx(), d.cy() + 0.04D, d.cz(), r - 0.18F, eased);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        ps.popPose();
    }

    private static void renderPitchBlackDome(Matrix4f mat, double cx, double cy, double cz, float radius) {
        int stacks = 18;
        int slices = 40;
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < stacks; i++) {
            double phi0 = ((double) i / stacks) * (Math.PI * 0.5D);
            double phi1 = ((double) (i + 1) / stacks) * (Math.PI * 0.5D);
            float y0 = (float) (cy + Math.sin(phi0) * radius);
            float y1 = (float) (cy + Math.sin(phi1) * radius);
            float r0 = (float) (Math.cos(phi0) * radius);
            float r1 = (float) (Math.cos(phi1) * radius);

            // Subtle deep obsidian-midnight tint right at the horizon fading to pure void black overhead
            float t0 = (float) i / stacks;
            float t1 = (float) (i + 1) / stacks;
            float cr0 = 0.020F * (1.0F - t0);
            float cg0 = 0.012F * (1.0F - t0);
            float cb0 = 0.042F * (1.0F - t0);
            float cr1 = 0.020F * (1.0F - t1);
            float cg1 = 0.012F * (1.0F - t1);
            float cb1 = 0.042F * (1.0F - t1);

            for (int j = 0; j < slices; j++) {
                double th0 = ((double) j / slices) * Math.PI * 2.0D;
                double th1 = ((double) (j + 1) / slices) * Math.PI * 2.0D;
                float c0 = (float) Math.cos(th0);
                float s0 = (float) Math.sin(th0);
                float c1 = (float) Math.cos(th1);
                float s1 = (float) Math.sin(th1);

                buf.vertex(mat, (float) (cx + c0 * r0), y0, (float) (cz + s0 * r0)).color(cr0, cg0, cb0, 1.0F).endVertex();
                buf.vertex(mat, (float) (cx + c1 * r0), y0, (float) (cz + s1 * r0)).color(cr0, cg0, cb0, 1.0F).endVertex();
                buf.vertex(mat, (float) (cx + c1 * r1), y1, (float) (cz + s1 * r1)).color(cr1, cg1, cb1, 1.0F).endVertex();
                buf.vertex(mat, (float) (cx + c0 * r1), y1, (float) (cz + s0 * r1)).color(cr1, cg1, cb1, 1.0F).endVertex();
            }
        }
        tess.end();
    }

    private static void renderInteriorStars(Matrix4f mat, double cx, double cy, double cz, float radius, float timeSec, float fade) {
        if (radius < 2.0F) {
            return;
        }
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < STAR_COUNT; i++) {
            float nx = STAR_NX[i];
            float ny = STAR_NY[i];
            float nz = STAR_NZ[i];

            float sx = (float) (cx + nx * radius);
            float sy = (float) (cy + ny * radius);
            float sz = (float) (cz + nz * radius);

            // Build two tangent vectors perpendicular to sphere normal so every star faces the center cleanly!
            float ux, uy, uz;
            if (Math.abs(ny) < 0.92F) {
                ux = -nz; uy = 0.0F; uz = nx;
            } else {
                ux = 1.0F; uy = 0.0F; uz = 0.0F;
            }
            float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= uLen; uy /= uLen; uz /= uLen;

            float vx = ny * uz - nz * uy;
            float vy = nz * ux - nx * uz;
            float vz = nx * uy - ny * ux;

            float twinkle = 0.58F + 0.42F * Mth.sin(timeSec * 2.4F + STAR_PHASE[i]);
            float half = STAR_SIZE[i] * (0.85F + 0.25F * twinkle);
            float alpha = twinkle * fade;
            float r = STAR_R[i];
            float g = STAR_G[i];
            float b = STAR_B[i];

            // Crisp diamond star quad
            buf.vertex(mat, sx + ux * half, sy + uy * half, sz + uz * half).color(r, g, b, alpha).endVertex();
            buf.vertex(mat, sx + vx * half, sy + vy * half, sz + vz * half).color(r, g, b, alpha).endVertex();
            buf.vertex(mat, sx - ux * half, sy - uy * half, sz - uz * half).color(r, g, b, alpha).endVertex();
            buf.vertex(mat, sx - vx * half, sy - vy * half, sz - vz * half).color(r, g, b, alpha).endVertex();
        }
        tess.end();
    }

    private static void renderHorizonRing(Matrix4f mat, double cx, double cy, double cz, float radius, float fade) {
        int segs = 72;
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float y0 = (float) cy;
        float y1 = (float) (cy + 0.65D);
        float aBot = 0.34F * fade;
        for (int i = 0; i < segs; i++) {
            double a0 = ((double) i / segs) * Math.PI * 2.0D;
            double a1 = ((double) (i + 1) / segs) * Math.PI * 2.0D;
            float x0 = (float) (cx + Math.cos(a0) * radius);
            float z0 = (float) (cz + Math.sin(a0) * radius);
            float x1 = (float) (cx + Math.cos(a1) * radius);
            float z1 = (float) (cz + Math.sin(a1) * radius);
            buf.vertex(mat, x0, y0, z0).color(0.46F, 0.18F, 0.68F, aBot).endVertex();
            buf.vertex(mat, x1, y0, z1).color(0.46F, 0.18F, 0.68F, aBot).endVertex();
            buf.vertex(mat, x1, y1, z1).color(0.18F, 0.06F, 0.30F, 0.0F).endVertex();
            buf.vertex(mat, x0, y1, z0).color(0.18F, 0.06F, 0.30F, 0.0F).endVertex();
        }
        tess.end();
    }
}
