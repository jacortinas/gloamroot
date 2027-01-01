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
	public void aBroomsedgeFillsOneChestAfterAnother(GameTestHelper helper) {
		run("a-broomsedge-fills-one-chest-after-another", helper);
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

	@GameTest(maxTicks = 400, padding = 32)
	public void aCasterDrinksFromAPool(GameTestHelper helper) {
		run("a-caster-drinks-from-a-pool", helper);
	}

	@GameTest(maxTicks = 500, padding = 32)
	public void aBurstWatersAFlower(GameTestHelper helper) {
		run("a-burst-waters-a-flower", helper);
	}

	@GameTest(maxTicks = 400, padding = 32)
	public void aForkthornFeedsFour(GameTestHelper helper) {
		run("a-forkthorn-feeds-four", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void aForkthornTurns(GameTestHelper helper) {
		run("a-forkthorn-turns", helper);
	}

	@GameTest(maxTicks = 320, padding = 32)
	public void forkthornsDoNotBicker(GameTestHelper helper) {
		run("forkthorns-do-not-bicker", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void everyoneMayTakeWhatLiesThere(GameTestHelper helper) {
		run("everyone-may-take-what-lies-there", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void fireComesBeforeTheBroom(GameTestHelper helper) {
		run("fire-comes-before-the-broom", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aBroomsedgeReadsFrames(GameTestHelper helper) {
		run("a-broomsedge-reads-frames", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aBroomsedgeReachesFurtherOnMana(GameTestHelper helper) {
		run("a-broomsedge-reaches-further-on-mana", helper);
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

	@GameTest(maxTicks = 150, padding = 32)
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

	@GameTest(maxTicks = 200, padding = 32)
	public void aShotFliesPastFlowers(GameTestHelper helper) {
		run("a-shot-flies-past-flowers", helper);
	}

	@GameTest(maxTicks = 60, padding = 32)
	public void aPoolTellsAComparator(GameTestHelper helper) {
		run("a-pool-tells-a-comparator", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void aHopperDrainsAPool(GameTestHelper helper) {
		run("a-hopper-drains-a-pool", helper);
	}

	@GameTest(maxTicks = 400, padding = 32)
	public void saplingsBecomeTrees(GameTestHelper helper) {
		run("saplings-become-trees", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void redstoneStopsARainbell(GameTestHelper helper) {
		run("redstone-stops-a-rainbell", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void aCrateDropsStraightDown(GameTestHelper helper) {
		run("a-crate-drops-straight-down", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void aBlockedCrateWaits(GameTestHelper helper) {
		run("a-blocked-crate-waits", helper);
	}

	@GameTest(maxTicks = 320, padding = 32)
	public void redstoneSparesWhatACrateDrops(GameTestHelper helper) {
		run("redstone-spares-what-a-crate-drops", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void aCrateKeepsWhatItHolds(GameTestHelper helper) {
		run("a-crate-keeps-what-it-holds", helper);
	}

	@GameTest(maxTicks = 850, padding = 32)
	public void theOldFarmRuns(GameTestHelper helper) {
		run("the-old-farm-runs", helper);
	}

	@GameTest(maxTicks = 12000, padding = 32)
	public void theOldTreeFarmRuns(GameTestHelper helper) {
		run("the-old-tree-farm-runs", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aBiteCutsAndFliesOn(GameTestHelper helper) {
		run("a-bite-cuts-and-flies-on", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void aBiteRunsDry(GameTestHelper helper) {
		run("a-bite-runs-dry", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void someThingsAreTooHardToBite(GameTestHelper helper) {
		run("some-things-are-too-hard-to-bite", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void aCasterWearsWhatItIsGiven(GameTestHelper helper) {
		run("a-caster-wears-what-it-is-given", helper);
	}

	@GameTest(maxTicks = 130, padding = 32)
	public void aFoxglovePlantsOnItsOwnKindOfGround(GameTestHelper helper) {
		run("a-foxglove-plants-on-its-own-kind-of-ground", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aFoxgloveMindsFramesAndRedstone(GameTestHelper helper) {
		run("a-foxglove-minds-frames-and-redstone", helper);
	}

	@GameTest(maxTicks = 200, padding = 32)
	public void aFoxgloveCanLookClosely(GameTestHelper helper) {
		run("a-foxglove-can-look-closely", helper);
	}

	@GameTest(maxTicks = 300, padding = 32)
	public void aBiteMindsWhoseLandItIs(GameTestHelper helper) {
		run("a-bite-minds-whose-land-it-is", helper);
	}

	@GameTest(maxTicks = 100, padding = 32)
	public void aShotIsItsFirstOwners(GameTestHelper helper) {
		run("a-shot-is-its-first-owners", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void aClaimedGardenIsOnlyItsOwners(GameTestHelper helper) {
		run("a-claimed-garden-is-only-its-owners", helper);
	}

	@GameTest(maxTicks = 400, padding = 32)
	public void aFoxgloveMindsWhoseLandItIs(GameTestHelper helper) {
		run("a-foxglove-minds-whose-land-it-is", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void visitorsChangeNothing(GameTestHelper helper) {
		run("visitors-change-nothing", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void oldNamesStillWork(GameTestHelper helper) {
		run("old-names-still-work", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void aCasterTellsWhichWayABurstCame(GameTestHelper helper) {
		run("a-caster-tells-which-way-a-burst-came", helper);
	}

	@GameTest(maxTicks = 150, padding = 32)
	public void whatAnotherModHoldsStaysPut(GameTestHelper helper) {
		run("what-another-mod-holds-stays-put", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void nothingButTheCanopyGrowsInTheAllbough(GameTestHelper helper) {
		run("nothing-but-the-canopy-grows-in-the-allbough", helper);
	}

	@GameTest(maxTicks = 20, padding = 32)
	public void otherModsKnowOurMaterials(GameTestHelper helper) {
		run("other-mods-know-our-materials", helper);
	}
}
