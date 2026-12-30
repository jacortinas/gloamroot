package gloamroot.shell;

import java.util.function.Supplier;

import clojure.java.api.Clojure;
import clojure.lang.IFn;

/** The one door from Java into Clojure. Vars are looked up by name, so re-evaluating one takes effect at once. */
public final class Clj {
	private static final IFn REQUIRE = Clojure.var("clojure.core", "require");

	private Clj() {
	}

	public static IFn fn(String namespace, String name) {
		return atHome(() -> {
			REQUIRE.invoke(Clojure.read(namespace));
			return Clojure.var(namespace, name);
		});
	}

	/** Calls something that may itself load more Clojure, as a mod's first steps do. */
	public static Object call(String namespace, String name) {
		return atHome(() -> fn(namespace, name).invoke());
	}

	/** Clojure finds code and classes through the thread's class loader. Some of NeoForge's threads bring one that cannot see the game. */
	private static <T> T atHome(Supplier<T> work) {
		Thread thread = Thread.currentThread();
		ClassLoader theirs = thread.getContextClassLoader();
		thread.setContextClassLoader(Clj.class.getClassLoader());

		try {
			return work.get();
		} finally {
			thread.setContextClassLoader(theirs);
		}
	}
}
