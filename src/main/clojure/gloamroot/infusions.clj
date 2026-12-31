(ns gloamroot.infusions
  "Finds what a pool turns something into, and for how much mana. The recipes are data, which a data pack can add to or change:
  ours are in data/gloamroot/recipe/infusion. None of ours may make what another of ours changes, or it would change again
  where it lies."
  (:import (net.minecraft.server.level ServerLevel)
           (net.minecraft.world.item ItemStack)
           (net.minecraft.world.item.crafting RecipeHolder)
           (gloamroot.shell Infusion Infusion$Place)))

(set! *warn-on-reflection* true)

(defn- find-one [^ServerLevel level stack under]
  (when-let [^RecipeHolder found (.orElse (.getRecipeFor (.recipeAccess level) Infusion/TYPE (Infusion$Place. stack under) level) nil)]
    (let [^Infusion recipe (.value found)
          makes (.create (.result recipe))]
      ;; Empty if a pack asks for more than would stack.
      (when-not (.isEmpty makes)
        {:makes makes :price (.mana recipe)}))))

(defn infusion
  "What a pool makes of one item of a stack, given the block state under the pool, as {:makes stack :price mana}, or nil.
  A recipe for the block beneath goes before one for any pool."
  [level ^ItemStack stack under]
  (or (find-one level stack under) (find-one level stack nil)))
