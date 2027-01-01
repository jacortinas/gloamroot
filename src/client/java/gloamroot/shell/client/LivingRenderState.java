package gloamroot.shell.client;

import java.util.List;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

public final class LivingRenderState extends BlockEntityRenderState {
	public Object kind;
	public Object data;
	public double time;
	/** Whether to show how far it reaches. */
	public boolean studied;
	/** What a pool is to change. Empty for anything else. */
	public final ItemStackRenderState in = new ItemStackRenderState();
	/** What a Broomsedge has just swept up. */
	public List<ItemStackRenderState> swept = List.of();
}
