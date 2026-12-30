package wildbloom.shell.client;

import clojure.lang.IFn;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import wildbloom.shell.Clj;
import wildbloom.shell.LivingBlockEntity;

/** Copies the block's map into the render state, then lets Clojure draw from that copy. */
public final class LivingRenderer implements BlockEntityRenderer<LivingBlockEntity, LivingRenderState> {
	private static final IFn DRAW = Clj.fn("wildbloom.client.render", "draw");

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
