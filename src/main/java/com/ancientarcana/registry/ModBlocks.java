package com.ancientarcana.registry;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.block.CursedDomainBarrierBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, AncientArcana.MOD_ID);

    public static final RegistryObject<Block> CURSED_DOMAIN_FLOOR = BLOCKS.register(
            "cursed_domain_floor",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.DEEPSLATE)
                    .noLootTable()
                    .isValidSpawn((state, level, pos, type) -> false))
    );

    public static final RegistryObject<Block> CURSED_DOMAIN_BARRIER = BLOCKS.register(
            "cursed_domain_barrier",
            () -> new CursedDomainBarrierBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(-1.0F, 3600000.0F)
                    .noOcclusion()
                    .noLootTable()
                    .isValidSpawn((state, level, pos, type) -> false))
    );

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
    }
}
