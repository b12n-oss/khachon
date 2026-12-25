;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.julia
  "A Julia set you steer with the mouse. Each point z of the picture is
  squared and added to a constant c, over and over, and coloured by how soon
  it flies off. Every c gives another picture, and here c follows the pointer.

  The constant is two floats that Jolt allocated. The C reads them through
  :externs each frame, and Jolt writes them from the mouse's place. Until the
  mouse first moves, c goes round a circle on its own.

    jolt examples:julia        steer with the mouse
    jolt examples:julia 10     the same, but close after 10 seconds

  Needs raylib (`brew install raylib`), for the window only."
  (:require [jolt.ffi :as ffi]
            [khachon.core :as tcc]
            [khachon.examples.shader :as shader]))

(def cap
  "The most times a point is squared before it counts as staying."
  48)

(defn constant
  "Memory for c: a pointer to two floats, the real part and the imaginary
  part, both zero."
  []
  (let [c (ffi/alloc 8)]
    (ffi/write c :float 0.0 0)
    (ffi/write c :float 0.0 4)
    c))

(defn set-c!
  "Writes c's two parts where the C will read them."
  [c [re im]]
  (ffi/write c :float (float re) 0)
  (ffi/write c :float (float im) 4))

(def render-source
  "extern float julia_c[];
   #include <math.h>
   static unsigned char shade(float k, float shift) {
     return (unsigned char) (255.0f * (0.5f + 0.5f * cosf(6.2832f * (k + shift))));
   }
   void render(unsigned char *out, int w, int h, float t) {
     float cr = julia_c[0], ci = julia_c[1];
     for (int py = 0; py < h; py++) {
       for (int px = 0; px < w; px++) {
         float x = 1.3f * (2.0f * px - w) / h, y = 1.3f * (2.0f * py - h) / h;
         float xx = x * x, yy = y * y;
         int i = 0;
         while (i < CAP && xx + yy < 16.0f) {
           y = 2.0f * x * y + ci;
           x = xx - yy + cr;
           xx = x * x; yy = y * y;
           i++;
         }
         if (i == CAP) {
           out[0] = 23; out[1] = 53; out[2] = 42;
         } else {
           /* The fraction smooths the bands between one count and the next. */
           float k = (i + 1.0f - log2f(0.5f * logf(xx + yy))) / CAP;
           out[0] = shade(k * 2.0f, 0.00f);
           out[1] = shade(k * 2.0f, 0.10f);
           out[2] = shade(k * 2.0f, 0.20f);
         }
         out[3] = 255;
         out += 4;
       }
     }
   }")

(defn renderer
  "Compiles the picture for the constant at c: {:render pointer :code c}."
  [c]
  (let [code (tcc/compile (ffi/global-arena) render-source
                          {:defines {"CAP" (str cap)} :externs {"julia_c" c}})]
    {:render (tcc/get-symbol code "render") :code code}))

(defn circling
  "The constant at time t on its own path: a circle of radius 0.7885, which
  passes through a run of well-known shapes."
  [t]
  [(* 0.7885 (Math/cos t)) (* 0.7885 (Math/sin t))])

(defn pointer->c
  "The constant for a place in the picture: the same point of the plane the
  picture shows there."
  [[x y]]
  [(* 1.3 (/ (- (* 2.0 x) shader/width) shader/height))
   (* 1.3 (/ (- (* 2.0 y) shader/height) shader/height))])

(defn -main [& [limit]]
  (let [limit (some-> limit parse-double)
        c (constant)
        {:keys [render]} (renderer c)
        {:keys [open! frame! seconds pointer close!]} (shader/window "khachon julia")]
    (open!)
    (println "move the mouse over the window to steer")
    (let [resting (pointer)]
      (loop [steering? false]
        (let [place (pointer)
              steering? (or steering? (not= place resting))]
          (set-c! c (if steering? (pointer->c place) (circling (* 0.4 (seconds)))))
          (when-not (or (frame! render) (and limit (>= (seconds) limit)))
            (recur steering?)))))
    (close!)))
