package gloamroot.shell.client;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.resources.Identifier;

import gloamroot.shell.Clj;

/** JEI makes one of these, so nothing here is loaded without it. */
@JeiPlugin
public final class JeiPages implements IModPlugin {
	private static final String PAGES = "gloamroot.client.jei";

	@Override
	public Identifier getPluginUid() {
		return Identifier.fromNamespaceAndPath("gloamroot", "pages");
	}

	@Override
	public void registerCategories(IRecipeCategoryRegistration registration) {
		Clj.fn(PAGES, "categories!").invoke(registration);
	}

	@Override
	public void registerRecipes(IRecipeRegistration registration) {
		Clj.fn(PAGES, "pages!").invoke(registration);
	}

	@Override
	public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
		Clj.fn(PAGES, "stations!").invoke(registration);
	}

	@Override
	public void onRuntimeAvailable(IJeiRuntime runtime) {
		Clj.fn(PAGES, "started!").invoke(runtime);
	}

	@Override
	public void onRuntimeUnavailable() {
		Clj.fn(PAGES, "stopped!").invoke();
	}
}
