;; Every texture and block model in the mod, as code. Run: ./gradlew paint
(load-file "art/kit.clj")
(ns paint (:require [kit :refer :all]))

;; Barrowbloom: old stone, black iron, and flowers that remember something. It should pass for part of vanilla:
;; sixteen pixels a side, sixteen faces a block at most, muted colours. Magic is the only bright thing.

;; Strandcaster: a pinprick of the Allbough's sky, held in six strands of oak that run to a point of metal.
;; render.clj draws it from these, because it turns. One sheet for each metal.
(defn strands!
  "Four strips of wood side by side, each 4 x 14 with its open end at the bottom, and under them the four sides of the point.
  The strips: an inner strand's front and back half, then an outer one's. And the same thing for the pocket."
  [name metal]
  (let [oak  [0x2F2516 0x5A4629 0x7D6239 0x94764A]
        dusk [0x1C1926 0x2F2A3F 0x453D5A 0x574D70]
        wood (fn [strip x up]
               (let [back? (odd? strip)
                     skin  (if (and back? (> (+ up (* 2 (mod x 2))) 8)) dusk oak)]
                 (skin (cond (= 0 x) 2 (= 3 x) 0 (> (noise (+ 71 strip) x up) 0.72) 3 (> (noise (+ 81 strip) x up) 0.4) 2 :else 1))))
        tip  (fn [x up] (metal (let [c (mod x 5)] (cond (= 0 up) 0 (or (= 1 up) (= 0 c)) 2 (= 4 c) 0 (> (noise 91 x up) 0.75) 2 :else 1))))]
    (sheet! (str "block/" name) 32
            (fn [x y]
              (cond (and (< x 20) (< y 14) (< (mod x 5) 4)) (argb 255 (wood (quot x 5) (mod x 5) (- 13 y)))
                    (and (< x 20) (<= 16 y 23))             (argb 255 (tip x (- 23 y)))
                    :else 0)))
    (icon! name {\a (oak 0) \b (oak 1) \c (oak 2) \d (oak 3) \v (dusk 2) \u (dusk 1) \g (metal 0) \G (metal 1) \h (metal 2)
                 \n 0x0F111B \t 0x24504F \e 0x122A2C \l 0x24452F \p 0x33203A \s 0x8FA6AE}
           ".............gh."
           "...........dgGh."
           ".........cddgGg."
           "....bcccddcbgg.."
           "..bcddccdcb.bc.."
           ".bcb.tetdcbt.cb."
           ".cb.tnnpdcpnt.b."
           ".b.tllndccnpt.b."
           "ub.elndccnnsebc."
           "vu.tndccnsnntb.."
           "vvubdcbnnnnlb..."
           ".vvucbnnnllcb..."
           "..uvuteeetcb...."
           "...uvvuubcb....."
           "....uuvvub......"
           "................")))

(strands! "strandcaster" [0x8A5A1C 0xD09A34 0xF6D873])

