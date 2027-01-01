package gloamroot.shell;

import clojure.lang.IFn;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A crate with no bottom. What goes in falls out below, straight down. */
public final class HollowCrate extends BaseEntityBlock {
	private static final IFn GLINT = Clj.fn("gloamroot.crate", "glint");

	public HollowCrate(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new HollowCrateBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		return level.isClientSide() ? null
				: createTickerHelper(type, HollowCrateBlockEntity.type, HollowCrateBlockEntity::tick);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		GLINT.invoke(level, pos, random);
	}
}
