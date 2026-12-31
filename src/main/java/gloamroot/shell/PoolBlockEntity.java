package gloamroot.shell;

import clojure.lang.IFn;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A pool also has a slot, where hoppers and pipes put what it is to change. Nothing comes out that way: what it makes, it throws out. */
public final class PoolBlockEntity extends LivingBlockEntity implements WorldlyContainer {
	public static final int IN = 0;

	private static final IFn TAKES = Clj.fn("gloamroot.world", "takes?");
	private static final int[] SLOTS = {IN};

	private final NonNullList<ItemStack> slots = NonNullList.withSize(SLOTS.length, ItemStack.EMPTY);

	public PoolBlockEntity(BlockPos pos, BlockState state) {
		super(pos, state);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return (boolean) TAKES.invoke(this, stack);
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return SLOTS;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return false;
	}

	@Override
	public int getContainerSize() {
		return slots.size();
	}

	@Override
	public boolean isEmpty() {
		return slots.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return slots.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack taken = ContainerHelper.removeItem(slots, slot, count);
		if (!taken.isEmpty()) setChanged();
		return taken;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(slots, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		setItem(slot, stack, false);
	}

	/** NeoForge's pipes call this, perhaps only to try, and say {@link #setChanged} themselves if they mean it. Fabric has no such method. */
	public void setItem(int slot, ItemStack stack, boolean trying) {
		slots.set(slot, stack);
		stack.limitSize(getMaxStackSize(stack));
		if (!trying) setChanged();
	}

	@Override
	public void clearContent() {
		slots.clear();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	/** What is in a pool can be seen. */
	@Override
	public void setChanged() {
		super.setChanged();
		show();
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, slots);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		slots.clear();
		ContainerHelper.loadAllItems(input, slots);
	}
}
