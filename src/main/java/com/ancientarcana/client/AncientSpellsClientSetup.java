package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.client.gui.ForgemasterScreen;
import com.ancientarcana.client.renderer.AegisSealCircleRenderer;
import com.ancientarcana.client.renderer.AncientGrimoireRenderer;
import com.ancientarcana.client.renderer.AnotherWorldCircleRenderer;
import com.ancientarcana.client.renderer.AnotherWorldGateRenderer;
import com.ancientarcana.client.renderer.CauldronRitualResultRenderer;
import com.ancientarcana.client.renderer.ContractCircleRenderer;
import com.ancientarcana.client.renderer.CursedAncientGrimoireRenderer;
import com.ancientarcana.client.renderer.CursedWizardRenderer;
import com.ancientarcana.client.renderer.DisintegrationCircleRenderer;
import com.ancientarcana.client.renderer.DivineJudgementCircleRenderer;
import com.ancientarcana.client.renderer.EldritchManuscriptRenderer;
import com.ancientarcana.client.renderer.VeilbreakerZoneRenderer;
import com.ancientarcana.registry.ModEntities;
import com.ancientarcana.registry.ModMenuTypes;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class AncientSpellsClientSetup {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() ->
                MenuScreens.register(ModMenuTypes.FORGEMASTER_MENU.get(), ForgemasterScreen::new)
        );
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.DISINTEGRATION_CIRCLE.get(), DisintegrationCircleRenderer::new);
        event.registerEntityRenderer(ModEntities.DIVINE_JUDGEMENT_CIRCLE.get(), DivineJudgementCircleRenderer::new);
        event.registerEntityRenderer(ModEntities.VEILBREAKER_ZONE.get(), VeilbreakerZoneRenderer::new);
        event.registerEntityRenderer(ModEntities.CAULDRON_RITUAL_RESULT.get(), CauldronRitualResultRenderer::new);
        event.registerEntityRenderer(ModEntities.CURSED_WIZARD.get(), CursedWizardRenderer::new);
        event.registerEntityRenderer(ModEntities.ANCIENT_GRIMOIRE.get(), AncientGrimoireRenderer::new);
        event.registerEntityRenderer(ModEntities.CURSED_ANCIENT_GRIMOIRE.get(), CursedAncientGrimoireRenderer::new);
        event.registerEntityRenderer(ModEntities.ELDRITCH_MANUSCRIPT.get(), EldritchManuscriptRenderer::new);
        event.registerEntityRenderer(ModEntities.ANOTHER_WORLD_CIRCLE.get(), AnotherWorldCircleRenderer::new);
        event.registerEntityRenderer(ModEntities.ANOTHER_WORLD_GATE.get(), AnotherWorldGateRenderer::new);
        event.registerEntityRenderer(ModEntities.AEGIS_SEAL_CIRCLE.get(), AegisSealCircleRenderer::new);
        event.registerEntityRenderer(ModEntities.CONTRACT_CIRCLE.get(), ContractCircleRenderer::new);
    }
}
