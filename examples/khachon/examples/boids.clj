;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.boids
  "A flock. Each bird steers by three rules: move toward the birds it can
  see, match their heading, and don't crowd the nearest ones. The mouse is a
  hawk the flock flees.

  A bird is a C struct of four floats, and the flock is an array of them that
  Jolt allocated. C steps the whole array, and Jolt reads or changes any bird
  by its byte offsets, with no copying either way. The three rules' weights
  are written into the C as constants, so a new mood is a new step function
  taking over the same birds.

    jolt examples:boids        cycle three moods
    jolt examples:boids 10     the same, but close after 10 seconds

  Needs raylib (`brew install raylib`), for the window only."
  (:require [jolt.ffi :as ffi]
            [khachon.core :as tcc]
            [khachon.examples.shader :as shader])
  (:import [java.util Random]))

(def bird-bytes
  "struct bird { float x, y, vx, vy; }: four floats at bytes 0, 4, 8 and 12."
  16)

(def moods
  "Weights for the three rules, as C float literals' values."
  [[:flock {:cohere 0.004 :align 0.06 :separate 0.06}]
   [:swarm {:cohere 0.02 :align 0.0 :separate 0.05}]
   [:scatter {:cohere 0.0 :align 0.01 :separate 0.2}]])

(defn flock
  "n birds at rest at the origin, as a pointer. Free it with jolt.ffi/free."
  [n]
  (let [birds (ffi/alloc (* bird-bytes n))]
    (dotimes [i (* 4 n)] (ffi/write birds :float 0.0 (* 4 i)))
    birds))

(defn bird
  "Bird i as a map, read straight from the C array."
  [birds i]
  (let [at (* bird-bytes i)]
    {:x (ffi/read birds :float at) :y (ffi/read birds :float (+ at 4))
     :vx (ffi/read birds :float (+ at 8)) :vy (ffi/read birds :float (+ at 12))}))

(defn set-bird!
  "Writes bird i's fields into the C array."
  [birds i {:keys [x y vx vy]}]
  (let [at (* bird-bytes i)]
    (ffi/write birds :float (float x) at)
    (ffi/write birds :float (float y) (+ at 4))
    (ffi/write birds :float (float vx) (+ at 8))
    (ffi/write birds :float (float vy) (+ at 12))))

(defn scatter!
  "Puts n birds at random places with random headings, from a seed."
  [birds n seed]
  (let [random (Random. seed)]
    (dotimes [i n]
      (let [heading (* 2 Math/PI (.nextDouble random))]
        (set-bird! birds i {:x (* shader/width (.nextDouble random))
                            :y (* shader/height (.nextDouble random))
                            :vx (* 1.5 (Math/cos heading))
                            :vy (* 1.5 (Math/sin heading))})))))

