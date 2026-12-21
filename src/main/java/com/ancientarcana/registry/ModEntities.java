package com.ancientarcana.registry;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.AegisSealCircleEntity;
import com.ancientarcana.entity.AncientGrimoireEntity;
import com.ancientarcana.entity.AnotherWorldCircleEntity;
import com.ancientarcana.entity.AnotherWorldGateEntity;
import com.ancientarcana.entity.CauldronRitualResultEntity;
import com.ancientarcana.entity.ContractCircleEntity;
import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import com.ancientarcana.entity.CursedWizardEntity;
import com.ancientarcana.entity.DisintegrationCircleEntity;
import com.ancientarcana.entity.DivineJudgementCircleEntity;
import com.ancientarcana.entity.EldritchManuscriptEntity;
import com.ancientarcana.entity.VeilbreakerZoneEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, AncientArcana.MOD_ID);

    public static final RegistryObject<EntityType<DisintegrationCircleEntity>> DISINTEGRATION_CIRCLE =
            ENTITIES.register("disintegration_circle", () ->
                    EntityType.Builder.<DisintegrationCircleEntity>of(DisintegrationCircleEntity::new, MobCategory.MISC)
                            .sized(5.0F, 0.2F)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .fireImmune()
                            .build(AncientArcana.id("disintegration_circle").toString())
            );

    public static final RegistryObject<EntityType<DivineJudgementCircleEntity>> DIVINE_JUDGEMENT_CIRCLE =
            ENTITIES.register("divine_judgement_circle", () ->
                    EntityType.Builder.<DivineJudgementCircleEntity>of(DivineJudgementCircleEntity::new, MobCategory.MISC)
                            .sized(16.0F, 0.2F)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .fireImmune()
                            .build(AncientArcana.id("divine_judgement_circle").toString())
            );

    public static final RegistryObject<EntityType<VeilbreakerZoneEntity>> VEILBREAKER_ZONE =
            ENTITIES.register("veilbreaker_zone", () ->
                    EntityType.Builder.<VeilbreakerZoneEntity>of(VeilbreakerZoneEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(128)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("veilbreaker_zone").toString())
            );

    public static final RegistryObject<EntityType<CauldronRitualResultEntity>> CAULDRON_RITUAL_RESULT =
            ENTITIES.register("cauldron_ritual_result", () ->
                    EntityType.Builder.<CauldronRitualResultEntity>of(CauldronRitualResultEntity::new, MobCategory.MISC)
                            .sized(0.65F, 0.75F)
                            .clientTrackingRange(64)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("cauldron_ritual_result").toString())
            );

    public static final RegistryObject<EntityType<CursedWizardEntity>> CURSED_WIZARD =
            ENTITIES.register("cursed_wizard", () ->
                    EntityType.Builder.<CursedWizardEntity>of(CursedWizardEntity::new, MobCategory.MONSTER)
                            .sized(0.7F, 2.05F)
                            .clientTrackingRange(64)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("cursed_wizard").toString())
            );

    public static final RegistryObject<EntityType<AncientGrimoireEntity>> ANCIENT_GRIMOIRE =
            ENTITIES.register("ancient_grimoire", () ->
                    EntityType.Builder.<AncientGrimoireEntity>of(AncientGrimoireEntity::new, MobCategory.MISC)
                            .sized(0.95F, 0.85F)
                            .clientTrackingRange(48)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("ancient_grimoire").toString())
            );

    public static final RegistryObject<EntityType<CursedAncientGrimoireEntity>> CURSED_ANCIENT_GRIMOIRE =
            ENTITIES.register("cursed_ancient_grimoire", () ->
                    EntityType.Builder.<CursedAncientGrimoireEntity>of(CursedAncientGrimoireEntity::new, MobCategory.MISC)
                            .sized(1.05F, 0.95F)
                            .clientTrackingRange(48)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("cursed_ancient_grimoire").toString())
            );

    public static final RegistryObject<EntityType<EldritchManuscriptEntity>> ELDRITCH_MANUSCRIPT =
            ENTITIES.register("eldritch_manuscript", () ->
                    EntityType.Builder.<EldritchManuscriptEntity>of(EldritchManuscriptEntity::new, MobCategory.MISC)
                            .sized(0.85F, 1.25F)
                            .clientTrackingRange(48)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("eldritch_manuscript").toString())
            );

    public static final RegistryObject<EntityType<AnotherWorldCircleEntity>> ANOTHER_WORLD_CIRCLE =
            ENTITIES.register("another_world_circle", () ->
                    EntityType.Builder.<AnotherWorldCircleEntity>of(AnotherWorldCircleEntity::new, MobCategory.MISC)
                            .sized(12.0F, 0.4F)
                            .clientTrackingRange(160)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("another_world_circle").toString())
            );

    public static final RegistryObject<EntityType<AnotherWorldGateEntity>> ANOTHER_WORLD_GATE =
            ENTITIES.register("another_world_gate", () ->
                    EntityType.Builder.<AnotherWorldGateEntity>of(AnotherWorldGateEntity::new, MobCategory.MISC)
                            .sized(9.0F, 10.5F)
                            .clientTrackingRange(160)
                            .updateInterval(2)
                            .fireImmune()
                            .build(AncientArcana.id("another_world_gate").toString())
            );

    public static final RegistryObject<EntityType<AegisSealCircleEntity>> AEGIS_SEAL_CIRCLE =
            ENTITIES.register("aegis_seal_circle", () ->
                    EntityType.Builder.<AegisSealCircleEntity>of(AegisSealCircleEntity::new, MobCategory.MISC)
                            .sized(4.0F, 0.25F)
                            .clientTrackingRange(96)
                            .updateInterval(1)
                            .fireImmune()
                            .build(AncientArcana.id("aegis_seal_circle").toString())
            );

    public static final RegistryObject<EntityType<ContractCircleEntity>> CONTRACT_CIRCLE =
            ENTITIES.register("contract_circle", () ->
                    EntityType.Builder.<ContractCircleEntity>of(ContractCircleEntity::new, MobCategory.MISC)
                            .sized(4.25F, 0.25F)
                            .clientTrackingRange(96)
                            .updateInterval(1)
                            .fireImmune()
                            .build(AncientArcana.id("contract_circle").toString())
            );

    public static void register(IEventBus eventBus) {
        ENTITIES.register(eventBus);
    }
}
