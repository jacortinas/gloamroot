package wildbloom.shell;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;

/** A coloured mote. The velocity sent with it is its whole journey, not a speed. */
public final class Wisp {
	public static final ParticleType<ColorParticleOption> TYPE =
			FabricParticleTypes.complex(ColorParticleOption::codec, ColorParticleOption::streamCodec);

	private Wisp() {
	}
}