(def step-source
  "One step for the whole flock. The world wraps at its edges, so distances
  are taken the short way round. A bird sees others within SEE pixels and is
  crowded by those within NEAR. hx and hy are where the hawk is."
  "#include <math.h>
   #include <string.h>
   struct bird { float x, y, vx, vy; };
   static struct bird next[MOST];
   static float across(float d, float size) {
     return d > size / 2 ? d - size : d < -size / 2 ? d + size : d;
   }
   static float around(float p, float size) {
     return p < 0 ? p + size : p >= size ? p - size : p;
   }
   void step(struct bird *birds, int n, float hx, float hy) {
     if (n > MOST) n = MOST;
     for (int i = 0; i < n; i++) {
       float cx = 0, cy = 0, ax = 0, ay = 0, sx = 0, sy = 0;
       float vx = birds[i].vx, vy = birds[i].vy;
       int seen = 0;
       for (int j = 0; j < n; j++) {
         if (j == i) continue;
         float dx = across(birds[j].x - birds[i].x, W);
         float dy = across(birds[j].y - birds[i].y, H);
         float d2 = dx * dx + dy * dy;
         if (d2 < SEE * SEE) {
           cx += dx; cy += dy; ax += birds[j].vx; ay += birds[j].vy; seen++;
           if (d2 < NEAR * NEAR) { sx -= dx; sy -= dy; }
         }
       }
       if (seen) {
         vx += COHERE * cx / seen + ALIGN * (ax / seen - vx);
         vy += COHERE * cy / seen + ALIGN * (ay / seen - vy);
       }
       vx += SEPARATE * sx;
       vy += SEPARATE * sy;
       float fx = across(birds[i].x - hx, W), fy = across(birds[i].y - hy, H);
       float f2 = fx * fx + fy * fy;
       if (f2 < FEAR * FEAR) {
         float f = sqrtf(f2) + 1.0f;
         vx += 0.6f * fx / f;
         vy += 0.6f * fy / f;
       }
       float speed = sqrtf(vx * vx + vy * vy);
       if (speed > FAST) { vx *= FAST / speed; vy *= FAST / speed; }
       else if (speed > 0 && speed < SLOW) { vx *= SLOW / speed; vy *= SLOW / speed; }
       next[i].x = around(birds[i].x + vx, W);
       next[i].y = around(birds[i].y + vy, H);
       next[i].vx = vx;
       next[i].vy = vy;
     }
     memcpy(birds, next, n * sizeof(struct bird));
   }")

(def most
  "The most birds one step function handles."
  2048)

(defn- c-float [x] (str (double x) "f"))

(defn stepper
  "Compiles the step for a mood, a map of :cohere, :align and :separate.
  Returns {:step! f :code c}. (step! birds n) moves n birds on one step, and
  (step! birds n [x y]) does so with a hawk at x, y."
  [{:keys [cohere align separate]}]
  (let [code (tcc/compile (ffi/auto-arena) step-source
                          {:defines {"W" (str shader/width ".0f") "H" (str shader/height ".0f")
                                     "MOST" (str most)
                                     "SEE" "22.0f" "NEAR" "6.0f" "FEAR" "36.0f"
                                     "FAST" "2.2f" "SLOW" "1.0f"
                                     "COHERE" (c-float cohere) "ALIGN" (c-float align)
                                     "SEPARATE" (c-float separate)}})
        call (ffi/pointer-fn [:pointer :int :float :float] :void)
        pointer (tcc/get-symbol code "step")]
    {:step! (fn
              ([birds n] (call pointer birds n -10000.0 -10000.0))
              ([birds n [x y]] (call pointer birds n (float x) (float y))))
     :code code}))

(def render-source
  "Draws the flock at the extern birds. Each bird brightens its pixel in a
  picture of its own that fades a little every frame, so a bird leaves a
  short trail."
  "struct bird { float x, y, vx, vy; };
   extern struct bird birds[];
   static unsigned char trail[W * H];
   void render(unsigned char *out, int w, int h, float t) {
     for (int i = 0; i < W * H; i++) trail[i] = trail[i] * 7 / 8;
     for (int i = 0; i < COUNT; i++) {
       /* The bird and the path of its last two steps, so trails join up. */
       for (int k = 0; k < 5; k++) {
         int x = (int) (birds[i].x - birds[i].vx * k * 0.5f);
         int y = (int) (birds[i].y - birds[i].vy * k * 0.5f);
         if (x >= 0 && x < W && y >= 0 && y < H) trail[y * W + x] = 255;
       }
     }
     for (int i = 0; i < w * h; i++) {
       int k = trail[i];
       out[i * 4] = 23 + (240 - 23) * k / 255;
       out[i * 4 + 1] = 53 + (207 - 53) * k / 255;
       out[i * 4 + 2] = 42 + (74 - 42) * k / 255;
       out[i * 4 + 3] = 255;
     }
   }")

(defn renderer
  "Compiles the picture of n birds at the pointer birds: {:render pointer
  :code c}."
  [birds n]
  (let [code (tcc/compile (ffi/global-arena) render-source
                          {:defines {"W" (str shader/width) "H" (str shader/height)
                                     "COUNT" (str n)}
                           :externs {"birds" birds}})]
    {:render (tcc/get-symbol code "render") :code code}))

(def flock-size 400)

(defn -main [& [limit]]
  (let [limit (some-> limit parse-double)
        birds (flock flock-size)
        steppers (mapv (fn [[mood weights]] [mood (stepper weights)]) moods)
        {:keys [render]} (renderer birds flock-size)
        {:keys [open! frame! seconds pointer close!]} (shader/window "khachon boids")]
    (scatter! birds flock-size 1)
    (open!)
    (println "move the mouse over the window: it is a hawk")
    (let [resting (pointer)]
      (loop [shown nil
             hunting? false]
        (let [[mood {:keys [step!]}] (nth steppers (mod (quot (long (seconds)) 8) (count steppers)))
              place (pointer)
              hunting? (or hunting? (not= place resting))]
          (when (not= mood shown) (println (name mood)))
          (if hunting? (step! birds flock-size place) (step! birds flock-size))
          (when-not (or (frame! render) (and limit (>= (seconds) limit)))
            (recur mood hunting?)))))
    (close!)))
