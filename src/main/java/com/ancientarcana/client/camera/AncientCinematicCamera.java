package com.ancientarcana.client.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Native opt-in cinematic camera controller (automatic F1 HUD hide + clean restore).
 * - Disintegration (sceneScale <= 1.25): smooth ground-to-mid orbit returning behind the caster.
 * - Divine Judgement (sceneScale > 1.25): sweeps up to an elevated ANGLED top-crown view (~36° downward)
 *   so the player watches all 12 Minecraft enchanting-alphabet circles igniting around the top border
 *   while keeping the full chains, halos, and Sanctuary visible, then glides to a grand wide hero angle
 *   for the 3-phase impact (gold beam -> chains break & fall -> top circles fall).
 */
public class AncientCinematicCamera {
    private static boolean active = false;
    private static int targetEntityId = -1;
    private static int totalTicks = 640;
    private static int elapsedTicks = 0;
    private static boolean impactPhase = false;
    private static int impactTicks = 0;
    private static int maxImpactTicks = 64;
    private static float sceneScale = 1.0F;
    private static boolean savedHideGui = false;
    private static boolean savedHudStateValid = false;

    private static Vec3 cachedTargetBase = null;
    private static Vec3 smoothedCamPos = null;
    private static Vec3 smoothedLookAt = null;
    private static long lastFrameNanos = 0L;

    public static void start(int targetId, int durationTicks) {
        start(targetId, durationTicks, 1.0F, 64);
    }

    public static void start(int targetId, int durationTicks, float scale, int impactDurationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (!savedHudStateValid) {
            savedHideGui = mc.options.hideGui;
            savedHudStateValid = true;
        }
        mc.options.hideGui = true;
        active = true;
        targetEntityId = targetId;
        totalTicks = Math.max(20, durationTicks);
        elapsedTicks = 0;
        impactPhase = false;
        impactTicks = 0;
        sceneScale = Math.max(1.0F, scale);
        maxImpactTicks = Math.max(40, impactDurationTicks);
        cachedTargetBase = null;
        smoothedCamPos = null;
        smoothedLookAt = null;
        lastFrameNanos = System.nanoTime();
    }

    public static void triggerImpact() {
        if (!active) {
            return;
        }
        impactPhase = true;
        impactTicks = 0;
    }

