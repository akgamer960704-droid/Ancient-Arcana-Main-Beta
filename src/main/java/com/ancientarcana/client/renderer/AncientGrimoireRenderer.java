package com.ancientarcana.client.renderer;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.client.grimoire.AncientGrimoireClientInteract;
import com.ancientarcana.client.grimoire.AncientGrimoirePageHitbox;
import com.ancientarcana.client.model.AncientGrimoireModel;
import com.ancientarcana.entity.AncientGrimoireEntity;
import com.ancientarcana.spell.IAncientSpell;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.util.RealClockCooldownManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.List;

/**
 * Unified 2-page spread GeckoLib 4 renderer for the 3D Ancient Grimoire:
 * - Uses our crisp from-scratch 768x1080 ornate baroque runic page frames.
 * - Left Page: Single-stroke Uncial Spell Name, Ancient School subtitle, full-height illustration, Page #.
 * - Right Page: Curved Arcane Header inside twin golden arches, centered K-notation Stats inside baroque
 *   filigree box, Noto Serif description, italic lore quote, centered swallowtail Learn Ribbon, and Page #.
 */
public class AncientGrimoireRenderer extends GeoEntityRenderer<AncientGrimoireEntity> {
    private static final float PAGE_SCALE = AncientGrimoirePageHitbox.PAGE_SCALE;

    private static final ResourceLocation ANCIENT_RUNE_FONT = new ResourceLocation("minecraft", "alt");
    private static final Style UNCIAL_CLEAN = EldritchManuscriptRenderer.UNCIAL_BOLD;
    private static final Style DESC_SERIF = EldritchManuscriptRenderer.DESC_SERIF;
    private static final Style LORE_ITALIC = EldritchManuscriptRenderer.DESC_SERIF.withItalic(true);

    private static final ResourceLocation PAGE_FRAME_EMPTY =
            AncientArcana.id("textures/gui/grimoire/page_frame_empty.png");
    private static final ResourceLocation PAGE_FRAME_LEFT =
            AncientArcana.id("textures/gui/grimoire/page_frame_left.png");
    private static final ResourceLocation PAGE_FRAME_RIGHT =
            AncientArcana.id("textures/gui/grimoire/page_frame_right.png");
    private static final ResourceLocation FORGEMASTER_CHAIN_LOCK =
            AncientArcana.id("textures/gui/grimoire/forgemaster_chain_lock.png");
    private static final ResourceLocation WHITE_PIXEL =
            AncientArcana.id("textures/gui/grimoire/white_pixel.png");

    // Exact 1:1 Y anchors mapped directly from our from-scratch 768x1080 baroque page frames!
    private static final float PY_LEFT_TITLE     = texY(114.0F);
    private static final float PY_LEFT_SUBTITLE  = texY(182.0F);
    private static final float PY_LEFT_ART_TOP   = texY(212.0F);
    private static final float PY_LEFT_ART_BOT   = texY(980.0F);

    private static final float PY_RIGHT_ARC_APEX = texY(118.0F);
    private static final float PY_RIGHT_STATS    = texY(336.0F);
    private static final float PY_RIGHT_DESC     = texY(562.0F);
    private static final float PY_RIGHT_LORE     = texY(758.0F);
    private static final float PY_RIGHT_ACTION   = texY(904.0F);

    private static final float PY_PAGE_NUM       = texY(1034.0F);

    private Matrix4f capturedLeftMatrix = null;
    private Matrix4f capturedRightMatrix = null;
    private Matrix4f entityToWorldMatrix = null;

    public AncientGrimoireRenderer(EntityRendererProvider.Context context) {
        super(context, new AncientGrimoireModel());
        this.shadowRadius = 0.42F;
    }

    private static float texY(float ty) {
        return ((ty / 1080.0F) - 0.5F) * 141.0F;
    }

