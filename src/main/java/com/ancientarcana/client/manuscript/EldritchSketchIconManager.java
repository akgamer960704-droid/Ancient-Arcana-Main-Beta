package com.ancientarcana.client.manuscript;

import com.ancientarcana.AncientArcana;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves detailed anime/ancient-manuscript ink illustrations for Eldritch spells:
 * - For all 7 base Iron's Spells Eldritch spells, returns bespoke 256x256 hand-crafted ink sketches.
 * - For any custom Eldritch spell added by third-party mods, smoothly converts its registered icon PNG
 *   into a clean, anti-aliased copperplate ink etching (no blocky pixel stairs) via DynamicTexture.
 */
public class EldritchSketchIconManager {
    private static final int OUT_SIZE = 128;
    private static final Set<String> BUNDLED_SKETCHES = Set.of(
            "abyssal_shroud",
            "eldritch_blast",
            "planar_sight",
            "pocket_dimension",
            "sculk_tentacles",
            "sonic_boom",
            "telekinesis"
    );

    private static final Map<ResourceLocation, ResourceLocation> SKETCH_CACHE = new ConcurrentHashMap<>();

    public static ResourceLocation getOrCreateSketch(AbstractSpell spell) {
        ResourceLocation spellRes = spell.getSpellResource();
        if (spellRes != null && BUNDLED_SKETCHES.contains(spellRes.getPath())) {
            return AncientArcana.id("textures/gui/manuscript/sketches/" + spellRes.getPath() + "_sketch.png");
        }

        ResourceLocation iconLoc = spell.getSpellIconResource();
        if (iconLoc == null) {
            return AncientArcana.id("textures/gui/grimoire/white_pixel.png");
        }
        ResourceLocation cached = SKETCH_CACHE.get(iconLoc);
        if (cached != null) {
            return cached;
        }
        if (!RenderSystem.isOnRenderThread()) {
            return iconLoc;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null || mc.getTextureManager() == null) {
            return iconLoc;
        }

        NativeImage src = loadImage(mc, iconLoc);
        if (src == null) {
            return iconLoc;
        }

        try {
            NativeImage sketch = convertModdedIconToEtching(src, iconLoc.hashCode());
            String hash = Integer.toHexString(iconLoc.toString().hashCode());
            ResourceLocation dynLoc = AncientArcana.id("dynamic/eldritch_sketch_" + hash);
            mc.getTextureManager().register(dynLoc, new DynamicTexture(sketch));
            SKETCH_CACHE.put(iconLoc, dynLoc);
            return dynLoc;
        } catch (Throwable t) {
            return iconLoc;
        } finally {
            src.close();
        }
    }

