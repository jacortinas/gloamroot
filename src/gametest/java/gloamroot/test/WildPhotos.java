package gloamroot.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import gloamroot.shell.Clj;

/** Looks for the wild plants in an ordinary world. The search is in gloamroot.wild-photos. */
@SuppressWarnings("UnstableApiUsage")
public final class WildPhotos implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Clj.fn("gloamroot.wild-photos", "shoot").invoke(context);
	}
}