    @Override
    public RenderType getRenderType(
            AncientGrimoireEntity animatable,
            ResourceLocation texture,
            @Nullable MultiBufferSource bufferSource,
            float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void renderCubesOfBone(
            PoseStack poseStack,
            GeoBone bone,
            VertexConsumer buffer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha) {
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        if ("left_pages".equals(bone.getName())) {
            this.capturedLeftMatrix = new Matrix4f(poseStack.last().pose());
        } else if ("right_pages".equals(bone.getName())) {
            this.capturedRightMatrix = new Matrix4f(poseStack.last().pose());
        }
    }

    @Override
    public void render(
            AncientGrimoireEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight) {
        this.capturedLeftMatrix = null;
        this.capturedRightMatrix = null;

        Matrix4f camRelativeBefore = new Matrix4f(poseStack.last().pose());
        Matrix4f invBefore = new Matrix4f(camRelativeBefore).invert();
        this.entityToWorldMatrix = new Matrix4f().translation(
                (float) Mth.lerp(partialTick, entity.xOld, entity.getX()),
                (float) Mth.lerp(partialTick, entity.yOld, entity.getY()),
                (float) Mth.lerp(partialTick, entity.zOld, entity.getZ())
        ).mul(invBefore);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getPlacedYaw()));
        super.render(entity, 0.0F, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();

        if (!entity.isPagesReadable()) {
            AncientGrimoirePageHitbox.removeEntity(entity.getId());
            return;
        }

        float inkAlpha = 1.0F;
        if (entity.getBookState() == AncientGrimoireEntity.STATE_DISINTEGRATING) {
            float progress = Math.min(1.0F, (entity.getStateTicks() + partialTick) / 5.0F);
            inkAlpha = Mth.clamp(1.0F - progress, 0.0F, 1.0F);
        }
        if (inkAlpha <= 0.02F) {
            return;
        }

        if (this.capturedLeftMatrix != null) {
            renderPageSurface(entity, false, this.capturedLeftMatrix, bufferSource, LightTexture.FULL_BRIGHT, inkAlpha);
        }
        if (this.capturedRightMatrix != null) {
            renderPageSurface(entity, true, this.capturedRightMatrix, bufferSource, LightTexture.FULL_BRIGHT, inkAlpha);
        }
    }

