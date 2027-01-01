(ns gloamroot.client.jei
  "Pages for the recipe viewer JEI: what a pool can change, and a few words on each thing. Loaded only if JEI is there."
  (:require [gloamroot.client.recipes :as recipes]
            [gloamroot.registry :as registry]
            [gloamroot.rules :as rules]
            [gloamroot.wild :as wild])
  (:import (java.util List)
           (mezz.jei.api.gui.builder IIngredientAcceptor IRecipeLayoutBuilder IRecipeSlotBuilder)
           (mezz.jei.api.gui.placement HorizontalAlignment)
           (mezz.jei.api.gui.widgets IRecipeExtrasBuilder)
           (mezz.jei.api.recipe IRecipeManager RecipeIngredientRole)
           (mezz.jei.api.recipe.category IRecipeCategory)
           (mezz.jei.api.recipe.types IRecipeType)
           (mezz.jei.api.registration IRecipeCatalystRegistration IRecipeCategoryRegistration IRecipeRegistration)
           (mezz.jei.api.runtime IJeiRuntime)
           (net.minecraft.core Holder HolderSet)
           (net.minecraft.network.chat Component FormattedText)
           (net.minecraft.world.item.crafting RecipeHolder RecipeType)
           (net.minecraft.world.level ItemLike)
           (net.minecraft.world.level.block Block)
           (gloamroot.shell Infusion)))

(set! *warn-on-reflection* true)

(def ^:private kind-of-page (delay (IRecipeType/create ^RecipeType Infusion/TYPE)))

(defn- text ^Component [key & args] (Component/translatable key (object-array args)))

(defn- pools
  "The pools that could ever pay that much. Copper counts as green as it can get."
  [price]
  (for [[kind block] @registry/blocks
        :let [{:keys [role ages]} (rules/kinds kind)]
        :when (and (= :pool role) (some #(<= (long price) (rules/capacity %)) (or ages [kind])))]
    block))

(defn- recipe-of ^Infusion [holder] (.value ^RecipeHolder holder))

(defn- show-all! [^IIngredientAcceptor slot things] (doseq [thing things] (.add slot ^ItemLike thing)))

(def ^:private width 120)
(def ^:private height 54)

(defn- category [^IRecipeCategoryRegistration registration]
  (let [icon (.createDrawableItemLike (.getGuiHelper (.getJeiHelpers registration)) (@registry/blocks :stillpool))]
    (reify IRecipeCategory
      (getRecipeType [_] @kind-of-page)
      (getTitle [_] (text "gui.gloamroot.infusion"))
      (getWidth [_] (int width))
      (getHeight [_] (int height))
      (getIcon [_] icon)
      (setRecipe [_ builder holder _focuses]
        (let [^IRecipeLayoutBuilder builder builder
              recipe (recipe-of holder)
              under  (.orElse (.under recipe) nil)
              slot   (fn ^IRecipeSlotBuilder [role x y]
                       (.setStandardSlotBackground (.addSlot builder ^RecipeIngredientRole role (int x) (int y))))]
          (.add ^IIngredientAcceptor (slot RecipeIngredientRole/INPUT 4 12) (.ingredient recipe))
          (.add ^IIngredientAcceptor (slot RecipeIngredientRole/OUTPUT 100 12) (.result recipe))
          (show-all! (slot RecipeIngredientRole/CRAFTING_STATION 52 (if under 3 12)) (pools (.mana recipe)))
          (when under
            (show-all! (slot RecipeIngredientRole/CRAFTING_STATION 52 21)
                       (map #(.value ^Holder %) (iterator-seq (.iterator ^HolderSet under)))))))
      (createRecipeExtras [_ builder holder _focuses]
        (let [^IRecipeExtrasBuilder builder builder]
          (.setPosition (.addRecipeArrowWidget builder) 25 12)
          (.setPosition (.addRecipeArrowWidget builder) 73 12)
          (-> (.addText builder ^FormattedText (text "gui.gloamroot.mana" (format "%,d" (.mana (recipe-of holder)))) (int width) (int 10))
              (.setPosition 0 43)
              (.setTextAlignment HorizontalAlignment/CENTER)
              (.setColor (unchecked-int 0xFF2C6E86))))))))

(defonce ^{:private true :doc "JEI while it runs, and the recipes it has been given."} running (atom nil))
(defonce ^:private given (atom []))

(defn- catch-up!
  "The server's recipes can come after JEI has started, or change while it runs."
  [now]
  (when-let [^IJeiRuntime jei @running]
    (let [^IRecipeManager manager (.getRecipeManager jei)
          before @given
          gone   (remove (set now) before)
          new    (remove (set before) now)]
      (reset! given (vec now))
      (when (seq gone) (.hideRecipes manager @kind-of-page ^java.util.Collection (vec gone)))
      (when (seq new) (.addRecipes manager @kind-of-page ^List (vec new))))))

(defn categories! [^IRecipeCategoryRegistration registration]
  (.addRecipeCategories registration (into-array IRecipeCategory [(category registration)])))

(defn pages! [^IRecipeRegistration registration]
  (reset! given @recipes/infusions)
  (.addRecipes registration @kind-of-page ^List @given)
  (doseq [[path thing] (concat (map (fn [[kind block]] [(name kind) block]) @registry/blocks)
                               (select-keys @registry/items (concat (keys wild/flowers) ["greyroot" "changestone" "hollow_crate" "dowsing_twig"])))]
    (.addIngredientInfo registration ^ItemLike thing
                        ^"[Lnet.minecraft.network.chat.Component;" (into-array Component [(text (str "info.gloamroot." path))]))))

(defn stations! [^IRecipeCatalystRegistration registration]
  (.addCraftingStation registration ^IRecipeType @kind-of-page ^"[Lnet.minecraft.world.level.ItemLike;" (into-array ItemLike (pools 1))))

(defn started! [jei]
  (reset! running jei)
  (add-watch recipes/infusions ::jei (fn [_ _ _ now] (catch-up! now)))
  (catch-up! @recipes/infusions))

(defn open! "Turns JEI to our page. For the tests, and the REPL." []
  (when-let [^IJeiRuntime jei @running]
    (.showTypes (.getRecipesGui jei) [@kind-of-page])))

(defn stopped! [] (reset! running nil))
