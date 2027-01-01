package gloamroot.shell;

import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Jade makes one of these, so nothing here is loaded without it. */
@WailaPlugin
public final class JadeLines implements IWailaPlugin {
	@Override
	public void register(IWailaCommonRegistration registration) {
		Clj.fn("gloamroot.jade", "register!").invoke(registration);
	}

	@Override
	public void registerClient(IWailaClientRegistration registration) {
		Clj.fn("gloamroot.client.jade", "register!").invoke(registration);
	}
}
