package gloamroot.shell;

import java.util.List;

import clojure.lang.IFn;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A living block of copper, which greens with age. At each age it is another kind. */
public final class CopperBlock extends LivingBlock {
	private static final IFn GREENS = Clj.fn("gloamroot.world", "green!");
	private static final IFn TOUCHED = Clj.fn("gloamroot.world", "touch-copper");

	public static final int OLDEST = 3;
	public static final IntegerProperty GREEN = IntegerProperty.create("green", 0, OLDEST);
	public static final BooleanProperty WAXED = BooleanProperty.create("waxed");

	private final List<?> kinds;

	public CopperBlock(Properties properties, List<?> kinds, VoxelShape shape, boolean holdsItems) {
		super(properties, kinds.getFirst(), shape, false, holdsItems);
		this.kinds = kinds;
		registerDefaultState(defaultBlockState().setValue(GREEN, 0).setValue(WAXED, false));
	}

	@Override
	public Object kindOf(BlockState state) {
		return kinds.get(state.getValue(GREEN));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(GREEN, WAXED);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(GREEN) < OLDEST && !state.getValue(WAXED);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		GREENS.invoke(state, level, pos);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit) {
		return TOUCHED.invoke(stack, state, level, pos, player, hand) instanceof InteractionResult done
				? done
				: super.useItemOn(stack, state, level, pos, player, hand, hit);
	}
}
