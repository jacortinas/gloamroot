;; Every texture and block model in the mod, as code. Run: ./gradlew paint
(load-file "art/kit.clj")
(ns paint (:require [kit :refer :all]))

;; Barrowbloom: old stone, black iron, and flowers that remember something. It should pass for part of vanilla:
;; sixteen pixels a side, sixteen faces a block at most, muted colours. Magic is the only bright thing.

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

  ;; Sporecaster: a dark oak war-horn bound in iron
  (let [oak [0x2A1C12 0x3E2A19 0x553A22 0x6C4C2D] iron [0x3A3B3F 0x5A5C62 0x84878D 0xA9ACB0]
        root (sprite! "sporecaster_roots" green
                      "................" "................" "................" "................" "................" "................"
                      "................" "................" "................" "................"
                      "................"
                      ".e............e."
                      "fee...tccb..eeef"
                      ".ddee.tcbb.eedd."
                      "...ddectbbedd..."
                      ".....daabbd.....")]
    (pod!
          (fn [x y] (argb 255 (cond (#{3 12} y) (iron (if (zero? (mod (+ x 2) 5)) 3 2)) (#{4 13} y) (iron 0)
                                    (zero? (mod x 4)) (oak 0) :else (pal oak (+ 0.25 (* 0.7 (smooth 31 2 x (* 0.4 y))))))))
          (fn [x y] (let [d (Math/hypot (- x 7.5) (- y 7.5))] (argb 255 (cond (> d 7.4) (iron 1) (> d 6) (iron 2) (> d 4.6) (oak 0) (> d 3) 0x1E4A4C (> d 1.6) 0x3C9A98 :else 0xBDF0E8))))
          (fn [x y] (argb 255 (pal [0x46562A 0x5C6E34 0x75883F] (smooth 32 2 x y) x y)))
          (fn [x y] (argb 255 (cond (< y 2) (iron 3) (> y 13) (iron 0) :else (pal iron (+ 0.3 (* 0.4 (smooth 33 3 x y))))))))
    (model! "sporecaster" (cross root 0 0) (box [4 0 4] [8 2 8] {:all (texture! "sporecaster_moss" 8 8 (fn [x y] (argb 255 (pal [0x46562A 0x5C6E34 0x75883F] (smooth 34 2 x y) x y))))})))

  ;; Mana like moonlit water, and motes the size vanilla draws them
  (sheet! "block/mana" 32 (fn [x y] (let [t (waves 32 (* 2 (quot x 2)) (* 2 (quot y 2)))] (argb 240 (cond (> t 0.88) 0xE6FBF8 (> t 0.68) 0x8AD6D4 (> t 0.36) 0x4A9EAC :else 0x2C6E86)))))
  (sheet! "particle/wisp" 8 (fn [x y] (let [d (+ (Math/abs (- x 3.5)) (Math/abs (- y 3.5)))] (argb (cond (< d 1.5) 255 (< d 2.5) 120 :else 0) 0xFFFFFF))))
  (sheet! "effect/burst" 16 (fn [x y] (let [dx (Math/abs (- x 7.5)) dy (Math/abs (- y 7.5)) d (+ dx dy)]
                                        (argb (cond (< d 3.5) 255 (and (< (min dx dy) 1) (< d 7.5)) 200 (< d 5.5) 130 (< (Math/hypot dx dy) 6.6) 45 :else 0) 0xFFFFFF))))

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
          (fn [x y] ; a bead of still mana, lit from the upper left
            (let [r (Math/hypot (- x 7.5) (- y 7.5))
                  l (/ (Math/hypot (- x 5.0) (- y 4.5)) 9.5)]
              (cond (> r 6.3)                                0
                    (> r 5.4)                                (argb 255 0x1E3A44)
                    (< (Math/hypot (- x 5.0) (- y 5.0)) 1.2) (argb 255 0xF2FBFF)
                    :else                                    (argb 255 (pal [0xC4E8E4 0x8AD6D4 0x4A9EAC 0x2C6E86 0x2F4468] l x y)))))))

;; The Greenwood's leaves, each as big as an island. The vein is the light in them.
(let [skin (fn [seed colours] (fn [x y] (argb 255 (pal colours (+ (* 0.75 (smooth seed 3 x y)) (* 0.3 (noise seed x y))) x y))))
      cube (fn [name glow f] (model! name (box [0 0 0] [16 16 16] {:all (texture! name 16 16 f)} :glow glow)))]
  (cube "greenleaf" 0 (skin 41 [0x174C38 0x1F6146 0x287554 0x328862]))
  (cube "pale_greenleaf" 0 (skin 42 [0x267050 0x328A5E 0x429E6C 0x56B47C]))
  (cube "greenleaf_vein" 9 (skin 43 [0x7CD698 0x9CEAB0 0xBCF8C8 0xDCFFE0])))

(write! "src/main/resources/assets/wildbloom/")
(load-file "art/sky.clj")
