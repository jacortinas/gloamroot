package gloamroot.shell;

import clojure.lang.IFn;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Every Gloamroot block. What it does is decided in Clojure by {@link #kindOf}. */
public class LivingBlock extends BaseEntityBlock {
	private static final IFn PLACED = Clj.fn("gloamroot.world", "placed");
	private static final IFn SIGNAL = Clj.fn("gloamroot.world", "signal");

	/** Which way it looks. Only blocks with a front, such as the Supperbell, draw it. */
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

	private final Object kind;
	private final VoxelShape shape;
	private final boolean rooted;
	private final boolean holdsItems;

	public LivingBlock(Properties properties, Object kind, VoxelShape shape, boolean rooted, boolean holdsItems) {
		super(properties);
		this.kind = kind;
		this.shape = shape;
		this.rooted = rooted;
		this.holdsItems = holdsItems;
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
	}

	public Object kindOf(BlockState state) {
		return kind;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	/** It looks at whoever plants it. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shape;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		return !rooted || level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction side, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return canSurvive(state, level, pos)
				? super.updateShape(state, level, ticks, pos, side, neighborPos, neighbor, random)
				: Blocks.AIR.defaultBlockState();
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		PLACED.invoke(level, pos, placer);
	}

	/** Pools tell a comparator how full they are. */
	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return holdsItems;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof LivingBlockEntity self ? ((Number) SIGNAL.invoke(self)).intValue() : 0;
	}

	@Override
	public LivingBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return holdsItems ? new PoolBlockEntity(pos, state) : new LivingBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		return createTickerHelper(type, LivingBlockEntity.type, LivingBlockEntity::tick);
	}
}
