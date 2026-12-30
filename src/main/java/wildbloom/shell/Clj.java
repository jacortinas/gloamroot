package wildbloom.shell;

import clojure.java.api.Clojure;
import clojure.lang.IFn;

/** The one door from Java into Clojure. Vars are looked up by name, so re-evaluating one takes effect at once. */
public final class Clj {
	private static final IFn REQUIRE = Clojure.var("clojure.core", "require");

	private Clj() {
	}

	public static IFn fn(String namespace, String name) {
		REQUIRE.invoke(Clojure.read(namespace));
		return Clojure.var(namespace, name);
	}
}
