(ns wildbloom.client.skybox
  "The six sides of a sky, shared by the code that draws it and art/sky.clj, which paints it. No Minecraft in here.")

(def side "Pixels along one side of the box." 1024)

(def faces
  "Which way each face looks, which way is up on it, and its column and row in the picture."
  [{:look [1 0 0] :up [0 1 0] :at [0 0]} {:look [-1 0 0] :up [0 1 0] :at [1 0]} {:look [0 0 1] :up [0 1 0] :at [2 0]}
   {:look [0 0 -1] :up [0 1 0] :at [0 1]} {:look [0 1 0] :up [0 0 1] :at [1 1]} {:look [0 -1 0] :up [0 0 1] :at [2 1]}])

(def columns 3)
(def rows 2)

(defn- cross [[a b c] [x y z]] [(- (* b z) (* c y)) (- (* c x) (* a z)) (- (* a y) (* b x))])

(defn point
  "A point on a face, seen from inside the box. u runs right and v runs up, both from -1 to 1."
  [{:keys [look up]} u v]
  (mapv (fn [l r t] (+ l (* u r) (* v t))) look (cross look up) up))
