package gloamroot.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import gloamroot.shell.Clj;

/** Plays the real client and takes pictures. The scene is in gloamroot.garden-photos. */
@SuppressWarnings("UnstableApiUsage")
public final class GardenPhotos implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Clj.fn("gloamroot.garden-photos", "shoot").invoke(context);
	}
}
