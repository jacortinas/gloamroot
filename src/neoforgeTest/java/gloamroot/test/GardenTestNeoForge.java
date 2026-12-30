package gloamroot.test;

import net.minecraft.core.registries.Registries;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import gloamroot.shell.Clj;

/** Hands gloamroot.garden-test to NeoForge, which takes tests from a registry and not from annotated methods. */
@Mod("gloamroot_test")
public final class GardenTestNeoForge {
	public GardenTestNeoForge(IEventBus bus) {
		bus.addListener(RegisterEvent.class, event -> {
			if (event.getRegistryKey().equals(Registries.TEST_FUNCTION)) {
				Clj.fn("gloamroot.garden-test-neoforge", "register-functions!").invoke();
			}
		});
		bus.addListener(RegisterGameTestsEvent.class, event ->
				Clj.fn("gloamroot.garden-test-neoforge", "register-tests!").invoke(event));
	}
}
