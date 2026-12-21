package com.ancientarcana.client.renderer;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.client.grimoire.AncientGrimoireClientInteract;
import com.ancientarcana.client.grimoire.AncientGrimoirePageHitbox;
import com.ancientarcana.client.model.CursedAncientGrimoireModel;
import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import com.ancientarcana.spell.IAncientSpell;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.util.RealClockCooldownManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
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
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.List;

/**
 * GeckoLib 4 renderer for the 3D Cursed Ancient Grimoire:
 * - Renders emissive crimson eye, cover spiral, and Demon Key lock via AutoGlowingGeoLayer (_glowmask.png).
 * - Renders distinct obsidian/crimson/violet Forbidden Rite spreads onto live animated left_pages / right_pages bones.
 * - Final spread (Pages 19-20) seals Ancient Forgemaster under corner-to-corner pencil X-chains, padlock,
 *   and scrambled minecraft:alt ancient runes until all other Cursed Grimoire spells are learned.
 */
public class CursedAncientGrimoireRenderer extends GeoEntityRenderer<CursedAncientGrimoireEntity> {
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

    private static final float PY_LEFT_TITLE     = texY(114.0F);
    private static final float PY_LEFT_SUBTITLE  = texY(182.0F);
    private static final float PY_LEFT_ART_TOP   = texY(212.0F);
    private static final float PY_LEFT_ART_BOT   = texY(980.0F);

    private static final float PY_RIGHT_HEADER   = texY(118.0F);
    private static final float PY_RIGHT_STATS    = texY(336.0F);
    private static final float PY_RIGHT_DESC     = texY(562.0F);
    private static final float PY_RIGHT_LORE     = texY(758.0F);
    private static final float PY_RIGHT_ACTION   = texY(904.0F);
    private static final float PY_PAGE_NUM       = texY(1034.0F);

    private Matrix4f capturedLeftMatrix = null;
    private Matrix4f capturedRightMatrix = null;
    private Matrix4f entityToWorldMatrix = null;

