package gloamroot.shell.client;

import java.util.List;

import clojure.lang.IFn;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import gloamroot.shell.Clj;
import gloamroot.shell.LivingBlockEntity;
import gloamroot.shell.PoolBlockEntity;

/** Copies the block's map into the render state, then lets Clojure draw from that copy. */
public final class LivingRenderer implements BlockEntityRenderer<LivingBlockEntity, LivingRenderState> {
	private static final IFn DRAW = Clj.fn("gloamroot.client.render", "draw");
	private static final IFn STUDIED = Clj.fn("gloamroot.client.render", "studied?");
	private static final IFn SWEPT = Clj.fn("gloamroot.client.render", "swept");

	private final ItemModelResolver models;

	public LivingRenderer(BlockEntityRendererProvider.Context context) {
		models = context.itemModelResolver();
	}

	@Override
	public LivingRenderState createRenderState() {
		return new LivingRenderState();
	}

	@Override
	public void extractRenderState(LivingBlockEntity entity, LivingRenderState state, float partialTick, Vec3 camera,
			ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, camera, crumbling);
		state.kind = entity.kind();
		state.data = entity.data();
		state.time = entity.getLevel() == null ? 0 : entity.getLevel().getGameTime() + partialTick;

		state.studied = (boolean) STUDIED.invoke(entity);

		ItemStack waiting = entity instanceof PoolBlockEntity pool ? pool.getItem(PoolBlockEntity.IN) : ItemStack.EMPTY;
		models.updateForTopItem(state.in, waiting, ItemDisplayContext.GROUND, entity.getLevel(), null, 0);

		List<?> swept = (List<?>) SWEPT.invoke(entity, state.time);
		state.swept = swept == null ? List.of() : swept.stream().map(stack -> {
			ItemStackRenderState item = new ItemStackRenderState();
			models.updateForTopItem(item, (ItemStack) stack, ItemDisplayContext.GROUND, entity.getLevel(), null, 0);
			return item;
		}).toList();
	}

	@Override
	public void submit(LivingRenderState state, PoseStack poses, SubmitNodeCollector queue, CameraRenderState camera) {
		DRAW.invoke(state, poses, queue, camera);
	}

	/** A burst can be in view while the block that fired it is not. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}
}
