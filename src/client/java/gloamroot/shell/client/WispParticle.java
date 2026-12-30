package gloamroot.shell.client;

import clojure.lang.IFn;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.util.Mth;

import gloamroot.shell.Clj;

/** Asks gloamroot.client.wisp/flight where to be, how big and how bright, once per tick. */
public final class WispParticle extends SingleQuadParticle {
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final IFn LIFETIME = Clj.fn("gloamroot.client.wisp", "lifetime");
	private static final IFn FLIGHT = Clj.fn("gloamroot.client.wisp", "flight");

	private final double[] start;
	private final double[] journey;
	private final double seed;
	private float lastSize;

	WispParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
			TextureAtlasSprite sprite, ColorParticleOption colour) {
		super(level, x, y, z, sprite);
		start = new double[] {x, y, z};
		journey = new double[] {dx, dy, dz};
		seed = random.nextDouble();
		hasPhysics = false;
		lifetime = ((Number) LIFETIME.invoke(journey, seed)).intValue();
		setColor(colour.getRed(), colour.getGreen(), colour.getBlue());
		quadSize = 0;
		alpha = 0;
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		lastSize = quadSize;

		if (age++ >= lifetime) {
			remove();
			return;
		}

		double[] now = (double[]) FLIGHT.invoke(start, journey, (double) age / lifetime, seed);
		setPos(now[0], now[1], now[2]);
		quadSize = (float) now[3];
		alpha = (float) Math.clamp(now[4], 0.0, 1.0);
	}

	@Override
	public float getQuadSize(float partialTick) {
		return Mth.lerp(partialTick, lastSize, quadSize);
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return FULL_BRIGHT;
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}
}
