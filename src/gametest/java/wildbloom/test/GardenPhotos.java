package wildbloom.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import wildbloom.shell.Clj;

/** Plays the real client and takes pictures. The scene is in wildbloom.garden-photos. */
@SuppressWarnings("UnstableApiUsage")
public final class GardenPhotos implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Clj.fn("wildbloom.garden-photos", "shoot").invoke(context);
	}
}
