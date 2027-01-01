package gloamroot.shell;

import clojure.lang.IFn;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.ticks.ContainerSingleItem;

/** One slot, which empties itself into the world each tick. Nothing can be taken out of it any other way. */
public final class HollowCrateBlockEntity extends BlockEntity implements WorldlyContainer, ContainerSingleItem.BlockContainerSingleItem {
	/** Set by gloamroot.registry once the block exists. */
	public static BlockEntityType<HollowCrateBlockEntity> type;

	private static final IFn TICK = Clj.fn("gloamroot.crate", "tick");
	private static final int[] SLOTS = {0};

	private ItemStack stack = ItemStack.EMPTY;

	public HollowCrateBlockEntity(BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public static void tick(Level level, BlockPos pos, BlockState state, HollowCrateBlockEntity self) {
		if (!self.stack.isEmpty()) TICK.invoke(level, pos, self);
	}

	@Override
	public ItemStack getTheItem() {
		return stack;
	}

	@Override
	public void setTheItem(ItemStack next) {
		stack = next;
	}

	@Override
	public BlockEntity getContainerBlockEntity() {
		return this;
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return SLOTS;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack item, @Nullable Direction side) {
		return true;
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack item, Direction side) {
		return false;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!stack.isEmpty()) output.store("item", ItemStack.CODEC, stack);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		stack = input.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
	}
}