    private void renderPageSurface(
            AncientGrimoireEntity entity,
            boolean isRightPage,
            Matrix4f boneCamMatrix,
            MultiBufferSource bufferSource,
            int packedLight,
            float inkAlpha) {
        Matrix4f pageMat = new Matrix4f(boneCamMatrix);
        if (isRightPage) {
            pageMat.translate(0.165F / 16.0F, 1.755F / 16.0F, 0.0F);
            pageMat.rotate(Axis.XP.rotationDegrees(90.0F));
            pageMat.scale(-PAGE_SCALE, -PAGE_SCALE, PAGE_SCALE);
        } else {
            pageMat.translate(0.165F / 16.0F, 1.645F / 16.0F, 0.0F);
            pageMat.rotate(Axis.YP.rotationDegrees(180.0F));
            pageMat.rotate(Axis.XP.rotationDegrees(-90.0F));
            pageMat.scale(-PAGE_SCALE, -PAGE_SCALE, PAGE_SCALE);
        }

        if (entity.getBookState() == AncientGrimoireEntity.STATE_OPEN && this.entityToWorldMatrix != null) {
            Matrix4f worldPageMat = new Matrix4f(this.entityToWorldMatrix).mul(pageMat);
            AncientGrimoirePageHitbox.updatePlane(entity.getId(), isRightPage, worldPageMat);
        }

        PoseStack ps = new PoseStack();
        ps.last().pose().set(pageMat);
        ps.last().normal().set(new Matrix3f(pageMat).invert().transpose());

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Font font = mc.font;
        int spread = entity.getSpreadIndex();
        int maxSpread = entity.getMaxSpreadIndex();
        int pageNumber = spread * 2 + (isRightPage ? 2 : 1);
        boolean isForgemasterSpread = false;
        boolean locked = false;
        AbstractSpell spell = AncientGrimoireEntity.resolveSpellForSpread(spread);

        AncientGrimoirePageHitbox.PageHit hit = AncientGrimoireClientInteract.getCurrentHit();
        boolean hitThisPage = hit.entityId() == entity.getId() && hit.isRightPage() == isRightPage;
        boolean hoveredSpread = hit.entityId() == entity.getId() && hit.type() == AncientGrimoirePageHitbox.HitType.SPELL;

        int textAlpha = Math.max(8, Math.round(inkAlpha * 255.0F));
        int inkDark = (textAlpha << 24) | 0x24160E;
        int inkSubtle = (textAlpha << 24) | 0x6B4D2E;
        int inkLore = (textAlpha << 24) | 0x4A3420;
        int inkDimmed = (Math.max(8, Math.round(inkAlpha * 165.0F)) << 24) | 0x523E2A;
        int inkLearned = (textAlpha << 24) | 0x1A6636;
        int inkLocked = (textAlpha << 24) | 0x7E1A2A;
        int inkGold = (textAlpha << 24) | 0x92600C;

        ResourceLocation frameTex = (spell == null)
                ? PAGE_FRAME_EMPTY
                : (isRightPage ? PAGE_FRAME_RIGHT : PAGE_FRAME_LEFT);
        drawTexturedQuad(ps, bufferSource, frameTex, -50.0F, -70.5F, 50.0F, 70.5F, -0.02F,
                1.0F, 1.0F, 1.0F, inkAlpha, packedLight);

        if (!isRightPage && spread > 0 && hitThisPage && hit.type() == AncientGrimoirePageHitbox.HitType.CORNER_PREV) {
            drawColoredQuad(ps, bufferSource, -46.5F, 53.0F, -24.0F, 67.0F, -0.04F,
                    0.92F, 0.75F, 0.24F, 0.34F * inkAlpha, packedLight);
        } else if (isRightPage && spread < maxSpread && hitThisPage && hit.type() == AncientGrimoirePageHitbox.HitType.CORNER_NEXT) {
            drawColoredQuad(ps, bufferSource, 24.0F, 53.0F, 46.5F, 67.0F, -0.04F,
                    0.92F, 0.75F, 0.24F, 0.34F * inkAlpha, packedLight);
        }

        if (spell != null) {
            if (!isRightPage) {
                renderSpellLeftPage(spell, locked, ps, bufferSource, font, player, packedLight, inkAlpha,
                        inkDark, inkSubtle, inkDimmed, inkLocked);
            } else {
                renderSpellRightPage(entity, spell, isForgemasterSpread, locked, hoveredSpread,
                        ps, bufferSource, font, player, packedLight, inkAlpha,
                        inkDark, inkLore, inkDimmed, inkLearned, inkLocked, inkGold);
            }
        } else {
            drawCenteredFit(ps, bufferSource, font, Component.literal("~ Unwritten Folio ~"),
                    0.0F, -2.0F, 64.0F, 0.56F, -0.06F, inkDimmed, packedLight);
        }

        // Bottom page number centered in the open baroque swirl gap
        Component pageComp = locked
                ? toAncientRunes(String.valueOf(pageNumber), 209 + pageNumber)
                : Component.literal(String.valueOf(pageNumber));
        drawCenteredFit(ps, bufferSource, font, pageComp, 0.0F, PY_PAGE_NUM, 13.0F, 0.58F, -0.10F,
                locked ? inkDimmed : inkDark, packedLight);
    }

