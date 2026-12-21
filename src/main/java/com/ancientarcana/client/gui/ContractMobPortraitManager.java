package com.ancientarcana.client.gui;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.spell.IContractSummonInfo;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates and caches a crisp 64x64 DynamicTexture portrait icon for every bound Contract Summon Scroll:
 * 1. Resolves the mob's actual registered entity skin texture (via its EntityRenderer) and crops its
 *    face/head region neatly onto a cosmic violet backdrop framed by contract_mob_icon_frame.png.
 * 2. If a modded mob uses a non-standard UV layout or missing skin, falls back gracefully to a stylized
 *    dual-color Spawn Egg silhouette (tinted with that exact mob's spawn egg colors) inside the same frame,
 *    or sovereign_contract.png as final fallback.
 */
public final class ContractMobPortraitManager {
    private static final int SIZE = 64;
    private static final ResourceLocation FRAME_TEX = AncientArcana.id("textures/gui/spell_icons/contract_mob_icon_frame.png");
    private static final ResourceLocation FALLBACK_ICON = AncientArcana.id("textures/gui/spell_icons/sovereign_contract.png");
    private static final Map<String, ResourceLocation> CACHE = new ConcurrentHashMap<>();

    private ContractMobPortraitManager() {
    }

    public static void clearCache() {
        CACHE.clear();
    }

    @Nullable
    public static ResourceLocation getOrCreateMobIcon(IContractSummonInfo info) {
        ResourceLocation mobId = info.getContractMobId();
        if (mobId == null) return FALLBACK_ICON;

        String key = mobId.toString();
        ResourceLocation cached = CACHE.get(key);
        if (cached != null) return cached;

        if (!RenderSystem.isOnRenderThread()) {
            return FALLBACK_ICON;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null || mc.getTextureManager() == null) {
            return FALLBACK_ICON;
        }

        NativeImage frame = loadImage(mc, FRAME_TEX);
        NativeImage skin = tryLoadMobSkin(mc, mobId);

        try {
            NativeImage out = new NativeImage(SIZE, SIZE, true);

            // 1. Deep cosmic violet radial backdrop
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    double d = Math.hypot(x - 31.5D, y - 31.5D) / 36.0D;
                    double glow = Math.pow(Math.max(0.0D, 1.0D - d), 1.8D);
                    int r = Math.min(255, (int) (18 + glow * 86));
                    int g = Math.min(255, (int) (12 + glow * 38));
                    int b = Math.min(255, (int) (36 + glow * 134));
                    out.setPixelRGBA(x, y, abgr(255, r, g, b));
                }
            }

            // 2. Draw actual mob portrait face/texture OR mob's exact spawn-egg emblem inside [8..55]
            if (skin != null) {
                blitMobFacePortrait(out, skin);
            } else {
                drawMobEggEmblem(out, mobId);
            }

            // 3. Overlay antique-gold & violet contract_mob_icon_frame.png
            if (frame != null) {
                for (int y = 0; y < SIZE; y++) {
                    int fy = Math.min(frame.getHeight() - 1, (y * frame.getHeight()) / SIZE);
                    for (int x = 0; x < SIZE; x++) {
                        int fx = Math.min(frame.getWidth() - 1, (x * frame.getWidth()) / SIZE);
                        int fp = frame.getPixelRGBA(fx, fy);
                        int fa = (fp >>> 24) & 0xFF;
                        if (fa > 16) {
                            out.setPixelRGBA(x, y, alphaBlend(out.getPixelRGBA(x, y), fp));
                        }
                    }
                }
            }

            String safeSlug = ("contract_mob_" + mobId.getNamespace() + "_" + mobId.getPath()).replaceAll("[^a-z0-9_]", "_");
            ResourceLocation regId = mc.getTextureManager().register(safeSlug, new DynamicTexture(out));
            CACHE.put(key, regId);
            return regId;
        } catch (Throwable ignored) {
            return FALLBACK_ICON;
        } finally {
            if (frame != null) frame.close();
            if (skin != null) skin.close();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Nullable
    private static NativeImage tryLoadMobSkin(Minecraft mc, ResourceLocation mobId) {
        if (mc.level == null) return null;
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(mobId);
        if (type == null) return null;
        try {
            Entity sample = type.create(mc.level);
            if (sample == null) return null;
            EntityRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(sample);
            if (renderer == null) return null;
            ResourceLocation texLoc = renderer.getTextureLocation(sample);
            if (texLoc != null) {
                return loadImage(mc, texLoc);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Crops the mob's standard 8x8 head/face UV patch (or dense non-transparent upper region) cleanly into [10..53]. */
    private static void blitMobFacePortrait(NativeImage dst, NativeImage src) {
        int sw = src.getWidth();
        int sh = src.getHeight();
        // Standard Minecraft mob skin head front face sits at (8, 8, 8x8) on 64x64 / 64x32 sheets!
        int cropX = Math.min(sw - 1, Math.round(sw * (8.0F / 64.0F)));
        int cropY = Math.min(sh - 1, Math.round(sh * (8.0F / Math.max(32.0F, (float) sh))));
        int cropW = Math.max(8, Math.round(sw * (8.0F / 64.0F)));
        int cropH = Math.max(8, Math.round(sh * (8.0F / Math.max(32.0F, (float) sh))));

        // Validate that the head crop actually has opaque pixels; otherwise pick the most opaque 25% tile on the sheet
        if (!hasEnoughOpaque(src, cropX, cropY, cropW, cropH)) {
            int bestX = 0, bestY = 0, bestCount = -1;
            int stepW = Math.max(8, sw / 4);
            int stepH = Math.max(8, sh / 4);
            for (int ty = 0; ty <= sh - stepH; ty += Math.max(4, stepH / 2)) {
                for (int tx = 0; tx <= sw - stepW; tx += Math.max(4, stepW / 2)) {
                    int cnt = countOpaque(src, tx, ty, stepW, stepH);
                    if (cnt > bestCount) {
                        bestCount = cnt;
                        bestX = tx;
                        bestY = ty;
                    }
                }
            }
            cropX = bestX;
            cropY = bestY;
            cropW = stepW;
            cropH = stepH;
        }

        // Render nearest-neighbor crisp pixel portrait at [10..53] with subtle dark drop-shadow border
        for (int dy = 9; dy <= 54; dy++) {
            for (int dx = 9; dx <= 54; dx++) {
                if (dx == 9 || dx == 54 || dy == 9 || dy == 54) {
                    dst.setPixelRGBA(dx, dy, abgr(220, 14, 8, 24));
                    continue;
                }
                int sx = Math.min(sw - 1, cropX + ((dx - 10) * cropW) / 44);
                int sy = Math.min(sh - 1, cropY + ((dy - 10) * cropH) / 44);
                int p = src.getPixelRGBA(sx, sy);
                if (((p >>> 24) & 0xFF) > 20) {
                    dst.setPixelRGBA(dx, dy, alphaBlend(dst.getPixelRGBA(dx, dy), p));
                }
            }
        }
    }

    private static void drawMobEggEmblem(NativeImage dst, ResourceLocation mobId) {
        int bgColor = 0x7A42B8;
        int spotColor = 0xE6C25A;
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(mobId);
        if (type != null) {
            SpawnEggItem egg = ForgeSpawnEggItem.fromEntityType(type);
            if (egg != null) {
                bgColor = egg.getColor(0);
                spotColor = egg.getColor(1);
            }
        }
        int br = (bgColor >> 16) & 0xFF, bg = (bgColor >> 8) & 0xFF, bb = bgColor & 0xFF;
        int sr = (spotColor >> 16) & 0xFF, sg = (spotColor >> 8) & 0xFF, sb = spotColor & 0xFF;

        for (int y = 12; y <= 52; y++) {
            for (int x = 14; x <= 50; x++) {
                double ny = (y - 33.0D) / 19.0D;
                double rx = 15.0D * (1.0D - 0.22D * ny);
                double nx = (x - 32.0D) / Math.max(4.0D, rx);
                double eq = nx * nx + ny * ny;
                if (eq <= 1.0D) {
                    boolean spot = ((x + y * 2) % 11 < 3) && eq < 0.78D;
                    int r = spot ? sr : br;
                    int g = spot ? sg : bg;
                    int b = spot ? sb : bb;
                    if (eq > 0.84D) {
                        r = r / 3; g = g / 3; b = b / 3;
                    }
                    dst.setPixelRGBA(x, y, abgr(255, r, g, b));
                }
            }
        }
    }

    private static boolean hasEnoughOpaque(NativeImage img, int x0, int y0, int w, int h) {
        return countOpaque(img, x0, y0, w, h) > (w * h) / 3;
    }

    private static int countOpaque(NativeImage img, int x0, int y0, int w, int h) {
        int c = 0;
        int maxX = Math.min(img.getWidth(), x0 + w);
        int maxY = Math.min(img.getHeight(), y0 + h);
        for (int y = Math.max(0, y0); y < maxY; y++) {
            for (int x = Math.max(0, x0); x < maxX; x++) {
                if (((img.getPixelRGBA(x, y) >>> 24) & 0xFF) > 128) c++;
            }
        }
        return c;
    }

    @Nullable
    private static NativeImage loadImage(Minecraft mc, ResourceLocation loc) {
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(loc);
            if (res.isEmpty()) return null;
            try (InputStream in = res.get().open()) {
                return NativeImage.read(in);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int abgr(int a, int r, int g, int b) {
        return ((a & 0xFF) << 24) | ((b & 0xFF) << 16) | ((g & 0xFF) << 8) | (r & 0xFF);
    }

    private static int alphaBlend(int dst, int src) {
        int sa = (src >>> 24) & 0xFF;
        if (sa >= 250) return src;
        if (sa <= 0) return dst;
        float a = sa / 255.0F;
        int sr = src & 0xFF, sg = (src >>> 8) & 0xFF, sb = (src >>> 16) & 0xFF;
        int dr = dst & 0xFF, dg = (dst >>> 8) & 0xFF, db = (dst >>> 16) & 0xFF;
        return abgr(255,
                Math.round(sr * a + dr * (1.0F - a)),
                Math.round(sg * a + dg * (1.0F - a)),
                Math.round(sb * a + db * (1.0F - a)));
    }
}
