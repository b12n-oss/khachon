;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.life
  "Conway's Life and its relatives. A rule such as \"B3/S23\" says how many
  neighbours bring a cell to life and how many keep it alive. Jolt writes the
  C for a rule, khachon compiles it, and the grid is plain memory that Jolt
  owns, so a new rule takes over the same cells mid-run.

    jolt examples:life              cycle the built-in rules
    jolt examples:life B36/S23      run one rule
    jolt examples:life [RULE] 10    the same, but close after 10 seconds

  Needs raylib (`brew install raylib`), for the window only. The rules and
  the grid work without it."
  (:require [clojure.string :as str]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc]
            [khachon.examples.shader :as shader])
  (:import [java.util Random]))

(def cell 2)
(def width (quot shader/width cell))
(def height (quot shader/height cell))

(def rules
  [["B3/S23" "Life"]
   ["B36/S23" "HighLife"]
   ["B3678/S34678" "Day and Night"]
   ["B35678/S5678" "Diamoeba"]
   ["B3/S12345" "Maze"]])

(defn parse-rule
  "The neighbour counts of a rule: \"B36/S23\" gives {:born #{3 6} :survive
  #{2 3}}. Throws when the text isn't a rule."
  [rule]
  (if-let [[_ born survive] (re-matches #"B([0-8]*)/S([0-8]*)" rule)]
    {:born (set (map #(- (int %) (int \0)) born))
     :survive (set (map #(- (int %) (int \0)) survive))}
    (throw (ex-info (str "life: not a rule: " (pr-str rule) ". Write it like B3/S23")
                    {:rule rule}))))

(defn- one-of
  "A C test that n is one of counts."
  [counts]
  (if (seq counts)
    (str "(" (str/join " || " (map #(str "n == " %) (sort counts))) ")")
    "0"))

(defn step-source
  "The C for one generation of a rule on a w by h grid that wraps at the
  edges. A cell is a byte: 0 is dead, and a live cell holds its age, up to
  255."
  [rule w h]
  (let [{:keys [born survive]} (parse-rule rule)]
    (str "#include <string.h>\n"
         "#define W " w "\n#define H " h "\n"
         "static unsigned char next[W * H];\n"
         "void step(unsigned char *cells) {\n"
         "  for (int y = 0; y < H; y++) {\n"
         "    int up = (y + H - 1) % H * W, mid = y * W, down = (y + 1) % H * W;\n"
         "    for (int x = 0; x < W; x++) {\n"
         "      int l = (x + W - 1) % W, r = (x + 1) % W;\n"
         "      int n = !!cells[up + l] + !!cells[up + x] + !!cells[up + r]\n"
         "            + !!cells[mid + l] + !!cells[mid + r]\n"
         "            + !!cells[down + l] + !!cells[down + x] + !!cells[down + r];\n"
         "      unsigned char age = cells[mid + x];\n"
         "      next[mid + x] = age ? (" (one-of survive) " ? (age < 255 ? age + 1 : 255) : 0)\n"
         "                          : (" (one-of born) " ? 1 : 0);\n"
         "    }\n"
         "  }\n"
         "  memcpy(cells, next, W * H);\n"
         "}\n")))

(defn stepper
  "Compiles a rule for a w by h grid. Returns {:step! f :code c}, where
  (step! cells) moves the grid at the pointer cells on one generation."
  [rule w h]
  (let [code (tcc/compile (ffi/auto-arena) (step-source rule w h))
        call (ffi/pointer-fn [:pointer] :void)
        pointer (tcc/get-symbol code "step")]
    {:step! (fn [cells] (call pointer cells)) :code code}))

(defn grid
  "A w by h grid of dead cells, as a pointer to w times h bytes. Free it with
  jolt.ffi/free."
  [w h]
  (let [cells (ffi/alloc (* w h))]
    (dotimes [i (* w h)] (ffi/write cells :uint8 0 i))
    cells))

(defn set-alive!
  "Brings the cells at the [x y] pairs to life."
  [cells w places]
  (doseq [[x y] places]
    (ffi/write cells :uint8 1 (+ x (* y w)))))

(defn alive
  "The [x y] pairs of the live cells, as a set."
  [cells w h]
  (set (for [y (range h) x (range w)
             :when (pos? (ffi/read cells :uint8 (+ x (* y w))))]
         [x y])))

(defn soup!
  "Fills a grid at random, one cell in three alive, from a seed."
  [cells w h seed]
  (let [random (Random. seed)]
    (dotimes [i (* w h)]
      (ffi/write cells :uint8 (if (zero? (.nextInt random 3)) 1 0) i))))

(def render-source
  "A render function for shader/window: each cell is CELL pixels square, and
  a live cell fades from yellow to green as it ages. The grid comes in as the
  extern cells, which :externs points at Jolt's memory."
  "extern unsigned char cells[];
   void render(unsigned char *out, int w, int h, float t) {
     for (int py = 0; py < h; py++) {
       for (int px = 0; px < w; px++) {
         int age = cells[(py / CELL) * (w / CELL) + px / CELL];
         float k = age > 40 ? 1.0f : age / 40.0f;
         out[0] = age ? 240 - 113 * k : 23;
         out[1] = age ? 207 - 31 * k : 53;
         out[2] = age ? 74 + 32 * k : 42;
         out[3] = 255;
         out += 4;
       }
     }
   }")

(defn renderer
  "Compiles the picture of the grid at cells: {:render pointer :code c}."
  [cells]
  (let [code (tcc/compile (ffi/global-arena) render-source
                          {:defines {"CELL" (str cell)} :externs {"cells" cells}})]
    {:render (tcc/get-symbol code "render") :code code}))

(defn -main [& args]
  (let [limit (some parse-double args)
        chosen (first (remove parse-double args))
        playing (if chosen [[chosen chosen]] rules)
        steppers (mapv (fn [[rule title]] [title (stepper rule width height)]) playing)
        cells (grid width height)
        {:keys [render]} (renderer cells)
        {:keys [open! frame! seconds close!]} (shader/window "khachon life")]
    (soup! cells width height 1)
    (open!)
    (loop [n 0
           shown nil]
      (let [[title {:keys [step!]}] (nth steppers (mod (quot (long (seconds)) 6) (count steppers)))]
        (when (not= title shown) (println title))
        (when (zero? (mod n 3)) (step! cells))
        (when-not (or (frame! render) (and limit (>= (seconds) limit)))
          (recur (inc n) title))))
    (close!)))
