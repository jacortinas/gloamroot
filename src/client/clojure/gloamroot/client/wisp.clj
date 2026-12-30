(ns gloamroot.client.wisp
  "How a wisp moves. Pure functions of time: redefine them in the REPL and watch.")

(set! *warn-on-reflection* true)

(defn- length ^double [^doubles v]
  (Math/sqrt (+ (* (aget v 0) (aget v 0)) (* (aget v 1) (aget v 1)) (* (aget v 2) (aget v 2)))))

(defn lifetime
  "In ticks. Longer trips take longer, but not in proportion."
  [journey ^double seed]
  (+ 18 (* 5.0 (Math/sqrt (length journey))) (* 18.0 seed)))

(defn flight
  "start, journey, t in 0..1 and a random seed -> [x y z size alpha].
  Leaves slowly, arcs up, winds around its own path, and shrinks into the target."
  ^doubles [^doubles start ^doubles journey ^double t ^double seed]
  (let [far    (length journey)
        ease   (* t t (- 3.0 (* 2.0 t)))
        swell  (Math/sin (* Math/PI t))
        arc    (* swell (min 1.2 (* 0.22 far)))
        turn   (* 2.0 Math/PI (+ seed (* 1.5 t)))
        radius (* swell (min 0.22 (* 0.08 far)))]
    (double-array
     [(+ (aget start 0) (* ease (aget journey 0)) (* radius (Math/cos turn)))
      (+ (aget start 1) (* ease (aget journey 1)) arc)
      (+ (aget start 2) (* ease (aget journey 2)) (* radius (Math/sin turn)))
      (* (+ 0.11 (* 0.12 seed)) (+ 0.3 swell))
      (min 1.0 (* 2.0 swell))])))
