package gloamroot.shell.client;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.WritableRegistry;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;

import gloamroot.shell.Clj;
import gloamroot.shell.LivingBlockEntity;
import gloamroot.shell.Wisp;

public final class GloamrootClient implements ClientModInitializer {
	@Override
	@SuppressWarnings("unchecked")
	public void onInitializeClient() {
		ParticleProviderRegistry.getInstance().register(Wisp.TYPE, sprites ->
				(colour, level, x, y, z, dx, dy, dz, random) ->
						new WispParticle(level, x, y, z, dx, dy, dz, sprites.get(random), colour));

		BlockEntityRenderers.register(
				(WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
				LivingBlockEntity.type, LivingRenderer::new);

		Clj.call("gloamroot.client.sky", "register!");
		Clj.call("gloamroot.client.recipes", "register!");
	}
}
