package com.ancientarcana.world;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Dynamically discovers ALL vanilla & modded ore blocks registered in Forge (Tags.Blocks.ORES + *_ore fallback)
 * and populates balanced underground veins in the stone (-22..-46) and deepslate (-47..-62) strata
 * of the Superflat Another World dimension (grass at Y = -18, zero caves, zero trees).
 */
public final class AnotherWorldOrePopulator {
    private static List<BlockState> cachedStoneOres = null;
    private static List<BlockState> cachedDeepslateOres = null;

    private AnotherWorldOrePopulator() {
    }

    private static synchronized void ensureOreCache() {
        if (cachedStoneOres != null && cachedDeepslateOres != null) {
            return;
        }
        List<BlockState> stone = new ArrayList<>();
        List<BlockState> deep = new ArrayList<>();

        for (Block block : ForgeRegistries.BLOCKS.getValues()) {
            if (block == null || block == Blocks.AIR || block instanceof EntityBlock) {
                continue;
            }
            ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
            if (key == null) continue;
            String path = key.getPath();
            boolean isOre = block.defaultBlockState().is(Tags.Blocks.ORES)
                    || path.endsWith("_ore")
                    || path.startsWith("ore_");
            if (!isOre) continue;
            // Skip Nether & End specific ores so the Overworld-like sanctuary stays thematic
            if (path.contains("nether_") || path.contains("end_") || path.contains("ancient_debris")) {
                continue;
            }
            BlockState state = block.defaultBlockState();
            if (path.contains("deepslate")) {
                deep.add(state);
            } else {
                stone.add(state);
            }
        }

        if (stone.isEmpty()) {
            stone.add(Blocks.COAL_ORE.defaultBlockState());
            stone.add(Blocks.IRON_ORE.defaultBlockState());
            stone.add(Blocks.COPPER_ORE.defaultBlockState());
            stone.add(Blocks.GOLD_ORE.defaultBlockState());
            stone.add(Blocks.LAPIS_ORE.defaultBlockState());
            stone.add(Blocks.REDSTONE_ORE.defaultBlockState());
            stone.add(Blocks.DIAMOND_ORE.defaultBlockState());
            stone.add(Blocks.EMERALD_ORE.defaultBlockState());
        }
        if (deep.isEmpty()) {
            deep.add(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
            deep.add(Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState());
            deep.add(Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState());
            deep.add(Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState());
            deep.add(Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState());
            deep.add(Blocks.DEEPSLATE_EMERALD_ORE.defaultBlockState());
        }
        cachedStoneOres = stone;
        cachedDeepslateOres = deep;
    }

    /** Populates vanilla + modded ore clusters inside a newly loaded chunk of the Another World dimension. */
    public static void populateChunkOres(ServerLevel level, ChunkAccess chunk) {
        ensureOreCache();
        int chunkX = chunk.getPos().x;
        int chunkZ = chunk.getPos().z;
        long seed = level.getSeed() ^ (chunkX * 341873128712L) ^ (chunkZ * 132897987541L) ^ 0xA1C3E7L;
        RandomSource rng = RandomSource.create(seed);

        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;

        // 14 stone-layer veins (Y = -24 .. -45)
        for (int v = 0; v < 14; v++) {
            BlockState ore = cachedStoneOres.get(rng.nextInt(cachedStoneOres.size()));
            int cx = baseX + rng.nextInt(16);
            int cy = -45 + rng.nextInt(22);
            int cz = baseZ + rng.nextInt(16);
            placeVein(chunk, rng, cx, cy, cz, ore, Blocks.STONE, 4 + rng.nextInt(5));
        }

        // 12 deepslate-layer veins (Y = -47 .. -62)
        for (int v = 0; v < 12; v++) {
            BlockState ore = cachedDeepslateOres.get(rng.nextInt(cachedDeepslateOres.size()));
            int cx = baseX + rng.nextInt(16);
            int cy = -62 + rng.nextInt(16);
            int cz = baseZ + rng.nextInt(16);
            placeVein(chunk, rng, cx, cy, cz, ore, Blocks.DEEPSLATE, 3 + rng.nextInt(5));
        }
    }

    private static void placeVein(ChunkAccess chunk, RandomSource rng, int x, int y, int z, BlockState ore, Block host, int count) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < count; i++) {
            int cx = cursor.getX() & 15;
            int cz = cursor.getZ() & 15;
            BlockPos localPos = new BlockPos((chunk.getPos().x << 4) + cx, cursor.getY(), (chunk.getPos().z << 4) + cz);
            if (cursor.getY() >= -63 && cursor.getY() <= -23 && chunk.getBlockState(localPos).is(host)) {
                chunk.setBlockState(localPos, ore, false);
            }
            cursor.move(rng.nextInt(3) - 1, rng.nextInt(3) - 1, rng.nextInt(3) - 1);
        }
    }

    /** Clears & prepares a crisp flat 100x100 sanctuary plateau at Y = -18 around center in Another World. */
    public static void prepareSanctuaryCourtyard(ServerLevel dimLevel, BlockPos center) {
        int half = 14; // Polished stone courtyard immediately around the gate; surrounding 100x100 is flat grass
        int surfY = AnotherWorldDimensions.ANOTHER_WORLD_SURFACE_Y;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                pos.set(center.getX() + dx, surfY, center.getZ() + dz);
                if (Math.abs(dx) <= 10 && Math.abs(dz) <= 10) {
                    dimLevel.setBlock(pos, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
                } else {
                    dimLevel.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                }
                // Ensure clear air above the sanctuary platform
                for (int dy = 1; dy <= 18; dy++) {
                    pos.set(center.getX() + dx, surfY + dy, center.getZ() + dz);
                    if (!dimLevel.getBlockState(pos).isAir()) {
                        dimLevel.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }
}