(let [;; The edge and the leaves stay. What is in the sky moves: four pictures, two by two, each 14 wide in a square of 16.
      sky  ["....eett......" "..ettnnppp...." ".ettnnnpppprt." ".tllnnnnppprr." "ttlvlnnnnpprrt" "tllvnnnnnnnrrt" "tnllnnnnnnnnpt"
            "tnnnnnnnnnnnpt" "tsnnnnnnnnnnnt" ".tnnnnnnnnnnt." ".tppnnnnnnllt." "..tpppnsnlvlt." "...tpppnnllt.." ".....ttttt...."]
      ink  {\n 0x0F111B \t 0x122A2C \e 0x24504F \l 0x13261D \v 0x24452F \p 0x241A33 \r 0x33203A}
      star {0 0x8FA6AE 1 0x4A5B66}]
  (sheet! "effect/pinprick" 32
          (fn [x y]
            (let [frame (+ (quot x 16) (* 2 (quot y 16)))
                  [x y] [(mod x 16) (mod y 16)]
                  c     (get-in sky [y x])]
              (cond (and (> x 14) (> y 14))                 (argb 255 0xFFFFFF) ; a speck of plain white, for the lights
                    (or (nil? c) (= \. c))                  0
                    (or (= \s c) (#{[8 5] [6 8]} [x y]))    (argb 255 (star (mod (+ frame (if (= \s c) 1 0)) 2)))
                    :else                                   (argb 255 (ink c)))))))

(sheet! "effect/hoop" 19
        (fn [x y] (let [d (Math/hypot (- x 9) (- y 9))] (if (< 8.2 d 9.5) (argb 255 (if (< (mod (+ (* 3 x) (* 5 y)) 7) 5) 0xFFFFFF 0x8A8A8A)) 0))))

(let [green  {\a 0x26301C \b 0x39482A \c 0x55683A \t 0x8E7D58 \d 0x33491F \e 0x4C6B2C \f 0x6C8C3E}]

  ;; Emberbell: a coal kept in an oxblood bell, hung in a cage of thorns
  (let [cage (sprite! "emberbell_cage" green
                      ".......cc......."
                      ".....ccbbcc....."
                      "...tcb.bb.bct..."
                      "...cb..aa..bc..."
                      "..cb........bc.."
                      "..cb........bc.."
                      ".tcb........bct."
                      "..cb........bc.."
                      "..cb........bc.."
                      "..tcb......bct.."
                      "...cb......bc..."
                      "....cb....bc...."
                      ".ee..cb..bc..ee."
                      "edfe..cbbc..efde"
                      ".edfe..bb..efde."
                      "..eddeebbeedde..")
        bell (sprite! "emberbell_bell" {\p 0x33161F \q 0x57232C \r 0x7C3638 \g 0xA85A2A \G 0xDE9440}
                      ".G.G.G."
                      "GgGgGgG"
                      "pqqrqqp"
                      "pqrrrqp"
                      "pqqrrqp"
                      ".pqrqp."
                      ".pqrqp."
                      "..pqp..")
        hot  (sprite! "emberbell_bell_inside" {\p 0x4A1A18 \q 0x8C3A1C \r 0xC8662A \g 0xDE9440 \G 0xF2C060}
                      ".G.G.G."
                      "GgGgGgG"
                      "qrrgrrq"
                      "qrgggrq"
                      "pqrgrqp"
                      ".qrgrq."
                      ".pqrqp."
                      "..pqp..")
        coal (animated! "emberbell_coal" 4 4 6 (fn [x y i] (argb 255 (pal [0x9C2E14 0xD9641E 0xF0A63C 0xF8E0A0] (+ 0.15 (* 0.9 (noise (+ 3 i) x y)))))))]
    (model! "emberbell" (cross cage 0 0)
            (petals {:at [8 13.2 8] :r 1.1 :hangs true :tex bell :inside hot :tilt 164})
            (box [6 4 6] [4 4 4] {:all coal} :glow 15 :only #{:north :south :east :west})))

  ;; Rainbell: a silver star that fills with rain; its veins light after dark
  (let [blades (sprite! "rainbell_blades" (assoc green \c 0x5C7048)
                        "................" "................" "................" "................" "................"
                        ".f............f."
                        ".ef..........fe."
                        ".ee....cc....ee."
                        "..ee...cb...ee.."
                        "..dee..cb..eed.."
                        "...de..cb..ed..."
                        "...dee.cb.eed..."
                        "....de.cb.ed...."
                        "....deecbeed...."
                        ".....decbed....."
                        "......dabd......")
        star   (sprite! "rainbell_star" {\h 0x9DB6D6 \w 0xDCE8F0 \i 0x6E8FC2 \j 0x44609C}
                        "...h..."
                        "..hwh.."
                        "..hwi.."
                        ".hwwih."
                        ".hwjwi."
                        "hwwjwwi"
                        "hwijiwi"
                        ".hijih."
                        "..iji..")
        veins  (sprite! "rainbell_veins" {\v 0xD4E9F7 \u 0x86B4E8}
                        "...v..." "...v..." "...v..." "..v.v.." "...u..." ".v.u.v." "..uuu.." "...u..." "...u...")
        cup    {:at [8 7.6 8] :r 0.6 :turn 45 :tilt 40}
        above  (fn [part] (update part :faces dissoc :south))]
    (model! "rainbell" (cross blades 0 0)
            (petals (assoc cup :tex star))
            (map above (petals (assoc cup :tex veins :raise 0.06 :glow 13)))))

  ;; Supperbell: a barrow-thing with bone teeth and four patient eyes
  (let [skin  {\n 0xE3D8BC \N 0xB3A27E \k 0x272E1B \l 0x414D27 \m 0x5F6E33 \o 0x7F8C48 \y 0xE0A030 \Y 0xF6DC7C}
        foot  (sprite! "supperbell_rosette" green
                       "......fee......."
                       "..f...eded..ff.."
                       ".fee..ddd..eedf."
                       "..eded.dd.dede.."
                       "...dedddddded..."
                       "....ddddddd....."
                       "fe..dddddddd.eef"
                       "eeddddddddddddee"
                       "feedddddddddddef"
                       "....dddddddd...."
                       "....dddddddde..."
                       "...deddddddede.."
                       "..eded.dd..dede."
                       ".feed..ded..eef."
                       "..ff..deee...f.."
                       ".......eff......")
        crest (sprite! "supperbell_crest" green
                       "..t..........t.."
                       "..b....t.....b.."
                       "t.cb...b....bc.t"
                       "b..cb.bcb..bc..b"
                       "cb.ecbecebbce.bc"
                       ".cbeecbebbceebc."
                       "..cbdecbbcedbc.."
                       "...cbddbbddbc..."
                       "....cbdaadbc....")
        throat (sprite! "supperbell_throat" {\a 0x1C080C \b 0x3A1016 \c 0x6A1E22 \d 0xA83430 \e 0xE8703C}
                       ".aabbbbaa."
                       "abbccccbba"
                       "abccddccba"
                       "abcdeedcba"
                       "abcdeedcba"
                       "abccddccba"
                       "aabccccbaa")
        low   (sprite! "supperbell_jaw_low" skin
                       "n...n..n.n"
                       "N.n.N.nN.N"
                       "omlmmommlk"
                       "klmmlmmlmk"
                       ".kllkkllk.")
        high  (sprite! "supperbell_jaw_high" skin
                       ".okmmoomk."
                       "omlmmmmlmk"
                       "klkmllmklk"
                       "N.nN..N.nN"
                       "n..n..n..n")
        eyes  (sprite! "supperbell_eyes" skin
                       ".........."
                       "..Y....Y.."
                       ".y.y..y.y."
                       ".........." "..........")
        crown (texture! "supperbell_crown" 10 10 (fn [x y] (argb 255 (pal [0x272E1B 0x414D27 0x5F6E33 0x7F8C48] (+ (* 0.55 (smooth 11 2 x y)) (if (#{4 5} x) 0.4 0.12) (if (or (zero? x) (= 9 x) (zero? y)) -0.3 0)) x y))))
        flesh (texture! "supperbell_flesh" 10 10 (fn [x y] (argb 255 (pal [0x2E0C12 0x4C141C 0x74222A 0x9C3C3C] (- 1.0 (* 0.75 (/ (Math/hypot (- x 4.5) (- y 4.5)) 5.0)) (* 0.2 (noise 4 x y))) x y))))
        hinge {:rot [-28 0 0] :pivot [8 5 3]}
        up    (fn [at size skin & o] (apply box at size skin :rot (:rot hinge) :pivot (:pivot hinge) o))]
    (model! "supperbell" (box [0 0 0] [16 0.3 16] {:all foot} :only #{:up})
            (box [3 0.5 3] [10 5 10] {:all low} :only #{:north :south :east :west})
            (box [3 0.5 3] [10 3 10] {:all flesh} :only #{:up})
            (box [3 2.5 3] [10 7 0.4] {:all throat} :glow 13 :only #{:south})
            (up [3 4 3] [10 5 10] {:side high :up crown} :only #{:up :north :south :east :west})
            (up [3 6.2 3] [10 1 10] {:all flesh} :only #{:down})
            (up [3 4 3] [10 5 10.06] {:all eyes} :glow 15 :only #{:south})
            (assoc (up [0 7.5 6] [16 9 0] {:all crest} :only #{:north :south}) :flat true)))

  ;; Hearthbell: a brazier of black petals round a living flame
  (let [low   (sprite! "hearthbell_leaves" (assoc green \d 0x2F3320 \e 0x474C2C \f 0x666A3C)
                       "................" "................" "................" "................" "................"
                       "................" "................" "................" "................"
                       ".f............f."
                       "fe............ef"
                       "eee....cb....eee"
                       ".dee...cb...eed."
                       "..ddee.cb.eedd.."
                       "....ddecbedd...."
                       "......dabd......")
        claw  (sprite! "hearthbell_petal" {\o 0x231416 \p 0x43201D \q 0x6A2E22 \r 0x9A4526 \s 0xD07A30}
                       "...o..."
                       "..op..."
                       "..oqo.."
                       ".opqo.."
                       ".oqrpo."
                       "opqrqpo"
                       "oqrsrqo"
                       "opqsqpo"
                       ".oprpo.")
        flame (animated! "hearthbell_flame" 8 10 8
                         (fn [x y i] (let [t (- 1.0 (/ (+ y 0.5) 10)) s (/ (Math/abs (- x 3.5)) 4.0)
                                           v (- (* 1.25 (- 1.0 (* s (+ 0.55 (* 0.9 t))))) (* 0.95 t) (* 0.4 (- (smooth 9 2 x (+ y (* 2 i))) 0.4)))]
                                       (cond (> v 0.72) (argb 255 0xF8E8B0) (> v 0.45) (argb 255 0xF2B640) (> v 0.2) (argb 255 0xDB681E) (> v 0.02) (argb 255 0x9A3014) :else 0))))]
    (model! "hearthbell" (cross low 0 0)
            (petals {:at [8 4 8] :r 1.4 :tex claw :tilt 24})
            (cross flame 5 15)))

  ;; Broomsedge: a besom nobody made, bound by its own root, with its seed ready to fly
  (let [straw  (assoc green \1 0x4A3220 \2 0x7A5630 \3 0xA67C42 \4 0xCDA765 \r 0x3A2028 \R 0x63343E)
        stalk  (sprite! "broomsedge_stalk" straw
                        "................"
                        "...4...4..4....."
                        "...3.4.3..3.4..."
                        "....33.34.3.3..."
                        "....2343334.3..."
                        ".....23432332..."
                        ".....2334332...."
                        "......23332....."
                        "......rRRr......"
                        "......RrrR......"
                        ".f.....32.....f."
                        ".ef...232....fe."
                        "..ee...32...ee.."
                        "..dee.d32d.eed.."
                        "...ddeed2eedd..."
                        ".....dd1ddd.....")
        sweep  (sprite! "broomsedge_bristles" straw
                        "4..4..3"
                        "3.43.43"
                        ".343.32"
                        ".23343."
                        ".23432."
                        "..332.."
                        "..232.."
                        "..122.."
                        "...1...")
        seeds  (sprite! "broomsedge_seeds" {\v 0xF6E7BC \u 0xDDBB7C}
                        "v..v..v" "......." ".u....." ".....u." "......." "......." "......." "......." ".......")
        spread {:at [8 6.6 8] :r 0.5 :turn 45 :tilt 34}]
    (model! "broomsedge" (cross stalk 0 0)
            (petals (assoc spread :tex sweep))
            (map #(update % :faces dissoc :south) (petals (assoc spread :tex seeds :raise 0.06 :glow 11)))))

  ;; Foxglove: bells the colour of a fox, hung round a stem, with a lit throat to drop seeds from
  (let [fur   (assoc green \j 0x6B3226 \J 0x47201F \h 0xA9583A \H 0xCC8250 \Y 0xE8B27A \y 0xF6DDA4)
        stalk (sprite! "foxglove_stalk" fur
                       ".......f........"
                       "......fcf......."
                       ".....f.c.j......"
                       "......jc.hj....."
                       ".....jhc.hHj...."
                       "....jhHc.Hyj...."
                       "....jHyc..c....."
                       ".....j.cc......."
                       ".......cb......."
                       ".......cb......."
                       ".ff....cb....ff."
                       ".eef...cb...fee."
                       "..dee..cb..eed.."
                       "...deedcbdeed..."
                       "....ddecbedd...."
                       "......dabd......")
        bell  (sprite! "foxglove_bell" fur
                       "YyYyY"
                       "hHYHh"
                       "jhHhj"
                       ".jHh."
                       ".jhh."
                       "..j..")
        inner (sprite! "foxglove_throat" fur
                       "YYyYY"
                       "HjYYH"
                       "hYjHh"
                       ".hHj."
                       ".JhJ."
                       "..J..")
        lip   (sprite! "foxglove_lip" {\y 0xF6DDA4 \u 0xE8B27A} "uyuyu" "..u.." "....." "....." "....." ".....")
        hung  {:at [8 9.4 8] :r 1.3 :turn 22 :hangs true :tilt 142}]
    (model! "foxglove" (cross stalk 0 0)
            (petals (assoc hung :tex bell :inside inner))
            (map #(update % :faces dissoc :south) (petals (assoc hung :tex lip :raise 0.05 :glow 11)))))

  ;; Old stone. By day the runes are only a paler line; at night they are the light.
  (let [stone  [0x4B4D4C 0x626462 0x7A7C79 0x949691]
        moss   [0x46562A 0x5C6E34 0x75883F]
        worn   (fn [seed x y c] (if (> (+ (smooth seed 3 x y) (* 0.25 (noise seed x y))) 0.93) (nth moss (long (* 2.99 (noise 8 x y)))) (mix c (if (> (noise seed x y) 0.5) 0xFFFFFF 0x000000) 0.045)))
        carve  (fn [name seed & rows]
                 (texture! name (count (first rows)) (count rows)
                           (fn [x y] (argb 255 (worn seed x y ({\L (stone 3) \M (stone 2) \D (stone 1) \d (stone 0)} (nth (nth rows y) x)))))))
        side   (carve "stillpool_side" 21 "LLLLLLLLLLLLLLLL" "MMMMMMMMMMMMMMMM" "DDDDDDDDDDDDDDDD" "MMLddDMMMMLddDMM" "MLddddDMMLddddDM" "MLddddDMMLddddDM" "MLddddDMMLddddDM" "DDDDDDDDDDDDDDDD")
        runes  (sprite! "stillpool_runes" {\v 0x8FA3A6}
                        "................" "v.vv.v.vv.vv.v.v" "................" "...v.......vv..." "..vv.......v...." "...vv.....vvv..." "...v.......v...." "................")
        rim    (texture! "stillpool_rim" 16 16 (fn [x y] (let [e (min x y (- 15 x) (- 15 y)) corner (and (or (< x 2) (> x 13)) (or (< y 2) (> y 13)))]
                                                       (cond (> e 1) 0 corner (argb 255 (if (= 0 e) 0x3A3B3F 0x5A5C62)) :else (argb 255 (worn 22 x y (stone (if (zero? e) 3 2))))))))
        well   (texture! "stillpool_well" 16 16 (fn [x y] (argb 255 (worn 23 x y (stone (if (< y 1) 1 0))))))]
    (model! "stillpool"
            (box [0 0 0] [16 8 16] {:side side :up rim :down well})
            (box [2 0 2] [12 2 12] {:all well} :only #{:up})
            (box [0 2 2] [2 6 12] {:all well} :only #{:east}) (box [14 2 2] [2 6 12] {:all well} :only #{:west})
            (box [2 2 0] [12 6 2] {:all well} :only #{:south}) (box [2 2 14] [12 6 2] {:all well} :only #{:north})
            (box [-0.04 0 -0.04] [16.08 8 16.08] {:all runes} :glow 15 :only #{:north :south :east :west}))
    (let [sigil (texture! "changestone_star" 16 16 (fn [x y] ; two squares, one turned: an eight-pointed star
                                          (let [dx (Math/abs (- x 7.5)) dy (Math/abs (- y 7.5)) m (max dx dy)]
                                            (if (or (== m 4.5) (== 7 (+ dx dy)) (== m 0.5)) (argb 255 0x8FA3A6) 0))))
          slab  (texture! "changestone_stone" 16 16 (fn [x y] (let [e (min x y (- 15 x) (- 15 y)) corner (and (or (< x 3) (> x 12)) (or (< y 3) (> y 12)))]
                                                   (argb 255 (cond corner (cond (or (= 0 x) (= 0 y)) 0x6C6F76 (and (#{1 14} x) (#{1 14} y)) 0x8A8D94 :else 0x43454B)
                                                                   (zero? e) (worn 24 x y (stone (if (or (= 0 x) (= 0 y)) 3 1)))
                                                                   (= 1 e) (worn 24 x y (stone 1))
                                                                   :else (worn 24 x y (mix (stone 1) (stone 2) (* 0.9 (smooth 25 4 x y)))))))))]
      (model! "changestone" (box [0 0 0] [16 16 16] {:all slab}) (box [-0.04 -0.04 -0.04] [16.08 16.08 16.08] {:all sigil} :glow 15))))

  ;; Hollow Crate: old oak and iron straps, with a mouth where its bottom should be
  (let [oak   [0x35251A 0x573D29 0x755438 0x92704A] iron [0x3A3B3F 0x5A5C62 0x84878D]
        plank (fn [seed x y] (cond (zero? (mod y 4)) (oak 0)
                                   (= x (mod (* 7 (inc (quot y 4))) 16)) (oak 0)
                                   :else (mix (pal oak (+ 0.3 (* 0.55 (smooth seed 5 x (* 4 y))))) (if (> (noise seed x y) 0.5) 0xFFFFFF 0x000000) 0.04)))
        strap (fn [x y] (if (zero? (mod (+ x y) 5)) (iron 2) (iron (if (even? (+ x y)) 1 0))))
        rows  ["................" "................" "................" "................" "................"
               "................" "....v......v...." ".....v....v....." "......v..v......" ".......vv......." "................"]
        arrow (fn [x y] (= \v (get-in rows [y x])))
        side  (texture! "hollow_crate_side" 16 16
                        (fn [x y]
                          (let [fang (#{2 3 6 9 12 13} x)] ; the planks end in a ragged edge
                            (cond (and (= 15 y) (not fang)) 0
                                  (or (#{0 15} x) (= 0 y))  (argb 255 (oak (if (or (= 0 x) (= 0 y)) 3 1)))
                                  (#{1 14} x)               (argb 255 (strap x y))
                                  (arrow x y)               (argb 255 0xC9B78A)
                                  :else                     (argb 255 (plank 31 x y))))))
        lid   (texture! "hollow_crate_top" 16 16
                        (fn [x y]
                          (let [e (min x y (- 15 x) (- 15 y))]
                            (argb 255 (cond (zero? e) (oak (if (or (= 0 x) (= 0 y)) 3 1))
                                            (= 1 e)   (strap x y)
                                            :else     (plank 32 y x))))))
        mouth (texture! "hollow_crate_bottom" 16 16
                        (fn [x y] (let [e (min x y (- 15 x) (- 15 y))] (cond (zero? e) (argb 255 (oak 1)) (= 1 e) (argb 255 (oak 0)) :else 0))))
        dark  (texture! "hollow_crate_inside" 16 16
                        (fn [x y] (argb 255 (mix (plank 33 x y) 0x0A0608 (- 0.85 (* 0.03 y))))))]
    (model! "hollow_crate"
            (box [0 0 0] [16 16 16] {:side side :up lid :down mouth})
            (box [2 14 2] [12 2 12] {:all dark} :only #{:down})
            (box [0 0 2] [2 14 12] {:all dark} :only #{:east}) (box [14 0 2] [2 14 12] {:all dark} :only #{:west})
            (box [2 0 0] [12 14 2] {:all dark} :only #{:south}) (box [2 0 14] [12 14 2] {:all dark} :only #{:north})))

  ;; Forkthorn: four thorns that close about a pinprick. This is the stem, forkthorn.clj draws the rest, which moves
  (let [stem (sprite! "forkthorn_stem" (assoc green \1 0x2A1B33 \2 0x3E2A50 \3 0x53396C \4 0x6C4C88)
                      "................"
                      "................"
                      "................"
                      "................"
                      "................"
                      "................"
                      "................"
                      "................"
                      "................"
                      "................"
                      ".f............f."
                      ".ef..........fe."
                      "..ee..3232..ee.."
                      "..dee..32..eed.."
                      "...ddee23eedd..."
                      ".....dd12dd.....")]
    (model! "forkthorn" (cross stem 0 0)))

  ;; The two strips of a thorn, root at the bottom: its upper half, which ends in light, and its lower one
  (let [bark [0x35244A 0x523A6E 0x694C86 0x8562A6]
        skin (fn [seed x y] (bark (cond (= 0 (mod x 5)) 2 (= 3 (mod x 5)) 0 (> (noise seed x y) 0.75) 3 (> (noise (inc (long seed)) x y) 0.35) 2 :else 1)))]
    (texture! "forkthorn" 16 16
              (fn [x y]
                (cond (or (> y 13) (= 4 x) (> x 8)) 0
                      (> x 4)                       (argb 255 (mix (skin 53 x y) 0x1C1226 0.18))
                      (< y 3)                       (argb 255 (cond (#{0 3} x) 0x3C9A98 (< y 2) 0xBDF0E8 :else 0x67C9CF))
                      :else                         (argb 255 (skin 51 x y))))))

  ;; The same for a Gnawthorn's three hooks, in Dewsteel: a tip that glows, and the half that grips the wood
  (let [steel [0x3F5257 0x637C80 0x93ABAC 0xC9DAD7]
        skin  (fn [seed x y] (steel (cond (= 0 (mod x 5)) 2 (= 3 (mod x 5)) 0 (> (noise seed x y) 0.75) 3 (> (noise (inc (long seed)) x y) 0.35) 2 :else 1)))]
    (texture! "gnawthorn" 16 16
              (fn [x y]
                (cond (or (> y 13) (= 4 x) (> x 8)) 0
                      (> x 4)                       (argb 255 (mix (skin 63 x y) 0x1E2629 0.22))
                      (< y 4)                       (argb 255 (cond (#{0 3} x) 0xB9702A (< y 2) 0xFCE9B0 :else 0xF0B64A))
                      :else                         (argb 255 (skin 61 x y))))))

  ;; A pinprick too small to be round: awake twice over, and asleep under them. The rest is white, for lights
  (let [sky  [".ppnn." "pnsnnt" "nnnnpt" "tnnpns" "tsnnnn" ".ttnn."]
        ink  {\n 0x0F111B \p 0x2A1D3C \t 0x17323A}
        dull {\n 0x1E1629 \p 0x2C2039 \t 0x241A30 \s 0x4A3B5C}]
    (sheet! "effect/speck" 16
            (fn [x y]
              (let [c (get-in sky [(mod y 8) (mod x 8)])]
                (cond (and (> x 7) (> y 7))   (argb 255 0xFFFFFF)
                      (or (nil? c) (= \. c)) 0
                      (> y 7)                 (argb 255 (dull c))
                      (= \s c)                (argb 255 (if (= (even? (+ x y)) (> x 7)) 0x7A9099 0x3F4E5A))
                      :else                   (argb 255 (ink c)))))))

  ;; Mana like moonlit water, and motes the size vanilla draws them
  (let [water (fn [x y] (let [t (waves 32 (* 2 (quot x 2)) (* 2 (quot y 2)))] (cond (> t 0.88) 0xE6FBF8 (> t 0.68) 0x8AD6D4 (> t 0.36) 0x4A9EAC :else 0x2C6E86)))]
    (sheet! "block/mana" 32 (fn [x y] (argb 240 (water x y))))
    ;; And where it seems to have no floor: darker in three steps, with a ragged edge
    (sheet! "block/mana_deep" 32
            (fn [x y]
              (let [[i j] [(quot x 2) (quot y 2)]
                    edge  (+ (min i j (- 15 i) (- 15 j)) (* 1.6 (noise 88 (quot i 2) (quot j 2))) -0.8)
                    deep  (/ (Math/round (* 3.0 (clamp 0.0 1.0 (/ (- edge 1.5) 4.0)))) 3.0)]
                (argb 240 (mix (water x y) 0x10254E (* 0.6 deep)))))))
  (sheet! "particle/wisp" 8 (fn [x y] (let [d (Math/hypot (- x 3.5) (- y 3.5))] (argb (cond (< d 1.0) 255 (< d 2.2) 190 (< d 3.0) 90 (< d 3.7) 30 :else 0) 0xFFFFFF))))
  ;; Light with no edge to it. The ray runs from a thin tail on the left to a round head on the right
  (sheet! "effect/burst" 32 (fn [x y] (let [d (/ (Math/hypot (- x 15.5) (- y 15.5)) 15.5)] (argb (long (* 255 (Math/pow (max 0.0 (- 1.0 d)) 1.6))) 0xFFFFFF))))
  (sheet! "effect/ray" 64 (fn [x y] (let [t (/ (+ x 0.5) 64.0)
                                          d (/ (Math/abs (- y 31.5)) 32.0 (max 0.02 (Math/pow t 0.6)))]
                                      (argb (long (* 255 (Math/pow t 1.3) (Math/pow (max 0.0 (- 1.0 d)) 1.5))) 0xFFFFFF))))

  ;; What you hold: each plant from the front, at the size it is seen
  (icon! "emberbell" (assoc green \p 0x33161F \q 0x57232C \r 0x7C3638 \g 0xA85A2A \G 0xDE9440 \y 0xF0A63C \Y 0xF8E0A0 \o 0xD9641E)
         ".......cc......."
         ".....ccbbcc....."
         "...tcb.qq.bct..."
         "...cb.pqqp.bc..."
         "..cb.pqrrqp.bc.."
         "..cb.pqrrqp.bc.."
         ".tcb.pqrrqp.bct."
         "..cbpqqrrqqpbc.."
         "..cbpqrrrrqpbc.."
         "..tcGgGggGgGct.."
         "...cbGyYYyGbc..."
         "....cboyyobc...."
         ".ee..cboobc..ee."
         "edfe..cbbc..efde"
         ".edfe..bb..efde."
         "..eddeebbeedde..")
  (icon! "rainbell" (assoc green \c 0x5C7048 \h 0x9DB6D6 \w 0xDCE8F0 \i 0x6E8FC2 \j 0x44609C \v 0xF2FBFF \u 0x86B4E8)
         "................"
         ".......hh......."
         "..h...hwwh...h.."
         "..hw..hwwh..wh.."
         "..hwwhwvvwhwwh.."
         "...hwwwvvwwwh..."
         "...iwwwuuwwwi..."
         "....iwjuujwi...."
         ".....ijuuji....."
         ".ff...ijji...ff."
         ".eef...cb...fee."
         "..dee..cb..eed.."
         "...dee.cb.eed..."
         "....deecbeed...."
         ".....decbed....."
         "......dabd......")
  (icon! "supperbell" (assoc green \n 0xE3D8BC \N 0xB3A27E \k 0x272E1B \l 0x414D27 \m 0x5F6E33 \o 0x7F8C48 \y 0xE0A030 \Y 0xF6DC7C
                             \x 0x2E0C12 \X 0x6A1E22 \Q 0xA83430 \z 0xE8703C)
         "..t..........t.."
         "..b...t..t...b.."
         "...cb.cbbc.bc..."
         "...cbdbbbbdbc..."
         "..kolmmmmmmlok.."
         "..kloYmllmYolk.."
         "..klykymmykylk.."
         "..nNlnNllNnlNn.."
         "..nxxnxxxxnxxn.."
         "..xxXXQQQQXXxx.."
         "..xXXQzzzzQXXx.."
         "..xnXXQQQQXXnx.."
         "..NnNxnNNnxNnN.."
         "..olmmommlmmlk.."
         ".dkllklllkllkkd."
         "eedd........ddee")
  (icon! "hearthbell" (assoc green \d 0x2F3320 \e 0x474C2C \f 0x666A3C \o 0x231416 \p 0x43201D \q 0x6A2E22 \r 0x9A4526 \s 0xD07A30
                             \1 0x9A3014 \2 0xDB681E \3 0xF2B640 \4 0xF8E8B0)
         ".......1........"
         ".......12......."
         "......122......."
         "..o...1221...o.."
         "..oo.122321.oo.."
         "..opo12332.opo.."
         "..oqpo2332opqo.."
         "..oqrqo44oqrqo.."
         "...oqrsoosrqo..."
         "...opqrssrqpo..."
         "....opqrrqpo...."
         ".f...oppppo...f."
         "fee...ocbo...eef"
         ".deee..cb..eeed."
         "..ddee.cb.eedd.."
         ".....ddabdd.....")

  (icon! "broomsedge" (assoc green \1 0x4A3220 \2 0x7A5630 \3 0xA67C42 \4 0xCDA765 \r 0x3A2028 \R 0x63343E \v 0xF6E7BC)
         ".v...v..v...v..."
         ".4.v.4..4.v.4.v."
         ".34.434.3434..4."
         "v.34.3434343.43."
         "4.2343433434.3.."
         ".3423433433432.."
         "..233433433432.."
         "...2334334332..."
         "....23343332...."
         ".....rRRRRr....."
         ".....RrrrrR....."
         ".f....2332....f."
         ".ef....32....fe."
         "..eed..32..dee.."
         "...ddeed2eedd..."
         ".....dd11dd.....")

  (icon! "foxglove" (assoc green \j 0x6B3226 \h 0xA9583A \H 0xCC8250 \Y 0xE8B27A \y 0xF6DDA4)
         ".......ff......."
         "......fccf......"
         "......jhc......."
         ".....jhHcjj....."
         ".....jHHchHj...."
         ".....yYy.hHHj..."
         "....jj.ccyYyY..."
         "...jhHj.cb.jj..."
         "...hHHhjcbjhHj.."
         "..jHHHj.cbjHHHj."
         "..yYyYy.cbhHHHh."
         "..f.....cbyYyYy."
         ".eef...cb....ff."
         "..dee..cb..eee.."
         "...deedcbdeed..."
         ".....ddabdd.....")

  (icon! "gnawthorn" {\k 0x1E2629 \d 0x3F5257 \m 0x637C80 \l 0x93ABAC \w 0xFCE9B0 \a 0xF0B64A \o 0xB9702A \b 0x5A4629 \B 0x7D6239 \n 0x2F2516}
         "................"
         "...w........w..."
         "..aa...ww...aa.."
         ".oa....aa....ao."
         ".lo....aa....ol."
         "klm...kllk...mlk"
         "klmk..klmk..kmlk"
         ".klmk.klmk.kmlk."
         "..klmkklmkkmlk.."
         "...klmklmkmlk..."
         "....kdmlmmdk...."
         ".....nBbBbn....."
         ".....nbBbBn....."
         "......nbbn......"
         ".......nn......."
         "................")

  (icon! "forkthorn" (assoc green \1 0x35244A \2 0x523A6E \3 0x694C86 \4 0x8562A6 \c 0x3C9A98 \w 0xBDF0E8 \n 0x0F111B \p 0x2A1D3C)
         ".......wc......."
         ".......cc......."
         ".wc....34....cw."
         ".c4....33....4c."
         "..43..3432..34.."
         "..343.3432.342.."
         "...3433332343..."
         "...3343pnnp32..."
         "....3343np2....."
         ".....3343p2....."
         "......4332......"
         ".......32......."
         ".f....3232....f."
         ".eed...32...dee."
         "..ddeed23deedd.."
         ".....dd12dd.....")

  (icon! "dowsing_twig" {\d 0x2A1C12 \b 0x553A22 \B 0x7C5C38 \g 0x4C6B2C \G 0x6C8C3E \c 0x4A9EAC \w 0xE6FBF8}
         "................"
         "............cc.."
         "...........cwwc."
         "....gG.....cwwc."
         "....GGg...bBcc.."
         ".....gb..bBb...."
         "......bbbBb....."
         ".......dBb......"
         "......dBb.gG...."
         ".....dBb.bGg...."
         "....dBbbbb......"
         "...dBb.........."
         "..dBb..........."
         ".dBb............"
         ".db............."
         "................")
  (icon! "dewsteel_ingot" {\k 0x1E2629 \d 0x3F5257 \m 0x637C80 \l 0x93ABAC \w 0xD9E8E5 \c 0x5FBDB9}
         "................"
         "................"
         "................"
         "..........kkk..."
         "........kklwlk.."
         "......kklllllmk."
         "....kklwllllmmk."
         "..kkllllccllmdk."
         ".klwlllcwcllddk."
         ".kmllllccllddk.."
         ".kmmmlllmmddk..."
         ".kdmmmmmdddk...."
         "..kddmmddkk....."
         "...kddddk......."
         "....kkkk........"
         "................")
  (sheet! "item/dewpearl" 16
          (fn [x y] ; a bead of still mana, lit from the upper left, with three faint stars in it
            (let [r (Math/hypot (- x 7.5) (- y 7.5))
                  l (/ (Math/hypot (- x 5.0) (- y 4.5)) 9.5)
                  skin (pal [0xC4E8E4 0x8AD6D4 0x4A9EAC 0x2C6E86 0x2F4468] l x y)]
              (cond (> r 6.3)                                0
                    (> r 5.4)                                (argb 255 0x1E3A44)
                    (< (Math/hypot (- x 5.0) (- y 5.0)) 1.2) (argb 255 0xF2FBFF)
                    (#{[9 7] [6 9] [9 11]} [x y])            (argb 255 (if (= 7 y) 0xC9F4F4 0x8FC4CC))
                    (< (Math/hypot (- x 8) (- y 8.5)) 3.6)   (argb 255 (mix skin 0x0A142C 0.42))
                    :else                                    (argb 255 skin))))))

;; The wild flowers. Smaller and plainer than what is made from them, and at most twelve faces, as many stand together.
(let [green {\a 0x26301C \b 0x39482A \c 0x55683A \t 0x8E7D58 \d 0x33491F \e 0x4C6B2C \f 0x6C8C3E}]
  ;; Duskwort: nodding hoods, each with a drop of light under it. 8 faces.
  (let [colours (assoc green \p 0x2E2A40 \q 0x4A4463 \r 0x6E6690 \s 0x9A92B8 \v 0x7DB4B4)
        rows    [".........bbb...."
                 "........c...b..."
                 ".......c...pq..."
                 ".......c..pqrq.."
                 ".......c..pqrs.."
                 "...bbb.c..pqrq.."
                 "..pq..bc..p.vp.."
                 ".pqrq..c....v..."
                 ".pqrs..cb......."
                 ".pqrq..cbbb....."
                 ".p.vp..cb..pq..."
                 "...v...cb..pqr.."
                 ".......cb..pvq.."
                 "..ee...cb...e..."
                 ".edfee.cb.eefde."
                 "...eddecbedde..."]
        plant (apply sprite! "duskwort" colours rows)
        drops (apply sprite! "duskwort_drops" {\v 0x86BFBE} rows)]
    (apply icon! "duskwort" colours rows)
    (model! "duskwort" (cross plant 0 0) (map #(assoc % :glow 13) (for [spin [45 135]] (card {:at [8 0 8] :spin spin :tex drops :raise 0.04})))))

  ;; Cinderwort: a thistle that never quite went out. 9 faces.
  (let [colours (assoc green \s 0xC8662A \n 0x8E7D58 \k 0x2A2220 \q 0x5A2E22 \r 0xC8662A \O 0xF0A63C \o 0x9A4526 \d 0x3A3F24 \e 0x545C30 \f 0x767C48)
        lower   [".oo....cb......."
                 ".oOo...cb...oo.."
                 "..kb...cb..oOo.."
                 "...bb..cb..bk..."
                 ".t..bb.cb.bb...."
                 ".ee..bbcbbb..ee."
                 "feete..cb.eetef."
                 "..eddeecbeedd..."]
        plant (apply sprite! "cinderwort" colours
                     (concat ["....s...s...s..."
                              ".....s.ss.s....."
                              ".....ssssss....."
                              "...n.kkkkkk.n..."
                              "....kkkkkkkk...."
                              "...nkkkkkkkkn..."
                              "....kkkkkkkk...."
                              "......kcbk......"] lower))
        head  (sprite! "cinderwort_head" colours "kqkkq" "qOqkk" "kqrOq" "kkOrk" "qkkqk")
        heart (sprite! "cinderwort_heart" colours "kqrqk" "qrOrq" "rOOOr" "qrOrq" "kqrqk")]
    (apply icon! "cinderwort" colours
           (concat ["....s...s...s..."
                    ".....s.ss.s....."
                    ".....srOOrs....."
                    "...n.kqkqrk.n..."
                    "....kqOrkqkk...."
                    "...nkkrOqkrkn..."
                    "....kqkrOqkk...."
                    ".....kkqkkk....."] lower))
    (model! "cinderwort" (cross plant 0 0)
            (box [5.5 9 5.5] [5 5 5] {:side head :up heart} :glow 10 :only #{:up :north :south :east :west})))

  ;; Rillstar: stars that open on the bank and tip to catch the rain. 10 faces.
  (let [colours (assoc green \h 0x9DB6D6 \w 0xDCE8F0 \i 0x7FA0CE \u 0xE2CE86)
        reeds (sprite! "rillstar" colours
                       "................" "................" "................"
                       ".......hh......."
                       ".......cb......."
                       ".......cb..hh..."
                       ".......cb..cb..."
                       ".......cb..cb..."
                       "..hi...cb..b...."
                       "..cb...cb.cb...."
                       "..cb..ecbecb...."
                       "...cb.ecbecb.f.."
                       ".f.cb.ecbebb.ef."
                       ".ef.cbecbeb..ed."
                       "..ed.cdcbdbeed.."
                       "...dedcabdded...")
        star  (sprite! "rillstar_star" colours
                       "..h.h.."
                       ".hwhwh."
                       "hwwiwwh"
                       ".hiuih."
                       "hwwiwwh"
                       ".hwhwh."
                       "..h.h..")
        open  (fn [middle spin tilt] (card {:at (along middle tilt spin -3.5) :spin spin :tilt tilt :tex star :glow 6}))]
    (icon! "rillstar" colours
           "................"
           ".......h.h......"
           "......hwhwh....."
           ".....hwwiwwh...."
           "......hiuih....."
           ".....hwwiwwh...."
           "......hwhwh....."
           "...h.h.hch......"
           "..hwhwh.cb.h.h.."
           ".hwwiwwhcbhwhwh."
           "..hiuih.cb.hiuih"
           ".hwwiwwhcbhwhwh."
           "..hwhwh.cbbh.h.."
           "...hbh.ecbbc..f."
           "ef..bb.ecbbc.fe."
           ".deedbdecbdeed..")
    (model! "rillstar" (cross reeds 0 0)
            (open [8 13 8] 200 55) (open [5.2 10.8 5.2] 140 50) (open [11.6 8 11.6] 235 50)))

  ;; Mawroot: two hungry little traps on one root. 12 faces.
  (let [colours (assoc green \n 0xE3D8BC \N 0xB3A27E \k 0x272E1B \l 0x414D27 \m 0x5F6E33 \o 0x7F8C48)
        ;; numbers are flesh, so a leaf can never borrow its red
        meat    (assoc colours \1 0x4C141C \2 0x7A2226 \3 0xA83430 \4 0xE8703C)
        root  (sprite! "mawroot" colours
                       "................" "................" "................" "................" "................" "................"
                       ".......cb......."
                       ".......cb......."
                       ".......bb......."
                       "....ol.cb......."
                       "....lk.cb..t...."
                       ".....c.cb.cb...."
                       ".ff..bccbcb..ff."
                       ".eef..bcbb..fee."
                       "..eddeecbeedde.."
                       "....ddaabddd....")
        skin  (sprite! "mawroot_skin" meat "n.n.n.n" "momomom" "ommmmmo" "mmlmlmm" "lmmlmml" "lmlmlml" ".lklkl.")
        flesh (sprite! "mawroot_flesh" meat "n.n.n.n" "mnmnmnm" "m23332m" "m23432m" "m23432m" "m12321m" ".m111m.")
        skin2  (sprite! "mawroot_small_skin" meat "n.n.n" "omomo" "mmmmm" "lmlml" "lklkl")
        flesh2 (sprite! "mawroot_small_flesh" meat "n.n.n" "mnmnm" "m232m" "m343m" "m121m")
        trap  (fn [at spin skin flesh lean gape]
                [(card {:at at :spin spin :tilt lean :tex skin :inside flesh :glow 5})
                 (card {:at at :spin spin :tilt (- lean gape) :tex flesh :inside skin :glow 5})])]
    (icon! "mawroot" meat
           "................"
           "...n..n..n..n..."
           "..kmommommommk.."
           "..kNnkNnnNknNk.."
           "..k1n21nn12n1k.."
           "..k1223443221k.."
           "..k1234444321k.."
           "..kN12333321Nk.."
           "...knNnNNnNnk..."
           "....klmmmmlk...."
           "......kcbk......"
           ".ff....cb....ff."
           "feef...cb...feef"
           ".edde..cb..edde."
           "..deddecbedded.."
           "....ddaabdd.....")
    (model! "mawroot" (cross root 0 0)
            (trap [8 9.6 7.2] 12 skin flesh 66 58) (trap [11 4.4 9.6] 48 skin2 flesh2 66 58)))

  ;; Ashlily: black petals, and a throat still hot. 12 faces.
  (let [colours {\a 0x7C7670 \o 0x1E1A1C \p 0x352E30 \q 0x4A4042 \r 0xC8662A \y 0xF2C060 \b 0x3A3C2C \c 0x5C5C44 \d 0x3E402E \e 0x5E604A \f 0x8C8A70}
        stem  (sprite! "ashlily" colours
                       "................" "................" "................" "................"
                       "................" "................" "................" "................"
                       ".......cb......."
                       ".......cb......."
                       ".f.....cb.....f."
                       ".ef...ecb....fe."
                       "..ef..ecbe..fe.."
                       "..dee.dcbd.eed.."
                       "...ddedcbdedd..."
                       ".....ddcbdd.....")
        outer (sprite! "ashlily_petal" colours "..a.." ".oqo." ".oqo." "opqpo" "opqpo" "opqpo" ".oqo." "..o..")
        inner (sprite! "ashlily_throat" colours "..a.." ".apa." ".apa." "aprpa" "aprpa" "oprpo" ".ryr." "..y..")]
    (icon! "ashlily" colours
           "................"
           ".......a........"
           "..a...apa...a..."
           ".apa..apa..apa.."
           ".aqpa.apa.apqa.."
           "..aqpaapaapqa..."
           "...aqrprprqa...."
           "...oqrryrrqo...."
           "....oqryrqo....."
           ".....oqyqo......"
           "......oco......."
           ".f.....c.....f.."
           ".ef....c....fe.."
           "..ee..ec...ee..."
           "..ddeedcdeedd..."
           "....dddcddd.....")
    (model! "ashlily" (cross stem 0 0)
            (petals {:at [8 7.6 8] :r 0.5 :turn 20 :tex outer :inside inner :tilt 40 :glow 7}))))

;; Greyroot: a root as grey as ash, poking out of the hill. Where it was snapped off there is a little light in it.
(let [bark  [0x3E3B38 0x57534E 0x716C65 0x8D877E]
      skin  (fn [seed] (fn [x y] (argb 255 (pal bark (+ 0.1 (* 0.55 (smooth seed 2 (* 0.45 x) y)) (* 0.3 (noise seed x y)))))))
      ;; Along the root on the sides, across it at the tip.
      thick (texture! "greyroot_thick" 7 6 (skin 51))
      top   (texture! "greyroot_top" 6 7 (fn [x y] ((skin 52) y x)))
      thin  (texture! "greyroot_thin" 7 4 (skin 53))
      ridge (texture! "greyroot_ridge" 4 7 (fn [x y] ((skin 54) y x)))
      tip   (texture! "greyroot_tip" 6 6 (fn [x y] (argb 255 (if (< (Math/hypot (- x 2.5) (- y 2.5)) 1.6) (bark 0) (pal bark (+ 0.3 (* 0.5 (noise 55 x y))))))))
      cut   (texture! "greyroot_cut" 6 6 (fn [x y] (let [d (Math/hypot (- x 2.5) (- y 2.5))]
                                                     (argb 255 (cond (< d 0.9) 0x9CEAB0 (< d 1.8) 0x5E8A68 (< d 2.7) 0xA49C8C :else (bark 1))))))
      hairs (sprite! "greyroot_hairs" {\a 0x57534E \b 0x716C65 \c 0x8D877E}
                     "..b....a.b.."
                     "..b....a.b.."
                     "..a...b..a.."
                     ".b....b...a."
                     ".b....a...a."
                     ".a.....a...."
                     "..a....a...."
                     "..a.........")
      outer (fn [[x y z] [w h d] tilt side up end]
              (update (box [x y z] [w h d] {:side side :up up :down up} :only #{:up :down :north :east :west} :rot [tilt 0 0] :pivot [8 8 16])
                      :faces assoc :north {:texture (str "#" (:tex end)) :uv [0 0 (min w (:w end)) (min h (:h end))]}))]
  (model! "greyroot"
          (outer [5 6 9] [6 6 7] 8 thick top tip)
          (outer [6 8 3] [4 4 7] -6 thin ridge tip)
          (card {:at [8 0.5 9] :spin 0 :tex hairs})
          (card {:at [8 0.5 10] :spin 90 :tex hairs}))
  (model! "greyroot_stump"
          (assoc-in (outer [5 6 12.5] [6 6 3.5] 8 thick top cut) [:glow] 6))
  (icon! "greyroot" {\k 0x2C2A28 \a 0x3E3B38 \b 0x57534E \c 0x716C65 \d 0x8D877E \e 0xA8A196 \v 0x9CEAB0 \w 0x5E8A68}
         "................"
         ".............ka."
         "............kcb."
         "....k......kdck."
         "....bk....kdck.."
         ".....ck..kecb..."
         "......ckkedcak.."
         ".......kedcb.ka."
         "......kedcbak..."
         ".....kedcbakk..."
         "....kedcbak.bk.."
         "...kwecbak...b.."
         "..kwvwbakb......"
         "..kvvwak..k....."
         "...kwwk........."
         "....kk.........."))

;; Copper: the same shapes in thin sheet and rivets, at each of its four ages.
(doseq [[age metal deep] [[0 [0x5E2F20 0x874A33 0xAC694B 0xCB8C68] 0x3A1C14]
                          [1 [0x51423A 0x70604F 0x8D7B65 0xA99A80] 0x2E2822]
                          [2 [0x2F4A42 0x486B5B 0x658C75 0x86A98F] 0x1D2F2A]
                          [3 [0x24493F 0x376A5B 0x518B78 0x76AE98] 0x162E28]]
        :let [named (fn [base] (if (zero? age) base (str base "_" age)))
              sheet (fn [seed x y base] (pal metal (+ base (* 0.3 (smooth seed 3 x y)) (* 0.16 (noise seed x y)))))
              ;; Green runs down from the seams first.
              rivet (fn [on x y otherwise] (cond (on x y) (metal 3) (on (dec x) (dec y)) (metal 0) :else otherwise))]]
  (strands! (named "copper_strandcaster") metal)
  (let [side (texture! (named "copper_basin_side") 16 8
                       (fn [x y] (argb 255 (cond (= 0 y) (metal 3) (= 7 y) (metal 0) (#{0 15} x) (metal 1) (= 8 x) (metal 0)
                                                 :else (rivet (fn [x y] (and (#{2 6 10 13} x) (#{2 5} y))) x y (sheet 64 x y 0.25))))))
        rim  (texture! (named "copper_basin_rim") 16 16
                       (fn [x y] (let [e (min x y (- 15 x) (- 15 y))]
                                   (cond (> e 1) 0 (and (zero? e) (= x y)) (argb 255 (metal 0)) (zero? e) (argb 255 (metal 3)) :else (argb 255 (sheet 65 x y 0.35))))))
        well (texture! (named "copper_basin_well") 16 16 (fn [x y] (argb 255 (mix deep (sheet 66 x y 0.1) (if (< y 1) 0.7 0.45)))))]
    ;; As deep and as wide as a Stillpool: render.clj draws the mana in both.
    (model! (named "copper_basin")
            (box [0 0 0] [16 8 16] {:side side :up rim :down well})
            (box [2 0 2] [12 2 12] {:all well} :only #{:up})
            (box [0 2 2] [2 6 12] {:all well} :only #{:east}) (box [14 2 2] [2 6 12] {:all well} :only #{:west})
            (box [2 2 0] [12 6 2] {:all well} :only #{:south}) (box [2 2 14] [12 6 2] {:all well} :only #{:north}))))

;; The Greenwood's leaves, each as big as an island. The vein is the light in them.
(let [skin (fn [seed colours] (fn [x y] (argb 255 (pal colours (+ (* 0.75 (smooth seed 3 x y)) (* 0.3 (noise seed x y))) x y))))
      cube (fn [name glow f] (model! name (box [0 0 0] [16 16 16] {:all (texture! name 16 16 f)} :glow glow)))]
  (cube "greenleaf" 0 (skin 41 [0x174C38 0x1F6146 0x287554 0x328862]))
  (cube "pale_greenleaf" 0 (skin 42 [0x267050 0x328A5E 0x429E6C 0x56B47C]))
  (cube "greenleaf_vein" 9 (skin 43 [0x7CD698 0x9CEAB0 0xBCF8C8 0xDCFFE0])))

(write! "src/main/resources/assets/gloamroot/")
(load-file "art/sky.clj")