    private void renderSpellLeftPage(
            AbstractSpell spell,
            boolean locked,
            PoseStack ps,
            MultiBufferSource bufferSource,
            Font font,
            @Nullable Player player,
            int packedLight,
            float inkAlpha,
            int inkDark,
            int inkSubtle,
            int inkDimmed,
            int inkLocked) {
        // 1) Crisp Single-Stroke Spell Name (NO faux-bold doubling!)
        Component titleComp = locked
                ? Component.literal("SEALED ARCANA")
                : Component.literal(spell.getDisplayName(player).getString().toUpperCase()).withStyle(UNCIAL_CLEAN);
        drawCenteredFit(ps, bufferSource, font, titleComp, 0.0F, PY_LEFT_TITLE, 72.0F, locked ? 0.72F : 0.86F, -0.08F,
                locked ? inkLocked : inkDark, packedLight);

        // 2) Ancient School Subtitle
        String rawSub = (spell instanceof IAncientSpell ancient)
                ? ancient.getGrimoireSubtitle()
                : "ANCIENT SCHOOL  \u2022  MYTHIC RITUAL";
        Component subtitleComp = locked
                ? toAncientRunes(rawSub, 31)
                : Component.literal(rawSub);
        drawCenteredFit(ps, bufferSource, font, subtitleComp, 0.0F, PY_LEFT_SUBTITLE, 72.0F, 0.42F, -0.08F,
                locked ? inkDimmed : inkSubtle, packedLight);

        // 3) Full-Page Detailed Illustration (384x480 -> exact 4:5 aspect!)
        ResourceLocation sketchTex = (spell instanceof IAncientSpell ancient && ancient.getGrimoireSketchIcon() != null)
                ? ancient.getGrimoireSketchIcon()
                : spell.getSpellIconResource();
        float artH = PY_LEFT_ART_BOT - PY_LEFT_ART_TOP;
        float artW = artH * (384.0F / 480.0F);
        float artAlpha = (locked ? 0.30F : 0.99F) * inkAlpha;
        drawTexturedQuad(ps, bufferSource, sketchTex,
                -artW * 0.5F, PY_LEFT_ART_TOP, artW * 0.5F, PY_LEFT_ART_BOT,
                -0.07F, 1.0F, 1.0F, 1.0F, artAlpha, packedLight);

        if (locked) {
            drawTexturedQuad(ps, bufferSource, FORGEMASTER_CHAIN_LOCK, -50.0F, -70.5F, 50.0F, 70.5F, -0.14F,
                    1.0F, 1.0F, 1.0F, 0.98F * inkAlpha, packedLight);
        }
    }

    private void renderSpellRightPage(
            AncientGrimoireEntity entity,
            AbstractSpell spell,
            boolean isForgemasterSpread,
            boolean locked,
            boolean hoveredSpread,
            PoseStack ps,
            MultiBufferSource bufferSource,
            Font font,
            @Nullable Player player,
            int packedLight,
            float inkAlpha,
            int inkDark,
            int inkLore,
            int inkDimmed,
            int inkLearned,
            int inkLocked,
            int inkGold) {
        boolean learned = player != null && AncientSpellHelper.isSpellLearned(player, spell);
        float holdProgress = AncientGrimoireClientInteract.getHoldProgress(entity.getId(), spell.getSpellId());

        // 1) Crisp Single-Stroke Curved Header nested cleanly between the twin golden arches!
        String rawHeader = (spell instanceof IAncientSpell ancient)
                ? ancient.getGrimoireRightHeader()
                : "ANCIENT RITE";
        if (locked) {
            drawCenteredFit(ps, bufferSource, font, toAncientRunes(rawHeader, 47),
                    0.0F, PY_RIGHT_ARC_APEX + 2.0F, 62.0F, 0.68F, -0.08F, inkDimmed, packedLight);
        } else {
            drawCurvedArcTitle(ps, bufferSource, font, rawHeader, 0.0F, PY_RIGHT_ARC_APEX, 55.0F, 0.72F, -0.08F, inkDark, packedLight);
        }

        // 2) Live K-Notation Stats strictly centered inside the Ornate Baroque Stats Box!
        String rawStats = buildStatsLine(spell, isForgemasterSpread);
        Component statsComp = locked ? toAncientRunes(rawStats, 73) : Component.literal(rawStats);
        drawCenteredFit(ps, bufferSource, font, statsComp, 0.0F, PY_RIGHT_STATS, 62.0F, 0.48F, -0.09F,
                locked ? inkDimmed : inkDark, packedLight);

        // 3) Main Spell Description (Noto Serif Medium)
        ResourceLocation sid = spell.getSpellResource();
        String guideKey = "spell." + sid.getNamespace() + "." + sid.getPath() + ".guide";
        Component guideComp = locked
                ? toAncientRunes(Component.translatable(guideKey).getString(), 137)
                : Component.translatable(guideKey).withStyle(DESC_SERIF);
        drawWrappedCenteredBlock(ps, bufferSource, font, guideComp, PY_RIGHT_DESC, 68.0F, 0.48F, 6,
                locked ? inkDimmed : inkDark, -0.08F, packedLight);

        // 4) Italic Flavor / Lore Quote
        String loreKey = "spell." + sid.getNamespace() + "." + sid.getPath() + ".lore";
        Component loreComp = locked
                ? toAncientRunes(Component.translatable(loreKey).getString(), 191)
                : Component.translatable(loreKey).withStyle(LORE_ITALIC);
        drawWrappedCenteredBlock(ps, bufferSource, font, loreComp, PY_RIGHT_LORE, 64.0F, 0.43F, 3,
                locked ? inkDimmed : inkLore, -0.08F, packedLight);

        // 5) Hover Glow + Smooth Hold-To-Learn Fill Bar inside the Swallowtail Scroll Ribbon Banner!
        if (!locked && !learned) {
            if (hoveredSpread && holdProgress <= 0.0F) {
                drawColoredQuad(ps, bufferSource, -27.5F, PY_RIGHT_ACTION - 3.0F, 27.5F, PY_RIGHT_ACTION + 3.0F, -0.05F,
                        0.94F, 0.78F, 0.24F, 0.22F * inkAlpha, packedLight);
            } else if (holdProgress > 0.0F) {
                float fillRight = -27.5F + 55.0F * Mth.clamp(holdProgress, 0.0F, 1.0F);
                drawColoredQuad(ps, bufferSource, -27.5F, PY_RIGHT_ACTION - 3.0F, fillRight, PY_RIGHT_ACTION + 3.0F, -0.05F,
                        0.96F, 0.78F, 0.22F, 0.46F * inkAlpha, LightTexture.FULL_BRIGHT);
            }
        }

        // 6) Locked X-Chains & Padlock Overlay across sealed Forgemaster right page
        if (locked) {
            drawTexturedQuad(ps, bufferSource, FORGEMASTER_CHAIN_LOCK, -50.0F, -70.5F, 50.0F, 70.5F, -0.14F,
                    1.0F, 1.0F, 1.0F, 0.98F * inkAlpha, packedLight);
        }

        // 7) Bottom Action Text strictly centered inside the Swallowtail Scroll Ribbon Banner!
        String actionText;
        int actionColor;
        if (learned) {
            actionText = isForgemasterSpread ? "MASTERED" : "LEARNED";
            actionColor = inkLearned;
        } else if (locked) {
            actionText = "MASTER ALL ANCIENT SPELLS";
            actionColor = inkLocked;
        } else if (holdProgress > 0.0F) {
            actionText = "ABSORBING  " + Math.round(holdProgress * 100.0F) + "%";
            actionColor = inkGold;
        } else {
            actionText = "PRESS TO LEARN (1K MP)";
            actionColor = hoveredSpread ? inkGold : inkDark;
        }
        drawCenteredFit(ps, bufferSource, font, Component.literal(actionText), 0.0F, PY_RIGHT_ACTION, 54.0F, 0.46F, -0.16F,
                actionColor, packedLight);
    }

