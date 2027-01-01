package gloamroot.shell;

import java.util.Objects;

import org.slf4j.LoggerFactory;

import clojure.lang.IFn;
import clojure.lang.PersistentArrayMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Holds one immutable Clojure map, saves it as EDN, and hands each tick to Clojure. */
public class LivingBlockEntity extends BlockEntity {
	/** Set by gloamroot.registry once the blocks exist. */
	public static BlockEntityType<LivingBlockEntity> type;

	private static final IFn TICK = Clj.fn("gloamroot.world", "tick");
	private static final IFn LEAVE = Clj.fn("gloamroot.world", "leave-behind");
	private static final IFn WRITE = Clj.fn("gloamroot.data", "write");
	private static final IFn READ = Clj.fn("gloamroot.data", "read");

	private Object data = PersistentArrayMap.EMPTY;
	/** Whether players nearby still see it as it was. */
	private boolean stale;

	public LivingBlockEntity(BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public Object kind() {
		return ((LivingBlock) getBlockState().getBlock()).kindOf(getBlockState());
	}

	public Object data() {
		return data;
	}

	/** @param sync whether players nearby need to see the change */
	public void remember(Object next, boolean sync) {
		if (!Objects.equals(data, next)) {
			data = next;
			stale = true;
			setChanged();
		}

		if (sync && stale) show();
	}

	/** Sends it to the players nearby. */
	protected void show() {
		stale = false;

		if (level != null && !level.isClientSide()) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	public static void tick(Level level, BlockPos pos, BlockState state, LivingBlockEntity self) {
		TICK.invoke(level, pos, self);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level != null) LEAVE.invoke(level, pos, this);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putString("data", (String) WRITE.invoke(data));
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		data = READ.invoke(kind(), input.getStringOr("data", "{}"));

		if (data == null) {
			LoggerFactory.getLogger("gloamroot").warn("What {} at {} remembered makes no sense, so it starts afresh", kind(), worldPosition);
			data = PersistentArrayMap.EMPTY;
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
