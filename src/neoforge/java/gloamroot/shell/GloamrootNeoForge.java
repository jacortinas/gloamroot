package gloamroot.shell;

import net.minecraft.core.registries.Registries;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod("gloamroot")
public final class GloamrootNeoForge {
	public GloamrootNeoForge(IEventBus bus) {
		// NeoForge opens every registry before it asks for the first of them, blocks, and closes them all after the last.
		// So everything is registered in one go here, as it is on Fabric.
		bus.addListener(RegisterEvent.class, event -> {
			if (event.getRegistryKey().equals(Registries.BLOCK)) {
				Clj.call("gloamroot.core", "init");
			}
		});
	}
}