    private static NativeImage convertModdedIconToEtching(NativeImage src, int seed) {
        int sw = Math.max(1, src.getWidth());
        int sh = Math.max(1, src.getHeight());

        int[] corners = new int[]{
                src.getPixelRGBA(0, 0),
                src.getPixelRGBA(sw - 1, 0),
                src.getPixelRGBA(0, sh - 1),
                src.getPixelRGBA(sw - 1, sh - 1)
        };
        float bgR = medianChannel(corners, 0);
        float bgG = medianChannel(corners, 8);
        float bgB = medianChannel(corners, 16);
        float bgA = medianChannel(corners, 24);

        float[][] fgSrc = new float[sh][sw];
        float[][] lumSrc = new float[sh][sw];
        float[][] accentSrc = new float[sh][sw];

        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                int abgr = src.getPixelRGBA(x, y);
                float r = (abgr & 0xFF);
                float g = ((abgr >>> 8) & 0xFF);
                float b = ((abgr >>> 16) & 0xFF);
                float a = ((abgr >>> 24) & 0xFF) / 255.0F;

                float lum = (0.299F * r + 0.587F * g + 0.114F * b) / 255.0F;
                float fg;
                if (bgA < 50.0F) {
                    fg = a;
                } else {
                    float dr = r - bgR;
                    float dg = g - bgG;
                    float db = b - bgB;
                    float dist = (float) Math.sqrt(dr * dr + dg * dg + db * db) / 255.0F;
                    fg = Mth.clamp((dist - 0.10F) / 0.16F, 0.0F, 1.0F) * a;
                }
                float tealOrViolet = Mth.clamp((Math.max(g, b) - r * 0.65F) / 140.0F, 0.0F, 1.0F) * fg;
                fgSrc[y][x] = fg;
                lumSrc[y][x] = lum;
                accentSrc[y][x] = tealOrViolet;
            }
        }

        // Smooth bicubic-like bilinear upscale + 3x3 softening pass eliminates blocky stair-stepping
        float[][] fgHi = new float[OUT_SIZE][OUT_SIZE];
        float[][] lumHi = new float[OUT_SIZE][OUT_SIZE];
        float[][] accHi = new float[OUT_SIZE][OUT_SIZE];
        for (int y = 0; y < OUT_SIZE; y++) {
            float fy = ((y + 0.5F) / OUT_SIZE) * sh - 0.5F;
            for (int x = 0; x < OUT_SIZE; x++) {
                float fx = ((x + 0.5F) / OUT_SIZE) * sw - 0.5F;
                fgHi[y][x] = sampleBilinear(fgSrc, fx, fy, sw, sh);
                lumHi[y][x] = sampleBilinear(lumSrc, fx, fy, sw, sh);
                accHi[y][x] = sampleBilinear(accentSrc, fx, fy, sw, sh);
            }
        }

        NativeImage out = new NativeImage(NativeImage.Format.RGBA, OUT_SIZE, OUT_SIZE, true);
        for (int y = 0; y < OUT_SIZE; y++) {
            for (int x = 0; x < OUT_SIZE; x++) {
                // Smooth Sobel-like contour gradient
                float fgL = x > 1 ? fgHi[y][x - 2] : 0.0F;
                float fgR = x < OUT_SIZE - 2 ? fgHi[y][x + 2] : 0.0F;
                float fgU = y > 1 ? fgHi[y - 2][x] : 0.0F;
                float fgD = y < OUT_SIZE - 2 ? fgHi[y + 2][x] : 0.0F;
                float eOut = Mth.clamp((float) Math.hypot(fgR - fgL, fgD - fgU) * 1.85F, 0.0F, 1.0F);

                float lL = x > 1 ? lumHi[y][x - 2] * fgL : 0.0F;
                float lR = x < OUT_SIZE - 2 ? lumHi[y][x + 2] * fgR : 0.0F;
                float lU = y > 1 ? lumHi[y - 2][x] * fgU : 0.0F;
                float lD = y < OUT_SIZE - 2 ? lumHi[y + 2][x] * fgD : 0.0F;
                float eIn = Mth.clamp((float) Math.hypot(lR - lL, lD - lU) * 2.1F, 0.0F, 1.0F);

                float contour = Math.max(eOut, eIn * 0.85F);
                float fgVal = fgHi[y][x];
                float darkness = Mth.clamp(1.0F - lumHi[y][x], 0.0F, 1.0F);

                float shadeAlpha = 0.0F;
                if (fgVal > 0.35F) {
                    float hatch1 = Math.sin((x + y) * (2.0 * Math.PI / 5.0)) > 0.25 ? 1.0F : 0.0F;
                    float hatch2 = Math.sin((x - y) * (2.0 * Math.PI / 6.0)) > 0.45 ? 1.0F : 0.0F;
                    shadeAlpha = Mth.clamp(
                            0.14F * darkness
                                    + 0.36F * hatch1 * Mth.clamp((darkness - 0.14F) / 0.65F, 0.0F, 1.0F)
                                    + 0.32F * hatch2 * Mth.clamp((darkness - 0.50F) / 0.45F, 0.0F, 1.0F),
                            0.0F,
                            0.84F
                    );
                }

                int h = (x * 374761393 + y * 668265263 + seed * 1274126177);
                h = (h ^ (h >>> 13)) * 1274126177;
                float grain = 0.86F + 0.14F * ((h & 0xFF) / 255.0F);

                float inkAlpha = Mth.clamp(Math.max(contour * 0.94F, shadeAlpha) * grain, 0.0F, 1.0F);
                int outA = Math.round(inkAlpha * 255.0F);
                if (outA <= 5) {
                    out.setPixelRGBA(x, y, 0);
                    continue;
                }

                float accMix = Mth.clamp(accHi[y][x] * 0.48F * (1.0F - darkness * 0.55F), 0.0F, 0.48F);
                int outR = Math.round(28.0F * (1.0F - accMix) + 20.0F * accMix);
                int outG = Math.round(22.0F * (1.0F - accMix) + 102.0F * accMix);
                int outB = Math.round(26.0F * (1.0F - accMix) + 114.0F * accMix);

                int abgr = ((outA & 0xFF) << 24) | ((outB & 0xFF) << 16) | ((outG & 0xFF) << 8) | (outR & 0xFF);
                out.setPixelRGBA(x, y, abgr);
            }
        }
        return out;
    }

    private static float medianChannel(int[] pixels, int shift) {
        int[] vals = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            vals[i] = (pixels[i] >>> shift) & 0xFF;
        }
        Arrays.sort(vals);
        return (vals[1] + vals[2]) * 0.5F;
    }

    private static float sampleBilinear(float[][] grid, float fx, float fy, int w, int h) {
        int x0 = Mth.clamp((int) Math.floor(fx), 0, w - 1);
        int y0 = Mth.clamp((int) Math.floor(fy), 0, h - 1);
        int x1 = Mth.clamp(x0 + 1, 0, w - 1);
        int y1 = Mth.clamp(y0 + 1, 0, h - 1);
        float tx = Mth.clamp(fx - x0, 0.0F, 1.0F);
        float ty = Mth.clamp(fy - y0, 0.0F, 1.0F);
        float top = Mth.lerp(tx, grid[y0][x0], grid[y0][x1]);
        float bot = Mth.lerp(tx, grid[y1][x0], grid[y1][x1]);
        return Mth.lerp(ty, top, bot);
    }

    @Nullable
    private static NativeImage loadImage(Minecraft mc, ResourceLocation loc) {
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(loc);
            if (res.isEmpty()) {
                return null;
            }
            try (InputStream in = res.get().open()) {
                return NativeImage.read(in);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public static void clearCache() {
        SKETCH_CACHE.clear();
    }
}
