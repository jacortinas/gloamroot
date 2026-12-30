package wildbloom.shell.client;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.WritableRegistry;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;

import wildbloom.shell.Clj;
import wildbloom.shell.LivingBlockEntity;
import wildbloom.shell.Wisp;

public final class WildbloomClient implements ClientModInitializer {
	@Override
	@SuppressWarnings("unchecked")
	public void onInitializeClient() {
		ParticleProviderRegistry.getInstance().register(Wisp.TYPE, sprites ->
				(colour, level, x, y, z, dx, dy, dz, random) ->
						new WispParticle(level, x, y, z, dx, dy, dz, sprites.get(random), colour));

		BlockEntityRenderers.register(
				(WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
				LivingBlockEntity.type, context -> new LivingRenderer());

		Clj.fn("wildbloom.client.sky", "register!").invoke();
	}
}