    private static void drawWrappedCenteredBlock(
            PoseStack ps,
            MultiBufferSource bufferSource,
            Font font,
            Component comp,
            float centerY,
            float maxWidth,
            float scale,
            int maxLinesLimit,
            int color,
            float z,
            int light) {
        int wrapPx = Math.round(maxWidth / scale);
        List<FormattedCharSequence> lines = font.split(comp, wrapPx);
        int count = Math.min(maxLinesLimit, lines.size());
        if (count <= 0) {
            return;
        }
        float lineStep = 10.2F * scale;
        float firstY = centerY - ((count - 1) * lineStep) * 0.5F;
        for (int i = 0; i < count; i++) {
            FormattedCharSequence seq = lines.get(i);
            int w = font.width(seq);
            ps.pushPose();
            ps.translate(-(w * scale) * 0.5F, (firstY + i * lineStep) - 3.6F * scale, z);
            ps.scale(scale, scale, scale);
            font.drawInBatch(seq, 0.0F, 0.0F, color, false,
                    ps.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, light);
            ps.popPose();
        }
    }

    /** Renders a graceful single-stroke upward-curved banner header nested between the twin golden arches. */
    private static void drawCurvedArcTitle(
            PoseStack ps,
            MultiBufferSource bufferSource,
            Font font,
            String text,
            float centerX,
            float apexY,
            float arcRadius,
            float maxScale,
            float z,
            int color,
            int light) {
        Component styledFull = Component.literal(text).withStyle(UNCIAL_CLEAN);
        int fullW = Math.max(1, font.width(styledFull));
        float scale = Math.min(maxScale, 60.0F / fullW);
        float totalScaledW = fullW * scale;
        float totalAngleRad = Math.min(0.92F, totalScaledW / arcRadius);
        float startAngle = -totalAngleRad * 0.5F;
        float arcCenterY = apexY + arcRadius;

        float cursor = 0.0F;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            Component chComp = Component.literal(ch).withStyle(UNCIAL_CLEAN);
            float cw = font.width(chComp) * scale;
            float midFrac = (cursor + cw * 0.5F) / Math.max(1.0F, totalScaledW);
            cursor += cw;
            if (ch.trim().isEmpty()) {
                continue;
            }
            float ang = startAngle + midFrac * totalAngleRad;
            float gx = centerX + Mth.sin(ang) * arcRadius;
            float gy = arcCenterY - Mth.cos(ang) * arcRadius;

            ps.pushPose();
            ps.translate(gx, gy, z);
            ps.mulPose(Axis.ZP.rotation(ang));
            ps.translate(-cw * 0.5F, -3.6F * scale, 0.0F);
            ps.scale(scale, scale, scale);
            font.drawInBatch(chComp, 0.0F, 0.0F, color, false,
                    ps.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, light);
            ps.popPose();
        }
    }

    private static MutableComponent toAncientRunes(String raw, int seed) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c)) {
                sb.append(' ');
            } else if (Character.isLetterOrDigit(c) || c == ',') {
                int hash = Math.abs(c * 31 + i * 17 + seed * 13 + 7);
                sb.append((char) ('a' + (hash % 26)));
            } else {
                sb.append(' ');
            }
        }
        return Component.literal(sb.toString()).withStyle(Style.EMPTY.withFont(ANCIENT_RUNE_FONT));
    }

    private static String buildStatsLine(AbstractSpell spell, boolean isForgemasterSpread) {
        String manaStr = AncientSpellHelper.formatCompactNumber(spell.getManaCost(1)) + " MP";
        String midStr;
        if (isForgemasterSpread) {
            midStr = "1m Forge";
        } else {
            int rawTicks = spell.getCastTime(1);
            int displayTicks = (spell instanceof IAncientSpell ancient)
                    ? ancient.getGrimoireDisplayCastTicks(rawTicks)
                    : rawTicks;
            midStr = displayTicks > 0 ? (Utils.timeFromTicks(displayTicks, 0) + " Cast") : "Instant";
        }
        String cdStr = AncientSpellHelper.formatCooldownDuration(RealClockCooldownManager.getCooldownDurationMs(spell)) + " CD";
        return manaStr + "  \u2022  " + midStr + "  \u2022  " + cdStr;
    }

    private static void drawCenteredFit(
            PoseStack ps,
            MultiBufferSource bufferSource,
            Font font,
            Component text,
            float centerX,
            float centerY,
            float maxWidth,
            float maxScale,
            float z,
            int color,
            int light) {
        int rawW = Math.max(1, font.width(text));
        float scale = Math.min(maxScale, maxWidth / rawW);
        ps.pushPose();
        ps.translate(centerX - (rawW * scale) * 0.5F, centerY - 3.6F * scale, z);
        ps.scale(scale, scale, scale);
        font.drawInBatch(text, 0.0F, 0.0F, color, false,
                ps.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, light);
        ps.popPose();
    }

    private static void drawTexturedQuad(
            PoseStack ps, MultiBufferSource bufferSource, ResourceLocation tex,
            float x0, float y0, float x1, float y1, float z,
            float r, float g, float b, float a, int light) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(tex));
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        vc.vertex(m, x0, y0, z).color(r, g, b, a).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x0, y1, z).color(r, g, b, a).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x1, y1, z).color(r, g, b, a).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x1, y0, z).color(r, g, b, a).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
    }

    private static void drawColoredQuad(
            PoseStack ps, MultiBufferSource bufferSource,
            float x0, float y0, float x1, float y1, float z,
            float r, float g, float b, float a, int light) {
        drawTexturedQuad(ps, bufferSource, WHITE_PIXEL, x0, y0, x1, y1, z, r, g, b, a, light);
    }
}