    public static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (savedHudStateValid) {
            mc.options.hideGui = savedHideGui;
            savedHudStateValid = false;
        }
        active = false;
        targetEntityId = -1;
        elapsedTicks = 0;
        impactPhase = false;
        impactTicks = 0;
        sceneScale = 1.0F;
        maxImpactTicks = 64;
        cachedTargetBase = null;
        smoothedCamPos = null;
        smoothedLookAt = null;
    }

    public static boolean isActive() {
        return active;
    }

    public static void tick() {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            stop();
            return;
        }
        if (impactPhase) {
            impactTicks++;
            if (impactTicks >= maxImpactTicks) {
                stop();
            }
        } else {
            elapsedTicks++;
            if (elapsedTicks > totalTicks + 80) {
                stop();
            }
        }
    }

    private static double smootherstep(double edge0, double edge1, double x) {
        double t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0D, 1.0D);
        return t * t * t * (t * (t * 6.0D - 15.0D) + 10.0D);
    }

    public record CameraTransform(Vec3 position, float yRot, float xRot) {}

    public static CameraTransform computeTransform(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Entity player = mc.player;
        if (player == null || mc.level == null) {
            return null;
        }

        Vec3 casterFeet = player.getPosition(partialTick);
        Entity target = targetEntityId >= 0 ? mc.level.getEntity(targetEntityId) : null;
        if (target != null && !target.isRemoved()) {
            cachedTargetBase = target.getPosition(partialTick);
        }
        Vec3 targetBase = cachedTargetBase != null
                ? cachedTargetBase
                : casterFeet.add(player.getViewVector(partialTick).multiply(1.0D, 0.0D, 1.0D).normalize().scale(8.0D * sceneScale));

        double dx = targetBase.x - casterFeet.x;
        double dz = targetBase.z - casterFeet.z;
        double horizDist = Math.hypot(dx, dz);
        Vec3 fwd;
        if (horizDist > 0.05D) {
            fwd = new Vec3(dx / horizDist, 0.0D, dz / horizDist);
        } else {
            Vec3 lookFlat = player.getViewVector(partialTick).multiply(1.0D, 0.0D, 1.0D);
            fwd = lookFlat.lengthSqr() > 1.0E-4D ? lookFlat.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
            horizDist = 8.0D * sceneScale;
        }
        Vec3 behind = fwd.scale(-1.0D);
        Vec3 right = new Vec3(-fwd.z, 0.0D, fwd.x);
        double baseAngle = Math.atan2(behind.z, behind.x);

        boolean isDivineSanctuary = sceneScale > 1.25F;
        double s = sceneScale;
        Vec3 desiredPos;
        Vec3 desiredLook;
        Vec3 shakeOffset = Vec3.ZERO;

        if (isDivineSanctuary) {
            // Actual world-space height of Divine Judgement's top crown (~21.5 blocks at base scale 1.0, scaled by circleScale)
            double entityScale = Math.max(1.0D, s / 1.85D);
            double crownHeight = 21.5D * entityScale;
            double circleRadius = 8.0D * entityScale;

            // Grand wide behind-caster hero frame showing caster + base seal + full chains + top crown & alphabet ring!
            double heroBack = Math.max(10.0D, 12.0D * entityScale);
            Vec3 heroPos = casterFeet
                    .add(behind.scale(heroBack))
                    .add(right.scale(3.0D * entityScale))
                    .add(0.0D, 7.5D * entityScale, 0.0D);
            Vec3 heroLook = targetBase.add(0.0D, crownHeight * 0.56D, 0.0D);

            if (impactPhase) {
                double it = Mth.clamp((impactTicks + partialTick) / (double) Math.max(1, maxImpactTicks - 2), 0.0D, 1.0D);
                double pull = (1.5D + smootherstep(0.0D, 1.0D, it) * 5.5D) * entityScale;
                desiredPos = heroPos
                        .add(behind.scale(pull))
                        .add(0.0D, smootherstep(0.0D, 1.0D, it) * (3.5D * entityScale), 0.0D);
                desiredLook = heroLook.add(0.0D, -smootherstep(0.0D, 1.0D, it) * (2.5D * entityScale), 0.0D);

                double shakeFade = Math.max(0.0D, 1.0D - ((impactTicks + partialTick) / 16.0D));
                if (shakeFade > 0.0D) {
                    double phase = (impactTicks + partialTick) * 3.6D;
                    double amp = 0.32D * shakeFade * shakeFade;
                    shakeOffset = right.scale(Math.sin(phase) * amp)
                            .add(0.0D, Math.cos(phase * 1.35D) * amp * 0.75D, 0.0D);
                }
            } else {
                double p = Mth.clamp((elapsedTicks + partialTick) / (double) totalTicks, 0.0D, 1.0D);

                // Smooth entry from behind the caster (already 10 blocks outside the circle)
                Vec3 startPos = casterFeet.add(behind.scale(6.0D)).add(right.scale(2.0D)).add(0.0D, 4.0D, 0.0D);
                Vec3 startLook = targetBase.add(0.0D, crownHeight * 0.45D, 0.0D);

                // Elevated ANGLED Top-Crown Orbit (~36° downward angle — NOT directly top-down!)
                // Clearly showcases all 12 Minecraft enchanting-alphabet circles forming around the top border
                // while keeping the entire chained Sanctuary & base circle visible underneath!
                double orbitT = smootherstep(0.06D, 0.84D, p);
                double ang = baseAngle - 0.30D + orbitT * (Math.PI * 2.0D + 0.30D);
                double topOrbitRadius = circleRadius + 16.5D * entityScale + 2.5D * Math.sin(orbitT * Math.PI);
                double topOrbitY = crownHeight + 11.5D * entityScale + 2.0D * Math.sin(orbitT * Math.PI);

                Vec3 highAnglePos = targetBase.add(
                        Math.cos(ang) * topOrbitRadius,
                        topOrbitY,
                        Math.sin(ang) * topOrbitRadius
                );
                // Aim slightly below the top crown so BOTH the alphabet circles on top AND the chains/base below fill the frame!
                Vec3 highAngleLook = targetBase.add(0.0D, crownHeight * 0.68D, 0.0D);

                // Smooth end-of-chant glide into grand wide hero framing before detonation
                double endDrift = smootherstep(0.84D, 1.0D, p) * 1.5D * entityScale;
                Vec3 endPos = heroPos.add(behind.scale(endDrift));
                Vec3 endLook = heroLook;

                double wStart = 1.0D - smootherstep(0.0D, 0.16D, p);
                double wEnd = smootherstep(0.72D, 0.90D, p);
                double wOrbit = Math.max(0.0D, 1.0D - wStart - wEnd);
                double wSum = Math.max(1.0E-5D, wStart + wOrbit + wEnd);

                desiredPos = startPos.scale(wStart / wSum)
                        .add(highAnglePos.scale(wOrbit / wSum))
                        .add(endPos.scale(wEnd / wSum));
                desiredLook = startLook.scale(wStart / wSum)
                        .add(highAngleLook.scale(wOrbit / wSum))
                        .add(endLook.scale(wEnd / wSum));
            }
        } else {
            // Standard Disintegration 5x5 choreography
            double backDist = Mth.clamp(18.0D - horizDist, 7.0D, 12.5D);
            Vec3 heroPos = casterFeet
                    .add(behind.scale(backDist))
                    .add(right.scale(1.45D))
                    .add(0.0D, 2.45D, 0.0D);
            Vec3 heroLook = targetBase.add(0.0D, 5.4D, 0.0D);

            if (impactPhase) {
                double it = Mth.clamp((impactTicks + partialTick) / (double) Math.max(1, maxImpactTicks - 2), 0.0D, 1.0D);
                double pull = 0.6D + smootherstep(0.0D, 1.0D, it) * 2.2D;
                desiredPos = heroPos
                        .add(behind.scale(pull))
                        .add(0.0D, smootherstep(0.0D, 1.0D, it) * 0.65D, 0.0D);
                desiredLook = heroLook.add(0.0D, -smootherstep(0.0D, 1.0D, it) * 0.9D, 0.0D);

                double shakeFade = Math.max(0.0D, 1.0D - ((impactTicks + partialTick) / 11.0D));
                if (shakeFade > 0.0D) {
                    double phase = (impactTicks + partialTick) * 3.6D;
                    double amp = 0.24D * shakeFade * shakeFade;
                    shakeOffset = right.scale(Math.sin(phase) * amp)
                            .add(0.0D, Math.cos(phase * 1.35D) * amp * 0.75D, 0.0D);
                }
            } else {
                double p = Mth.clamp((elapsedTicks + partialTick) / (double) totalTicks, 0.0D, 1.0D);
                double orbitT = smootherstep(0.0D, 0.86D, p);
                double ang = baseAngle - 0.35D + orbitT * (Math.PI * 2.0D + 0.35D);
                double orbitRadius = 6.8D + 2.4D * Math.sin(orbitT * Math.PI);
                double orbitHeight = 2.4D + 5.6D * Math.sin(orbitT * Math.PI);

                Vec3 orbitPos = targetBase.add(Math.cos(ang) * orbitRadius, orbitHeight, Math.sin(ang) * orbitRadius);
                Vec3 orbitLook = targetBase.add(0.0D, 2.2D + 3.4D * Math.sin(orbitT * Math.PI), 0.0D);

                Vec3 startPos = casterFeet.add(behind.scale(3.6D)).add(right.scale(1.4D)).add(0.0D, 2.0D, 0.0D);
                Vec3 startLook = casterFeet.add(0.0D, 1.5D, 0.0D).lerp(targetBase.add(0.0D, 1.4D, 0.0D), 0.65D);

                double endDrift = smootherstep(0.84D, 1.0D, p) * 0.6D;
                Vec3 endPos = heroPos.add(behind.scale(endDrift));
                Vec3 endLook = heroLook;

                double wStart = 1.0D - smootherstep(0.0D, 0.24D, p);
                double wEnd = smootherstep(0.66D, 0.88D, p);
                double wOrbit = Math.max(0.0D, 1.0D - wStart - wEnd);
                double wSum = Math.max(1.0E-5D, wStart + wOrbit + wEnd);

                desiredPos = startPos.scale(wStart / wSum)
                        .add(orbitPos.scale(wOrbit / wSum))
                        .add(endPos.scale(wEnd / wSum));
                desiredLook = startLook.scale(wStart / wSum)
                        .add(orbitLook.scale(wOrbit / wSum))
                        .add(endLook.scale(wEnd / wSum));
            }
        }

        long now = System.nanoTime();
        double dt = lastFrameNanos > 0L ? Mth.clamp((now - lastFrameNanos) / 1.0E9D, 0.001D, 0.1D) : 0.016D;
        lastFrameNanos = now;
        double blend = 1.0D - Math.exp(-7.5D * dt);

        if (smoothedCamPos == null || smoothedLookAt == null) {
            smoothedCamPos = desiredPos;
            smoothedLookAt = desiredLook;
        } else {
            smoothedCamPos = smoothedCamPos.lerp(desiredPos, blend);
            smoothedLookAt = smoothedLookAt.lerp(desiredLook, blend);
        }

        Vec3 finalCamPos = smoothedCamPos.add(shakeOffset);
        Vec3 dir = smoothedLookAt.subtract(finalCamPos).normalize();
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z)) * (180.0D / Math.PI)));
        return new CameraTransform(finalCamPos, yaw, pitch);
    }
}
