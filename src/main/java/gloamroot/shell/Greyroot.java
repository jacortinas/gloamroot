package gloamroot.shell;

import java.util.Map;

import clojure.lang.IFn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A root that sticks out of a hillside. Snapped off, it leaves a stump, which grows again. */
public final class Greyroot extends Block {
	private static final IFn REGROW = Clj.fn("gloamroot.wild", "regrow!");

	/** Away from the hill. */
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	public static final BooleanProperty GROWN = BooleanProperty.create("grown");

	/** The stump is stubborn, so that whoever holds the button down a moment too long does not lose it. */
	private static final float STUMP = 0.04f;

	private static final Map<Direction, VoxelShape> LONG = Map.of(
			Direction.NORTH, Block.box(4, 3, 3, 12, 13, 16), Direction.SOUTH, Block.box(4, 3, 0, 12, 13, 13),
			Direction.WEST, Block.box(3, 3, 4, 16, 13, 12), Direction.EAST, Block.box(0, 3, 4, 13, 13, 12));
	private static final Map<Direction, VoxelShape> SHORT = Map.of(
			Direction.NORTH, Block.box(5, 5, 12, 11, 12, 16), Direction.SOUTH, Block.box(5, 5, 0, 11, 12, 4),
			Direction.WEST, Block.box(12, 5, 5, 16, 12, 11), Direction.EAST, Block.box(0, 5, 5, 4, 12, 11));

	public Greyroot(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(GROWN, true));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, GROWN);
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
		return (state.getValue(GROWN) ? LONG : SHORT).get(state.getValue(FACING));
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction out = state.getValue(FACING);
		BlockPos hill = pos.relative(out.getOpposite());
		return level.getBlockState(hill).isFaceSturdy(level, hill, out);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction side, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return canSurvive(state, level, pos)
				? super.updateShape(state, level, ticks, pos, side, neighborPos, neighbor, random)
				: Blocks.AIR.defaultBlockState();
	}

	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return super.getDestroyProgress(state, player, level, pos) * (state.getValue(GROWN) ? 1 : STUMP);
	}

	@Override
	public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
		if (state.getValue(GROWN)) {
			level.setBlock(pos, state.setValue(GROWN, false), UPDATE_ALL);
		}
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return !state.getValue(GROWN);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		REGROW.invoke(level, pos, state);
	}

	/** The block has no item of its own: what you hold is what you snapped off, and it cannot be planted. */
	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean withData) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(BuiltInRegistries.BLOCK.getKey(this)));
	}
}
