package gloamroot.shell;

import clojure.lang.IFn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A flower that grows by itself and slowly spreads. How is decided in gloamroot.wild. */
public final class WildFlower extends FlowerBlock implements BonemealableBlock {
	private static final IFn SPREAD = Clj.fn("gloamroot.wild", "spread!");
	private static final IFn SPROUT = Clj.fn("gloamroot.wild", "sprout!");
	private static final IFn ROOM = Clj.fn("gloamroot.wild", "room?");
	private static final IFn TAKES = Clj.fn("gloamroot.wild", "takes?");

	private final TagKey<Block> soil;

	/** @param seconds how long a stew with this flower in it lasts */
	public WildFlower(Holder<MobEffect> stew, float seconds, TagKey<Block> soil, Properties properties) {
		super(stew, seconds, properties);
		this.soil = soil;
	}

	@Override
	protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
		return state.is(soil);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		SPREAD.invoke(level, pos, state);
	}

	@Override
	public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, BonemealSource source) {
		return (Boolean) ROOM.invoke(level, pos, state);
	}

	@Override
	public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state, BonemealSource source) {
		return (Boolean) TAKES.invoke(random.nextDouble());
	}

	@Override
	public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state, BonemealSource source) {
		SPROUT.invoke(level, pos, state);
	}
}
