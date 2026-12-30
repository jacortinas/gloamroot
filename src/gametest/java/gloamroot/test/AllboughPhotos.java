package gloamroot.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import gloamroot.shell.Clj;

/** Visits the Allbough in the real client. The visit is in gloamroot.allbough-photos. */
@SuppressWarnings("UnstableApiUsage")
public final class AllboughPhotos implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Clj.fn("gloamroot.allbough-photos", "shoot").invoke(context);
	}
}
