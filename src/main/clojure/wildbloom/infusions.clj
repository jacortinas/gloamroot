(ns wildbloom.infusions
  "What a Stillpool turns things into, and for how much mana. Add a line, reload, done.
  Nothing here may be made from something else here, or it would change again where it lies.")

(def plain
  "In any pool."
  {"minecraft:iron_ingot"  {:makes "wildbloom:dewsteel_ingot" :mana 3000}
   "minecraft:ender_pearl" {:makes "wildbloom:dewpearl"       :mana 6000}})

(def over-changestone
  "Only with a Changestone under the pool."
  {"minecraft:cobblestone"   {:makes "minecraft:sand"           :mana 50}
   "minecraft:soul_sand"     {:makes "minecraft:soul_soil"      :mana 120}
   "minecraft:flint"         {:makes "minecraft:gunpowder"      :mana 200}
   "minecraft:redstone"      {:makes "minecraft:glowstone_dust" :mana 300}
   "minecraft:blue_orchid"   {:makes "minecraft:allium"         :mana 400}
   "minecraft:rotten_flesh"  {:makes "minecraft:leather"        :mana 600}
   "minecraft:cactus"        {:makes "minecraft:slime_ball"     :mana 1200}
   "minecraft:blaze_rod"     {:makes "minecraft:nether_wart"    :mana 4000}
   "minecraft:writable_book" {:makes "minecraft:name_tag"       :mana 6000}})

(defn infusion
  "What a pool makes of an item, given the block under the pool, or nil."
  [item under]
  (or (when (= under "wildbloom:changestone") (over-changestone item))
      (plain item)))
