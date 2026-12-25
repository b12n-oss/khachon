;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.scope
  "An oscilloscope: the synth's scale, drawn while it plays. Two pieces of
  C that khachon compiled apart share one block of memory. The voice runs on
  raylib's audio thread and copies each sample into a ring. The picture runs
  on the main thread and draws the newest part of that ring, starting where
  the wave crosses zero on its way up, so the trace stands still.

  Jolt allocates the ring and names it to both pieces through :externs.

    jolt examples:scope        play and draw
    jolt examples:scope 0      draw without sound

  Needs raylib (`brew install raylib`)."
  (:require [jolt.ffi :as ffi]
            [khachon.core :as tcc]
            [khachon.examples.shader :as shader]
            [khachon.examples.synth :as synth]))

(def ring-size 4096)

(defn shared
  "The memory the voice and the picture share: {:ring pointer :cursor
  pointer :size n}, a ring of n floats at zero and an int at zero."
  []
  (let [ring (ffi/alloc (* 4 ring-size))
        cursor (ffi/alloc 4)]
    (dotimes [i ring-size] (ffi/write ring :float 0.0 (* 4 i)))
    (ffi/write cursor :int 0 0)
    {:ring ring :cursor cursor :size ring-size}))

(def ^:private render-source
  "extern float scope_ring[];
   extern int scope_cursor[];
   static float at(int i) { return scope_ring[((i % N) + N) % N]; }
   static void dot(unsigned char *out, int w, int h, int x, int y) {
     if (x < 0 || x >= w || y < 0 || y >= h) return;
     unsigned char *p = out + (y * w + x) * 4;
     p[0] = 240; p[1] = 207; p[2] = 74;
   }
   void render(unsigned char *out, int w, int h, float t) {
     for (int i = 0; i < w * h; i++) {
       int y = i / w, x = i % w;
       int line = y == h / 2 || x % 40 == 0 || y % 45 == 0;
       out[i * 4] = line ? 39 : 23;
       out[i * 4 + 1] = line ? 78 : 53;
       out[i * 4 + 2] = line ? 60 : 42;
       out[i * 4 + 3] = 255;
     }
     /* The newest SPAN samples end at the cursor. Start the trace a little
        earlier, at the latest place the wave rises through zero. */
     int start = scope_cursor[0] - SPAN - 1;
     for (int back = 0; back < N - SPAN - 2; back++) {
       int i = scope_cursor[0] - SPAN - 1 - back;
       if (at(i - 1) < 0.0f && at(i) >= 0.0f) { start = i; break; }
     }
     int last = h / 2;
     for (int x = 0; x < w; x++) {
       int y = h / 2 - (int) (at(start + x * SPAN / w) * (h * 0.38f));
       int from = x ? last : y, step = from < y ? 1 : -1;
       for (int yy = from; yy != y; yy += step) dot(out, w, h, x, yy);
       dot(out, w, h, x, y);
       dot(out, w, h, x, y + 1);
       last = y;
     }
   }")

(defn renderer
  "Compiles the picture of a shared ring: {:render pointer :code c}. The
  trace shows about 14 ms of sound across the window."
  [{:keys [ring cursor size]}]
  (let [code (tcc/compile (ffi/global-arena) render-source
                          {:defines {"N" (str size) "SPAN" "640"}
                           :externs {"scope_ring" ring "scope_cursor" cursor}})]
    {:render (tcc/get-symbol code "render") :code code}))

(def ^:private scale
  "C major from middle C, in hertz."
  [261.63 293.66 329.63 349.23 392.00 440.00 493.88 523.25])

(def ^:private note-seconds 0.35)

(defn -main [& [volume]]
  (let [volume (if volume (parse-double volume) 0.2)
        memory (shared)
        voices (mapv (fn [wave] [wave (synth/voice wave memory)]) [:sine :triangle :square :saw])
        {:keys [render]} (renderer memory)
        {:keys [start! use! stop!]} (synth/player)
        {:keys [open! frame! seconds close!]} (shader/window "khachon scope")
        notes (for [[wave voice] voices hz scale] [wave voice hz])]
    (open!)
    (start! (:fill (second (first voices))) volume)
    (loop [playing nil
           shown nil]
      (let [index (long (/ (seconds) note-seconds))]
        (when (< index (count notes))
          (let [[wave {:keys [fill set-freq!]} hz] (nth notes index)]
            (when (not= index playing)
              (set-freq! hz)
              (use! fill))
            (when (not= wave shown)
              (println (name wave)))
            (when-not (frame! render)
              (recur index wave))))))
    (stop!)
    (close!)))
