package gloamroot.shell;

import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;

public final class GloamrootMod implements ModInitializer {
	@Override
	public void onInitialize() {
		long start = System.nanoTime();
		Clj.fn("gloamroot.core", "init").invoke();
		LoggerFactory.getLogger("gloamroot").info("Clojure started and loaded in {} ms", (System.nanoTime() - start) / 1_000_000);
	}
}
