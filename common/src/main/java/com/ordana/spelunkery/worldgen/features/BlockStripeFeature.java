package com.ordana.spelunkery.worldgen.features;

import com.mojang.serialization.Codec;
import com.ordana.spelunkery.configs.CommonConfigs;
import com.ordana.spelunkery.worldgen.feature_configs.BlockStripeFeatureConfig;
import com.ordana.spelunkery.worldgen.feature_configs.util.FastNoiseLite;
import com.ordana.spelunkery.worldgen.feature_configs.util.StoneEntry;
import com.ordana.spelunkery.worldgen.feature_configs.util.StonePattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import java.util.List;

public class BlockStripeFeature extends Feature<BlockStripeFeatureConfig> {

    private static final long RANDOM_MULTIPLIER = 0x5DEECE66DL;
    private static final long RANDOM_ADDEND = 0xBL;
    private static final long RANDOM_MASK = (1L << 48) - 1;
    private static final float RANDOM_FLOAT_DIVISOR = 1 << 24;

    public BlockStripeFeature(Codec<BlockStripeFeatureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<BlockStripeFeatureConfig> context) {
        if (!CommonConfigs.STONE_STRIPE_FEATURES.get()) return false;

        BlockStripeFeatureConfig config = context.config();
        BlockPos originPos = context.origin();
        WorldGenLevel worldGenLevel = context.level();
        ChunkGenerator chunkGenerator = context.chunkGenerator();
        ChunkAccess cachedChunk = worldGenLevel.getChunk(originPos);
        FastNoiseLite cellNoise = new FastNoiseLite();

        cellNoise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
        cellNoise.SetCellularReturnType(FastNoiseLite.CellularReturnType.CellValue);
        cellNoise.SetDomainWarpType(FastNoiseLite.DomainWarpType.OpenSimplex2);
        cellNoise.SetRotationType3D(FastNoiseLite.RotationType3D.ImproveXZPlanes);
        cellNoise.SetFrequency(0.01F);
        cellNoise.SetFractalOctaves(1);

        FastNoiseLite cellBufferNoise = new FastNoiseLite();
        cellBufferNoise.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
        cellBufferNoise.SetCellularReturnType(FastNoiseLite.CellularReturnType.Distance2Div);
        cellBufferNoise.SetDomainWarpType(FastNoiseLite.DomainWarpType.OpenSimplex2);
        cellBufferNoise.SetRotationType3D(FastNoiseLite.RotationType3D.ImproveXZPlanes);
        cellBufferNoise.SetFrequency(0.01F);
        cellBufferNoise.SetFractalOctaves(1);

        FastNoiseLite noise = new FastNoiseLite();
        noise.SetDomainWarpType(FastNoiseLite.DomainWarpType.OpenSimplex2);
        noise.SetRotationType3D(FastNoiseLite.RotationType3D.ImproveXZPlanes);
        noise.SetFrequency(0.03F);
        noise.SetDomainWarpAmp(1.5F);

        FastNoiseLite.Vector3 domainWarpedVector = new FastNoiseLite.Vector3(0, 0, 0);

        noise.SetFractalOctaves(1);
        var getX = (originPos.getX() & ~15);
        var getZ = (originPos.getZ() & ~15);
        int minimumY = chunkGenerator.getMinY();
        int minimumQuartY = QuartPos.fromBlock(minimumY);
        int quartHeight = QuartPos.fromBlock(minimumY + chunkGenerator.getGenDepth() - 1) - minimumQuartY + 1;
        int baseQuartX = QuartPos.fromBlock(getX);
        int baseQuartZ = QuartPos.fromBlock(getZ);
        boolean useBiomeFilter = config.useBiomeFilter && config.biomes != null;
        byte[] biomeMatches = useBiomeFilter ? new byte[16 * quartHeight] : null;
        boolean useSecondTarget = config.useSecondTarget && config.secondTarget != null && config.secondTargetPlacer != null;
        BlockPos.MutableBlockPos currentPos = new BlockPos.MutableBlockPos();

        for (int x = getX; x < getX + 16; x++) {
            int localQuartX = QuartPos.fromBlock(x) - baseQuartX;
            for (int z = getZ; z < getZ + 16; z++) {
                int localQuartZ = QuartPos.fromBlock(z) - baseQuartZ;
                int biomeColumnBase = (localQuartX * 4 + localQuartZ) * quartHeight;
                int maximumY = worldGenLevel.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - config.surfaceOffset;
                int startY = minimumY;
                if (config.useHeightFilter) {
                    int surfaceY = cachedChunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                    startY = Math.max(startY, surfaceY - config.bottomOffset + 1);
                }

                for (int y = startY; y < maximumY; y++) {
                    currentPos.set(x, y, z);

                    if (useBiomeFilter) {
                        int localQuartY = QuartPos.fromBlock(y) - minimumQuartY;
                        int biomeIndex = biomeColumnBase + localQuartY;
                        byte biomeMatch = biomeMatches[biomeIndex];
                        if (biomeMatch == 0) {
                            boolean matches = config.biomes.contains(cachedChunk.getNoiseBiome(
                                    QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z)));
                            biomeMatch = (byte) (matches ? 2 : 1);
                            biomeMatches[biomeIndex] = biomeMatch;
                        }
                        if (biomeMatch == 1) continue;
                    }

                    BlockState currentState = cachedChunk.getBlockState(currentPos);
                    boolean isTarget1 = currentState.is(config.firstTarget);
                    boolean isTarget2 = useSecondTarget && currentState.is(config.secondTarget);
                    if (!isTarget1 && !isTarget2) continue;

                    domainWarpedVector.x = x;
                    domainWarpedVector.y = y;
                    domainWarpedVector.z = z;
                    noise.DomainWarp(domainWarpedVector);
                    float cellValue = cellNoise.GetNoise(domainWarpedVector.x, domainWarpedVector.y, domainWarpedVector.z);
                    cellValue = (cellValue * 0.5F + 0.5F);
                    int stoneIndex = Mth.floor((cellValue) * config.firstTargetPlacer.size());

                    List<StoneEntry> patternList = isTarget1 ? config.firstTargetPlacer : config.secondTargetPlacer;
                    StoneEntry stoneEntry = null;
                    if (stoneIndex >= 0 && stoneIndex < patternList.size()) {
                        stoneEntry = patternList.get(stoneIndex);
                        if (!stoneEntry.getStonePattern().hasAnyPlacement()) continue;
                    }

                    long patchSeed = (long) (cellValue * 1000000.0F);
                    if (firstRandomFloat(patchSeed) < config.blankPatchChance ||
                            cellBufferNoise.GetNoise(domainWarpedVector.x, domainWarpedVector.y, domainWarpedVector.z) > -0.1) continue;

                    if (stoneEntry == null) stoneEntry = patternList.get(stoneIndex);
                    StonePattern stonePattern = stoneEntry.getStonePattern();
                    int placement = stonePattern.getPlacement(currentPos);
                    if (placement == StonePattern.PLACE_PRIMARY) {
                        worldGenLevel.setBlock(currentPos, stoneEntry.getPrimaryStoneState(worldGenLevel, currentPos), Block.UPDATE_CLIENTS);
                    } else if (placement == StonePattern.PLACE_SECONDARY) {
                        worldGenLevel.setBlock(currentPos, stoneEntry.getSecondaryStoneState(worldGenLevel, currentPos), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        return false;
    }

    static float firstRandomFloat(long seed) {
        long scrambledSeed = (seed ^ RANDOM_MULTIPLIER) & RANDOM_MASK;
        long nextSeed = (scrambledSeed * RANDOM_MULTIPLIER + RANDOM_ADDEND) & RANDOM_MASK;
        return (nextSeed >>> 24) / RANDOM_FLOAT_DIVISOR;
    }
}
