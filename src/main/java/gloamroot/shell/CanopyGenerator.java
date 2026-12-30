package gloamroot.shell;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

import clojure.lang.IDeref;
import clojure.lang.IFn;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Grows the Allbough, a chunk at a time. The shape of it is in gloamroot.canopy; gloamroot.allbough lays the blocks. */
public final class CanopyGenerator extends ChunkGenerator {
	public static final MapCodec<CanopyGenerator> CODEC =
			BiomeSource.CODEC.fieldOf("biome_source").xmap(CanopyGenerator::new, ChunkGenerator::getBiomeSource);
	private static final IFn FILL = Clj.fn("gloamroot.allbough", "fill!");
	private static final int MIN_Y = number("min-y");
	private static final int HEIGHT = number("height");

	private static int number(String name) {
		return ((Number) ((IDeref) Clj.fn("gloamroot.canopy", name)).deref()).intValue();
	}

	public CanopyGenerator(BiomeSource biomes) {
		super(biomes);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
			StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		FILL.invoke(chunk, random.seed());
		return CompletableFuture.completedFuture(chunk);
	}

	/** Only structures ask for this, and there are none here. */
	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heights, RandomState random) {
		return new NoiseColumn(heights.getMinY(), heights.getHeight());
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> out, RandomState random, BlockPos pos, SamplerContext context) {
	}

	@Override
	public int getMinY() {
		return MIN_Y;
	}

	@Override
	public int getGenDepth() {
		return HEIGHT;
	}

	@Override
	public int getSeaLevel() {
		return MIN_Y;
	}
}
