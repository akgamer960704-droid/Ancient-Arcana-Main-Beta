package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.world.AnotherWorldDimensions;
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

/**
 * Renders the Sovereign Contract Starry Void Trial skybox:
 * pure pitch-black cosmic void surrounded on all sides by animated twinkling stars (zero galaxies or planets).
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class StarryVoidSkyRenderer {
    private static final int STAR_COUNT = 900;
    private static final float[] NX = new float[STAR_COUNT];
    private static final float[] NY = new float[STAR_COUNT];
    private static final float[] NZ = new float[STAR_COUNT];
    private static final float[] SIZE = new float[STAR_COUNT];
    private static final float[] PHASE = new float[STAR_COUNT];
    private static final float[] CR = new float[STAR_COUNT];
    private static final float[] CG = new float[STAR_COUNT];
    private static final float[] CB = new float[STAR_COUNT];

    static {
        RandomSource rng = RandomSource.create(7712093L);
        for (int i = 0; i < STAR_COUNT; i++) {
            float u = rng.nextFloat() * 2.0F - 1.0F; // full sphere (-1..+1) so floor & sky alike gleam with void stars
            float theta = rng.nextFloat() * (float) (Math.PI * 2.0D);
            float rad = Mth.sqrt(Math.max(0.0F, 1.0F - u * u));
            NX[i] = rad * Mth.cos(theta);
            NY[i] = u;
            NZ[i] = rad * Mth.sin(theta);
            SIZE[i] = 0.24F + rng.nextFloat() * 0.42F;
            PHASE[i] = rng.nextFloat() * 6.283F;
            int tint = i % 12;
            if (tint == 0) {
                CR[i] = 0.84F; CG[i] = 0.72F; CB[i] = 1.00F; // subtle violet starlight
            } else if (tint == 1) {
                CR[i] = 1.00F; CG[i] = 0.93F; CB[i] = 0.74F; // warm gold star
            } else if (tint == 2) {
                CR[i] = 0.76F; CG[i] = 0.92F; CB[i] = 1.00F; // crisp pale cyan star
            } else {
                CR[i] = 0.98F; CG[i] = 0.98F; CB[i] = 1.00F; // pure white star
            }
        }
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().equals(AnotherWorldDimensions.STARRY_VOID_LEVEL)) {
            return;
        }

        PoseStack ps = event.getPoseStack();
        float time = (mc.level.getGameTime() + event.getPartialTick()) * 0.085F;

        ps.pushPose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        Matrix4f m = ps.last().pose();

        // 1. Pitch-black cosmic void shell surrounding the camera
        float rSky = 140.0F;
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // 6 faces of enclosing black void cube
        emitQuad(buf, m, -rSky, -rSky, -rSky,  rSky, -rSky, -rSky,  rSky,  rSky, -rSky, -rSky,  rSky, -rSky, 0.015F, 0.010F, 0.030F, 1.0F);
        emitQuad(buf, m, -rSky, -rSky,  rSky, -rSky,  rSky,  rSky,  rSky,  rSky,  rSky,  rSky, -rSky,  rSky, 0.015F, 0.010F, 0.030F, 1.0F);
        emitQuad(buf, m, -rSky, -rSky, -rSky, -rSky,  rSky, -rSky, -rSky,  rSky,  rSky, -rSky, -rSky,  rSky, 0.015F, 0.010F, 0.030F, 1.0F);
        emitQuad(buf, m,  rSky, -rSky, -rSky,  rSky, -rSky,  rSky,  rSky,  rSky,  rSky,  rSky,  rSky, -rSky, 0.015F, 0.010F, 0.030F, 1.0F);
        emitQuad(buf, m, -rSky,  rSky, -rSky,  rSky,  rSky, -rSky,  rSky,  rSky,  rSky, -rSky,  rSky,  rSky, 0.015F, 0.010F, 0.030F, 1.0F);
        emitQuad(buf, m, -rSky, -rSky, -rSky, -rSky, -rSky,  rSky,  rSky, -rSky,  rSky,  rSky, -rSky, -rSky, 0.010F, 0.008F, 0.022F, 1.0F);
        tess.end();

        // 2. 900 Animated Twinkling Stars (zero galaxies or planets)
        float rStar = 110.0F;
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STAR_COUNT; i++) {
            float sx = NX[i] * rStar;
            float sy = NY[i] * rStar;
            float sz = NZ[i] * rStar;

            Vec3 nrm = new Vec3(NX[i], NY[i], NZ[i]);
            Vec3 ref = Math.abs(NY[i]) > 0.92F ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = nrm.cross(ref).normalize();
            Vec3 up = right.cross(nrm).normalize();

            float twinkle = 0.42F + 0.58F * (0.5F + 0.5F * Mth.sin(time + PHASE[i]));
            float s = SIZE[i] * (0.85F + 0.30F * twinkle);
            float rx = (float) right.x * s, ry = (float) right.y * s, rz = (float) right.z * s;
            float ux = (float) up.x * s, uy = (float) up.y * s, uz = (float) up.z * s;

            emitQuad(buf, m,
                    sx - rx - ux, sy - ry - uy, sz - rz - uz,
                    sx + rx - ux, sy + ry - uy, sz + rz - uz,
                    sx + rx + ux, sy + ry + uy, sz + rz + uz,
                    sx - rx + ux, sy - ry + uy, sz - rz + uz,
                    CR[i], CG[i], CB[i], twinkle);
        }
        tess.end();

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        ps.popPose();
    }

    private static void emitQuad(
            BufferBuilder buf, Matrix4f m,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float b, float a) {
        buf.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        buf.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        buf.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        buf.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
    }
}
