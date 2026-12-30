package wildbloom.shell;

import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;

public final class WildbloomMod implements ModInitializer {
	@Override
	public void onInitialize() {
		long start = System.nanoTime();
		Clj.fn("wildbloom.core", "init").invoke();
		LoggerFactory.getLogger("wildbloom").info("Clojure started and loaded in {} ms", (System.nanoTime() - start) / 1_000_000);
	}
}