    public CursedAncientGrimoireRenderer(EntityRendererProvider.Context context) {
        super(context, new CursedAncientGrimoireModel());
        this.shadowRadius = 0.46F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    private static float texY(float ty) {
        return ((ty / 1080.0F) - 0.5F) * 141.0F;
    }

    @Override
    public RenderType getRenderType(
            CursedAncientGrimoireEntity animatable,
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
            CursedAncientGrimoireEntity entity,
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
        if (entity.getBookState() == CursedAncientGrimoireEntity.STATE_DISINTEGRATING) {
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
            CursedAncientGrimoireEntity entity,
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

        if (entity.getBookState() == CursedAncientGrimoireEntity.STATE_OPEN && this.entityToWorldMatrix != null) {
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
        boolean isForgemasterSpread = (spread == CursedAncientGrimoireEntity.FORGEMASTER_SPREAD_INDEX);
        boolean locked = isForgemasterSpread
                && (player == null || !AncientSpellHelper.hasLearnedAllPrerequisiteCursedSpells(player));
        AbstractSpell spell = CursedAncientGrimoireEntity.resolveSpellForSpread(spread);

        AncientGrimoirePageHitbox.PageHit hit = AncientGrimoireClientInteract.getCurrentHit();
        boolean hitThisPage = hit.entityId() == entity.getId() && hit.isRightPage() == isRightPage;
        boolean hoveredSpread = hit.entityId() == entity.getId() && hit.type() == AncientGrimoirePageHitbox.HitType.SPELL;

        int textAlpha = Math.max(8, Math.round(inkAlpha * 255.0F));
        int inkCrimson = (textAlpha << 24) | 0x4E0C1E;
        int inkViolet = (textAlpha << 24) | 0x4A1862;
        int inkObsidian = (textAlpha << 24) | 0x1E0D1C;
        int inkDimmed = (Math.max(8, Math.round(inkAlpha * 165.0F)) << 24) | 0x4D2A3C;
        int inkLearned = (textAlpha << 24) | 0x1A6636;
        int inkLocked = (textAlpha << 24) | 0x8A0E24;

        // Subtle gothic crimson-violet tint over the ornate page frame so Cursed pages stand apart visually
        ResourceLocation frameTex = (spell == null)
                ? PAGE_FRAME_EMPTY
                : (isRightPage ? PAGE_FRAME_RIGHT : PAGE_FRAME_LEFT);
        drawTexturedQuad(ps, bufferSource, frameTex, -50.0F, -70.5F, 50.0F, 70.5F, -0.02F,
                0.92F, 0.80F, 0.88F, inkAlpha, packedLight);

        // Obsidian-crimson inner accent rule framing the cursed spread
        drawColoredQuad(ps, bufferSource, -46.0F, -66.5F, 46.0F, -65.4F, -0.03F, 0.56F, 0.08F, 0.24F, 0.72F * inkAlpha, packedLight);
        drawColoredQuad(ps, bufferSource, -46.0F, 65.4F, 46.0F, 66.5F, -0.03F, 0.56F, 0.08F, 0.24F, 0.72F * inkAlpha, packedLight);

        if (!isRightPage && spread > 0 && hitThisPage && hit.type() == AncientGrimoirePageHitbox.HitType.CORNER_PREV) {
            drawColoredQuad(ps, bufferSource, -46.5F, 53.0F, -24.0F, 67.0F, -0.04F,
                    0.82F, 0.14F, 0.36F, 0.38F * inkAlpha, packedLight);
        } else if (isRightPage && spread < maxSpread && hitThisPage && hit.type() == AncientGrimoirePageHitbox.HitType.CORNER_NEXT) {
            drawColoredQuad(ps, bufferSource, 24.0F, 53.0F, 46.5F, 67.0F, -0.04F,
                    0.82F, 0.14F, 0.36F, 0.38F * inkAlpha, packedLight);
        }

        if (spell != null) {
            if (!isRightPage) {
                renderSpellLeftPage(spell, locked, ps, bufferSource, font, player, packedLight, inkAlpha,
                        inkCrimson, inkViolet, inkDimmed, inkLocked);
            } else {
                renderSpellRightPage(entity, spell, locked, hoveredSpread, ps, bufferSource, font, player, packedLight, inkAlpha,
                        inkObsidian, inkCrimson, inkViolet, inkDimmed, inkLearned, inkLocked);
            }
        } else {
            drawCenteredFit(ps, bufferSource, font, Component.literal("~ Forbidden Blank Folio ~"),
                    0.0F, -2.0F, 66.0F, 0.52F, -0.06F, inkDimmed, packedLight);
        }

        Component pageComp = locked
                ? toAncientRunes(String.valueOf(pageNumber), 209 + pageNumber)
                : Component.literal(String.valueOf(pageNumber));
        drawCenteredFit(ps, bufferSource, font, pageComp, 0.0F, PY_PAGE_NUM, 13.0F, 0.58F, -0.10F,
                locked ? inkDimmed : inkCrimson, packedLight);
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
            int inkCrimson,
            int inkViolet,
            int inkDimmed,
            int inkLocked) {
        Component titleComp = locked
                ? Component.literal("SEALED ARCANA")
                : Component.literal(spell.getDisplayName(player).getString().toUpperCase()).withStyle(UNCIAL_CLEAN);
        drawCenteredFit(ps, bufferSource, font, titleComp, 0.0F, PY_LEFT_TITLE, 72.0F, locked ? 0.72F : 0.86F, -0.08F,
                locked ? inkLocked : inkCrimson, packedLight);

        String rawSub = (spell instanceof IAncientSpell ancient)
                ? ancient.getGrimoireSubtitle()
                : "CURSED ARCANA  •  FORBIDDEN RITE";
        Component subtitleComp = locked
                ? toAncientRunes(rawSub, 31)
                : Component.literal(rawSub);
        drawCenteredFit(ps, bufferSource, font, subtitleComp, 0.0F, PY_LEFT_SUBTITLE, 72.0F, 0.42F, -0.08F,
                locked ? inkDimmed : inkViolet, packedLight);

        ResourceLocation sketchTex = (spell instanceof IAncientSpell ancient && ancient.getGrimoireSketchIcon() != null)
                ? ancient.getGrimoireSketchIcon()
                : spell.getSpellIconResource();
        float artH = PY_LEFT_ART_BOT - PY_LEFT_ART_TOP;
        float artW = artH * (384.0F / 480.0F);
        float artAlpha = (locked ? 0.30F : 0.99F) * inkAlpha;
        drawTexturedQuad(ps, bufferSource, sketchTex,
                -artW * 0.5F, PY_LEFT_ART_TOP, artW * 0.5F, PY_LEFT_ART_BOT,
                -0.07F, 1.0F, 0.94F, 0.98F, artAlpha, packedLight);

        if (locked) {
            drawTexturedQuad(ps, bufferSource, FORGEMASTER_CHAIN_LOCK, -50.0F, -70.5F, 50.0F, 70.5F, -0.14F,
                    1.0F, 0.88F, 0.94F, 0.98F * inkAlpha, packedLight);
        }
    }

    private void renderSpellRightPage(
            CursedAncientGrimoireEntity entity,
            AbstractSpell spell,
            boolean locked,
            boolean hoveredSpread,
            PoseStack ps,
            MultiBufferSource bufferSource,
            Font font,
            @Nullable Player player,
            int packedLight,
            float inkAlpha,
            int inkObsidian,
            int inkCrimson,
            int inkViolet,
            int inkDimmed,
            int inkLearned,
            int inkLocked) {
        boolean learned = player != null && AncientSpellHelper.isSpellLearned(player, spell);
        float holdProgress = AncientGrimoireClientInteract.getHoldProgress(entity.getId(), spell.getSpellId());

        // 1) Forbidden Rite Header Banner
        String rawHeader = (spell instanceof IAncientSpell ancient) ? ancient.getGrimoireRightHeader() : "FORBIDDEN RITE";
        Component headerComp = locked
                ? toAncientRunes(rawHeader, 17)
                : Component.literal(rawHeader).withStyle(UNCIAL_CLEAN);
        drawCenteredFit(ps, bufferSource, font, headerComp, 0.0F, PY_RIGHT_HEADER, 68.0F, 0.62F, -0.08F,
                locked ? inkDimmed : inkCrimson, packedLight);

        // 2) 3-Column Cursed Specification Strip (Mana | Cast | Cooldown)
        int manaCost = spell.getManaCost(1);
        int castTicks = spell.getCastTime(1);
        if (spell instanceof IAncientSpell ancient) {
            castTicks = ancient.getGrimoireDisplayCastTicks(castTicks);
        }
        String castStr = castTicks <= 0 ? "Instant" : formatCastSeconds(castTicks);
        String cdStr = AncientSpellHelper.formatCooldownDuration(RealClockCooldownManager.getCooldownDurationMs(spell));
        String manaStr = AncientSpellHelper.formatCompactNumber(manaCost) + " MP";

        String col1 = locked ? toAncientRunesString(manaStr, 41) : manaStr;
        String col2 = locked ? toAncientRunesString(castStr, 53) : castStr;
        String col3 = locked ? toAncientRunesString(cdStr, 67) : cdStr;

        if (locked) {
            drawCenteredFit(ps, bufferSource, font, toAncientRunes(manaStr + " " + castStr + " " + cdStr, 71),
                    0.0F, PY_RIGHT_STATS, 74.0F, 0.50F, -0.08F, inkDimmed, packedLight);
        } else {
            drawCenteredFit(ps, bufferSource, font, Component.literal("MANA"), -25.0F, PY_RIGHT_STATS - 6.0F, 22.0F, 0.34F, -0.08F, inkViolet, packedLight);
            drawCenteredFit(ps, bufferSource, font, Component.literal(col1), -25.0F, PY_RIGHT_STATS + 2.5F, 24.0F, 0.50F, -0.08F, inkCrimson, packedLight);

            drawCenteredFit(ps, bufferSource, font, Component.literal("CAST"), 0.0F, PY_RIGHT_STATS - 6.0F, 22.0F, 0.34F, -0.08F, inkViolet, packedLight);
            drawCenteredFit(ps, bufferSource, font, Component.literal(col2), 0.0F, PY_RIGHT_STATS + 2.5F, 24.0F, 0.50F, -0.08F, inkObsidian, packedLight);

            drawCenteredFit(ps, bufferSource, font, Component.literal("CD"), 25.0F, PY_RIGHT_STATS - 6.0F, 22.0F, 0.34F, -0.08F, inkViolet, packedLight);
            drawCenteredFit(ps, bufferSource, font, Component.literal(col3), 25.0F, PY_RIGHT_STATS + 2.5F, 24.0F, 0.50F, -0.08F, inkObsidian, packedLight);
        }

        // 3) Description
        String guideKey = "spell." + spell.getSpellResource().getNamespace() + "." + spell.getSpellResource().getPath() + ".guide";
        Component rawDesc = Component.translatable(guideKey);
        Component descComp = locked
                ? toAncientRunes(rawDesc.getString(), 89)
                : Component.literal(rawDesc.getString()).withStyle(DESC_SERIF);
        drawWrappedCentered(ps, bufferSource, font, descComp, 0.0F, PY_RIGHT_DESC - 14.0F, 72.0F, 0.44F, 6, -0.08F,
                locked ? inkDimmed : inkObsidian, packedLight);

        // 4) Italic Lore Quote
        String loreKey = "spell." + spell.getSpellResource().getNamespace() + "." + spell.getSpellResource().getPath() + ".lore";
        Component rawLore = Component.translatable(loreKey);
        if (!rawLore.getString().equals(loreKey)) {
            Component loreComp = locked
                    ? toAncientRunes(rawLore.getString(), 113)
                    : Component.literal(rawLore.getString()).withStyle(LORE_ITALIC);
            drawWrappedCentered(ps, bufferSource, font, loreComp, 0.0F, PY_RIGHT_LORE - 6.0F, 68.0F, 0.40F, 3, -0.08F,
                    locked ? inkDimmed : inkViolet, packedLight);
        }

        // 5) Hold-to-Learn Crimson Progress Bar + Status Ribbon
        if (holdProgress > 0.01F && !locked && !learned) {
            float barW = 66.0F * holdProgress;
            drawColoredQuad(ps, bufferSource, -33.0F, PY_RIGHT_ACTION - 6.2F, -33.0F + barW, PY_RIGHT_ACTION + 6.2F,
                    -0.06F, 0.78F, 0.14F, 0.36F, 0.46F * inkAlpha, packedLight);
        } else if (hoveredSpread && !locked && !learned) {
            drawColoredQuad(ps, bufferSource, -33.0F, PY_RIGHT_ACTION - 6.0F, 33.0F, PY_RIGHT_ACTION + 6.0F,
                    -0.06F, 0.72F, 0.12F, 0.32F, 0.24F * inkAlpha, packedLight);
        }

        Component actionText;
        int actionColor;
        if (locked) {
            actionText = Component.literal("MASTER ALL CURSED SPELLS");
            actionColor = inkLocked;
        } else if (learned) {
            actionText = Component.literal("LEARNED");
            actionColor = inkLearned;
        } else {
            actionText = Component.literal("PRESS TO LEARN (5K MP)");
            actionColor = inkCrimson;
        }
        drawCenteredFit(ps, bufferSource, font, actionText, 0.0F, PY_RIGHT_ACTION, 66.0F, 0.48F, -0.09F, actionColor, packedLight);

        if (locked) {
            drawTexturedQuad(ps, bufferSource, FORGEMASTER_CHAIN_LOCK, -50.0F, -70.5F, 50.0F, 70.5F, -0.14F,
                    1.0F, 0.88F, 0.94F, 0.98F * inkAlpha, packedLight);
        }
    }

    private static String formatCastSeconds(int ticks) {
        int totalSec = Math.max(1, Math.round(ticks / 20.0F));
        if (totalSec >= 60) {
            int mins = totalSec / 60;
            int rem = totalSec % 60;
            return rem == 0 ? (mins + "m") : (mins + "m " + rem + "s");
        }
        return totalSec + "s";
    }

    private static String toAncientRunesString(String input, int seed) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isWhitespace(c)) {
                sb.append(' ');
            } else if (Character.isLetterOrDigit(c)) {
                int idx = Math.abs((c * 31 + i * 17 + seed * 13)) % 26;
                sb.append((char) ('a' + idx));
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private static Component toAncientRunes(String input, int seed) {
        return Component.literal(toAncientRunesString(input, seed)).withStyle(Style.EMPTY.withFont(ANCIENT_RUNE_FONT));
    }

    private void drawCenteredFit(
            PoseStack ps, MultiBufferSource bufferSource, Font font, Component text,
            float cx, float cy, float maxWidth, float baseScale, float z, int color, int packedLight) {
        int rawW = Math.max(1, font.width(text));
        float scale = Math.min(baseScale, maxWidth / rawW);
        ps.pushPose();
        ps.translate(cx, cy - (4.0F * scale), z);
        ps.scale(scale, scale, 1.0F);
        font.drawInBatch(text, -rawW * 0.5F, 0.0F, color, false, ps.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, packedLight);
        ps.popPose();
    }

    private void drawWrappedCentered(
            PoseStack ps, MultiBufferSource bufferSource, Font font, Component text,
            float cx, float topY, float maxWidth, float scale, int maxLines, float z, int color, int packedLight) {
        int wrapPx = Math.max(24, Math.round(maxWidth / scale));
        List<FormattedCharSequence> lines = font.split(text, wrapPx);
        int count = Math.min(lines.size(), maxLines);
        float lineStep = 9.5F * scale;
        for (int i = 0; i < count; i++) {
            FormattedCharSequence line = lines.get(i);
            int lw = font.width(line);
            ps.pushPose();
            ps.translate(cx, topY + i * lineStep, z);
            ps.scale(scale, scale, 1.0F);
            font.drawInBatch(line, -lw * 0.5F, 0.0F, color, false, ps.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, packedLight);
            ps.popPose();
        }
    }

    private void drawTexturedQuad(
            PoseStack ps, MultiBufferSource bufferSource, ResourceLocation tex,
            float x0, float y0, float x1, float y1, float z,
            float r, float g, float b, float a, int packedLight) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(tex));
        Matrix4f pose = ps.last().pose();
        Matrix3f normal = ps.last().normal();
        vc.vertex(pose, x0, y0, z).color(r, g, b, a).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(pose, x0, y1, z).color(r, g, b, a).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(pose, x1, y1, z).color(r, g, b, a).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(pose, x1, y0, z).color(r, g, b, a).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0.0F, 0.0F, -1.0F).endVertex();
    }

    private void drawColoredQuad(
            PoseStack ps, MultiBufferSource bufferSource,
            float x0, float y0, float x1, float y1, float z,
            float r, float g, float b, float a, int packedLight) {
        drawTexturedQuad(ps, bufferSource, WHITE_PIXEL, x0, y0, x1, y1, z, r, g, b, a, packedLight);
    }
}
