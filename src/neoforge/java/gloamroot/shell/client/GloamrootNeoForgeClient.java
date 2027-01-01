package gloamroot.shell.client;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

import gloamroot.shell.Clj;
import gloamroot.shell.LivingBlockEntity;
import gloamroot.shell.Wisp;

/** The game finds a renderer or a particle by the name of the thing it draws, so each is registered under that name. */
@Mod(value = "gloamroot", dist = Dist.CLIENT)
public final class GloamrootNeoForgeClient {
	public GloamrootNeoForgeClient(IEventBus bus) {
		bus.addListener(RegisterEvent.class, event -> {
			event.register(ClientRegistries.PARTICLE_PROVIDER, BuiltInRegistries.PARTICLE_TYPE.getKey(Wisp.TYPE), () ->
					ParticleResources.instantiateSpriteParticleRegistration(Wisp.TYPE, sprites ->
							(colour, level, x, y, z, dx, dy, dz, random) ->
									new WispParticle(level, x, y, z, dx, dy, dz, sprites.get(random), colour)));

			event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(LivingBlockEntity.type), () ->
					(BlockEntityRendererProvider<LivingBlockEntity, LivingRenderState>) LivingRenderer::new);

			if (event.getRegistryKey().equals(ClientRegistries.BLOCK_ENTITY_RENDERER)) {
				Clj.call("gloamroot.client.sky", "register!");
				Clj.call("gloamroot.client.recipes", "register!");
			}
		});
	}
}
