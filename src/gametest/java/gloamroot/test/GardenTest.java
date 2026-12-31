package gloamroot.test;

import net.minecraft.gametest.framework.GameTestHelper;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import gloamroot.shell.Clj;

/** Minecraft finds tests by annotated Java method. The tests themselves are in gloamroot.garden-test. */
public final class GardenTest {
	private static void run(String name, GameTestHelper helper) {
		Clj.fn("gloamroot.garden-test", name).invoke(helper);
	}

	@GameTest(maxTicks = 500, padding = 32)
	public void fuelBecomesMana(GameTestHelper helper) {
		run("fuel-becomes-mana", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void lavaKeepsItsBucket(GameTestHelper helper) {
		run("lava-keeps-its-bucket", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aWallHoldsFire(GameTestHelper helper) {
		run("a-wall-holds-fire", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aLateWallStopsTheBurst(GameTestHelper helper) {
		run("a-late-wall-stops-the-burst", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void distanceCostsMana(GameTestHelper helper) {
		run("distance-costs-mana", helper);
	}

	@GameTest(maxTicks = 400, padding = 32)
	public void castersPassItOn(GameTestHelper helper) {
		run("casters-pass-it-on", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aFullPoolIsLeftAlone(GameTestHelper helper) {
		run("a-full-pool-is-left-alone", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aimingIsCheap(GameTestHelper helper) {
		run("aiming-is-cheap", helper);
	}

	@GameTest(maxTicks = 400, padding = 32)
	public void manaBecomesGrowth(GameTestHelper helper) {
		run("mana-becomes-growth", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void dryPoolGrowsNothing(GameTestHelper helper) {
		run("dry-pool-grows-nothing", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void ironBecomesDewsteel(GameTestHelper helper) {
		run("iron-becomes-dewsteel", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aPoorPoolChangesNothing(GameTestHelper helper) {
		run("a-poor-pool-changes-nothing", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void changestoneChangesMore(GameTestHelper helper) {
		run("changestone-changes-more", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void supperBecomesMana(GameTestHelper helper) {
		run("supper-becomes-mana", helper);
	}

	@GameTest(maxTicks = 330, padding = 32)
	public void supperIsChoosy(GameTestHelper helper) {
		run("supper-is-choosy", helper);
	}

	@GameTest(maxTicks = 400, padding = 32)
	public void theHearthCooksWithoutFuel(GameTestHelper helper) {
		run("the-hearth-cooks-without-fuel", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aColdHearthCostsNothing(GameTestHelper helper) {
		run("a-cold-hearth-costs-nothing", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void infusionsMakeSense(GameTestHelper helper) {
		run("infusions-make-sense", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void hoppersFeedAPool(GameTestHelper helper) {
		run("hoppers-feed-a-pool", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aPoolRefusesWhatItCannotChange(GameTestHelper helper) {
		run("a-pool-refuses-what-it-cannot-change", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aHeapHoldsThePoolUp(GameTestHelper helper) {
		run("a-heap-holds-the-pool-up", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void aPackCanAddInfusions(GameTestHelper helper) {
		run("a-pack-can-add-infusions", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void aPoolKeepsWhatItHolds(GameTestHelper helper) {
		run("a-pool-keeps-what-it-holds", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void pipesFeedAPool(GameTestHelper helper) {
		run("pipes-feed-a-pool", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aPoolSpitsOutWhatItNoLongerChanges(GameTestHelper helper) {
		run("a-pool-spits-out-what-it-no-longer-changes", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aBroomsedgeSweepsUp(GameTestHelper helper) {
		run("a-broomsedge-sweeps-up", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aBroomsedgeSorts(GameTestHelper helper) {
		run("a-broomsedge-sorts", helper);
	}

	@GameTest(maxTicks = 120, padding = 32)
	public void aBroomsedgeLosesNothing(GameTestHelper helper) {
		run("a-broomsedge-loses-nothing", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void aBroomsedgeEmptiesAPool(GameTestHelper helper) {
		run("a-broomsedge-empties-a-pool", helper);
	}

	@GameTest(maxTicks = 120, padding = 32)
	public void aBroomsedgeRobsNoPool(GameTestHelper helper) {
		run("a-broomsedge-robs-no-pool", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void recipesCraft(GameTestHelper helper) {
		run("recipes-craft", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void blocksDropThemselves(GameTestHelper helper) {
		run("blocks-drop-themselves", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void flowersKnowTheirSoil(GameTestHelper helper) {
		run("flowers-know-their-soil", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void boneMealNowAndThen(GameTestHelper helper) {
		run("bone-meal-now-and-then", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void flowersSpreadAndStop(GameTestHelper helper) {
		run("flowers-spread-and-stop", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void greyrootGrowsBack(GameTestHelper helper) {
		run("greyroot-grows-back", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void wildThingsAreToldWhereToGrow(GameTestHelper helper) {
		run("wild-things-are-told-where-to-grow", helper);
	}

	@GameTest(maxTicks = 500, padding = 32)
	public void copperMakesAWeakGarden(GameTestHelper helper) {
		run("copper-makes-a-weak-garden", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void copperCannotMakeDewsteel(GameTestHelper helper) {
		run("copper-cannot-make-dewsteel", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void copperGreensAndIsKept(GameTestHelper helper) {
		run("copper-greens-and-is-kept", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void copperKeepsItsAgeInTheHand(GameTestHelper helper) {
		run("copper-keeps-its-age-in-the-hand", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void memorySurvivesSaving(GameTestHelper helper) {
		run("memory-survives-saving", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aCasterNobodyAimed(GameTestHelper helper) {
		run("a-caster-nobody-aimed", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aSpoiledSaveDoesNoHarm(GameTestHelper helper) {
		run("a-spoiled-save-does-no-harm", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void rulesReloadLive(GameTestHelper helper) {
		run("rules-reload-live", helper);
	}
}
