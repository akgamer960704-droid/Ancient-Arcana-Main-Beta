package com.ancientarcana.client.manuscript;

import com.ancientarcana.entity.EldritchManuscriptEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Exact live world-space raycast frame captured from the unfurled Eldritch Manuscript's 'scroll_sheet' bone.
 * Virtual 2D coordinates span px in [-52..+52] (width 104) and py in [-76..+76] (height 152),
 * matching the 448x640 transparent parchment overlays 1:1.
 */
public class EldritchManuscriptHitbox {
    public static final float HALF_W = 52.0F;
    public static final float HALF_H = 76.0F;
    public static final float PAGE_SCALE = 0.00625F;

    // 100% Mirror-Symmetric 6-Point Constellation around Center Eye (224, 320) -> virtual (0, 0)
    public static final float[][] SPIRAL_CENTERS = new float[][]{
            {texX(132.0F), texY(138.0F)}, // 0: Top-Left
            {texX(316.0F), texY(138.0F)}, // 1: Top-Right
            {texX(334.0F), texY(320.0F)}, // 2: Mid-Right
            {texX(316.0F), texY(502.0F)}, // 3: Bot-Right
            {texX(132.0F), texY(502.0F)}, // 4: Bot-Left
            {texX(114.0F), texY(320.0F)}  // 5: Mid-Left
    };
    public static final float SPIRAL_HIT_RADIUS = 12.8F;
    public static final float CENTER_EYE_HIT_RADIUS = 9.5F;

    // PRESS TO LEARN plaque center on Spell Detail View (y=544 on 640px overlay)
    public static final float LEARN_BTN_Y = texY(544.0F);

    public enum HitType {
        NONE,
        BODY,
        CENTER_EYE,
        SPIRAL_SLOT,
        LEARN_BUTTON
    }

    public record ScrollPlane(Vec3 origin, Vec3 rightAxis, Vec3 downAxis, Vec3 normal) {}

    public record ScrollHit(int entityId, HitType type, int slotIndex, double distance) {
        public static final ScrollHit EMPTY = new ScrollHit(-1, HitType.NONE, -1, Double.MAX_VALUE);
    }

    private static final Map<Integer, ScrollPlane> PLANES = new ConcurrentHashMap<>();

    public static float texX(float tx) {
        return ((tx / 448.0F) - 0.5F) * 104.0F;
    }

    public static float texY(float ty) {
        return ((ty / 640.0F) - 0.5F) * 152.0F;
    }

    public static void updatePlane(int entityId, Matrix4f worldPageMatrix) {
        Vec3 o = transformPoint(worldPageMatrix, 0.0F, 0.0F, 0.0F);
        Vec3 r = transformPoint(worldPageMatrix, 1.0F, 0.0F, 0.0F).subtract(o);
        Vec3 d = transformPoint(worldPageMatrix, 0.0F, 1.0F, 0.0F).subtract(o);
        Vec3 n = r.normalize().cross(d.normalize()).normalize();
        if (n.lengthSqr() < 0.5D) {
            return;
        }
        PLANES.put(entityId, new ScrollPlane(o, r, d, n));
    }

    public static void removeEntity(int entityId) {
        PLANES.remove(entityId);
    }

    public static void clearAll() {
        PLANES.clear();
    }

    public static ScrollHit raycast(EldritchManuscriptEntity manuscript, Vec3 eyePos, Vec3 lookDir, double maxDist) {
        if (manuscript.getScrollState() != EldritchManuscriptEntity.STATE_OPEN) {
            return ScrollHit.EMPTY;
        }
        ScrollPlane plane = PLANES.get(manuscript.getId());
        if (plane == null) {
            return ScrollHit.EMPTY;
        }

        double denom = lookDir.dot(plane.normal());
        if (Math.abs(denom) < 1.0E-5D) {
            return ScrollHit.EMPTY;
        }
        double t = plane.origin().subtract(eyePos).dot(plane.normal()) / denom;
        if (t <= 0.05D || t > maxDist) {
            return ScrollHit.EMPTY;
        }

        Vec3 hitPoint = eyePos.add(lookDir.scale(t));
        Vec3 delta = hitPoint.subtract(plane.origin());
        double rLenSq = plane.rightAxis().lengthSqr();
        double dLenSq = plane.downAxis().lengthSqr();
        if (rLenSq < 1.0E-9D || dLenSq < 1.0E-9D) {
            return ScrollHit.EMPTY;
        }

        double px = delta.dot(plane.rightAxis()) / rLenSq;
        double py = delta.dot(plane.downAxis()) / dLenSq;

        if (Math.abs(px) > HALF_W + 3.0D || Math.abs(py) > HALF_H + 3.0D) {
            return ScrollHit.EMPTY;
        }

        if (manuscript.hasSelectedSpell()) {
            if (Math.abs(px) <= 38.0D && Math.abs(py - LEARN_BTN_Y) <= 10.5D) {
                return new ScrollHit(manuscript.getId(), HitType.LEARN_BUTTON, 0, t);
            }
            return new ScrollHit(manuscript.getId(), HitType.BODY, -1, t);
        }

        // Check Central Eldritch Eye first (cycles pages if > 6 Eldritch spells!)
        if ((px * px + py * py) <= (CENTER_EYE_HIT_RADIUS * CENTER_EYE_HIT_RADIUS)) {
            return new ScrollHit(manuscript.getId(), HitType.CENTER_EYE, -1, t);
        }

        // Check circular distance to each of the 6 mirror-symmetric spiral medallions
        int bestSlot = -1;
        double bestDistSq = SPIRAL_HIT_RADIUS * SPIRAL_HIT_RADIUS;
        for (int i = 0; i < SPIRAL_CENTERS.length; i++) {
            if (manuscript.getSpellAtSpiralSlot(i) == null) {
                continue;
            }
            double dx = px - SPIRAL_CENTERS[i][0];
            double dy = py - SPIRAL_CENTERS[i][1];
            double dSq = dx * dx + dy * dy;
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                bestSlot = i;
            }
        }
        if (bestSlot >= 0) {
            return new ScrollHit(manuscript.getId(), HitType.SPIRAL_SLOT, bestSlot, t);
        }
        return new ScrollHit(manuscript.getId(), HitType.BODY, -1, t);
    }

    private static Vec3 transformPoint(Matrix4f m, float x, float y, float z) {
        Vector4f v = new Vector4f(x, y, z, 1.0F);
        m.transform(v);
        return new Vec3(v.x, v.y, v.z);
    }
}
