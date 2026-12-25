;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.gallery
  "Draws the pictures in docs/images/gallery from the examples themselves.
  Run it with `jolt gallery`. Nothing is captured from the screen: the shader,
  life, boids, julia and scope frames come from their own render functions, the waveforms
  from the synth's voices and the plot from a function expr compiled. Needs
  ImageMagick and gifsicle for the animations and stills."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [clojure.string :as str]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc]
            [khachon.examples.boids :as boids]
            [khachon.examples.expr :as expr]
            [khachon.examples.julia :as julia]
            [khachon.examples.life :as life]
            [khachon.examples.scope :as scope]
            [khachon.examples.shader :as shader]
            [khachon.examples.synth :as synth]))

(def ^:private out "docs/images/gallery")

(def ^:private ground "#17352a")
(def ^:private ink "#e8e4d0")
(def ^:private faint "#4f7a5f")
(def ^:private accents ["#f0cf4a" "#7fb06a" "#e8896b" "#8ec5e8"])

;; Renders one frame and appends its RGBA bytes to a file, so the bytes never
;; pass through Jolt.
(tcc/defn ^:private append-frame [:pointer :string :int :int :float] :int
  "#include <stdio.h>
   #include <stdlib.h>
   int append_frame(void (*render)(unsigned char *, int, int, float),
                    const char *path, int w, int h, float t) {
     unsigned char *pixels = malloc(w * h * 4);
     FILE *f = fopen(path, \"ab\");
     if (!pixels || !f) return -1;
     render(pixels, w, h, t);
     fwrite(pixels, 4, w * h, f);
     fclose(f);
     free(pixels);
     return 0;
   }")

(defn- frame!
  "Appends one frame drawn by a render pointer to a raw RGBA file."
  [raw render t]
  (when (neg? (append-frame render (str raw) shader/width shader/height (float t)))
    (throw (ex-info "gallery: couldn't write a frame" {:raw (str raw)}))))

(defn- gif! [raw fps path]
  (p/shell "magick" "-size" (str shader/width "x" shader/height) "-depth" "8"
           "-delay" (str (quot 100 fps)) "-loop" "0" (str "rgba:" raw) (str path))
  (p/shell "gifsicle" "-O3" "--lossy=80" "--colors" "128" "-b" (str path))
  (fs/delete raw))

(defn- life-picture!
  "Three rules in turn on one grid, two generations a frame."
  []
  (let [raw (fs/path out "frames.rgba")
        cells (life/grid life/width life/height)
        {:keys [render]} (life/renderer cells)]
    (fs/delete-if-exists raw)
    (life/soup! cells life/width life/height 1)
    (doseq [rule ["B3/S23" "B3/S12345" "B3678/S34678"]
            :let [{:keys [step!]} (life/stepper rule life/width life/height)]
            _ (range 30)]
      (step! cells)
      (step! cells)
      (frame! raw render 0))
    (gif! raw 12 (fs/path out "life.gif"))
    (ffi/free cells)))

(defn- boids-picture!
  "One flock through the three moods, two steps a frame."
  []
  (let [raw (fs/path out "frames.rgba")
        n boids/flock-size
        birds (boids/flock n)
        {:keys [render]} (boids/renderer birds n)]
    (fs/delete-if-exists raw)
    (boids/scatter! birds n 1)
    (doseq [[_ weights] boids/moods
            :let [{:keys [step!]} (boids/stepper weights)]
            _ (range 24)]
      (step! birds n)
      (step! birds n)
      (frame! raw render 0))
    (gif! raw 15 (fs/path out "boids.gif"))
    (ffi/free birds)))

(defn- julia-pictures!
  "The constant once round its circle, and one still."
  []
  (let [raw (fs/path out "frames.rgba")
        c (julia/constant)
        {:keys [render]} (julia/renderer c)
        frames 48]
    (fs/delete-if-exists raw)
    (dotimes [i frames]
      (julia/set-c! c (julia/circling (* 2 Math/PI (/ i (double frames)))))
      (frame! raw render 0))
    (gif! raw 15 (fs/path out "julia.gif"))
    (julia/set-c! c [-0.8 0.156])
    (frame! raw render 0)
    (p/shell "magick" "-size" (str shader/width "x" shader/height) "-depth" "8" (str "rgba:" raw)
             "-scale" "200%" "-define" "png:exclude-chunks=date,time"
             (str (fs/path out "julia.png")))
    (fs/delete raw)
    (ffi/free c)))

(defn- scope-picture!
  "The scope's trace for each voice at 440 Hz, four pictures in a square. The
  ring is filled by calling the voice directly, as the audio thread would."
  []
  (let [raw (fs/path out "frames.rgba")
        call (ffi/pointer-fn [:pointer :uint32] :void)
        scratch (ffi/alloc (* 4 2048))]
    (fs/delete-if-exists raw)
    (doseq [wave [:sine :triangle :square :saw]
            :let [memory (scope/shared)
                  {:keys [fill set-freq!]} (synth/voice wave memory)
                  {:keys [render]} (scope/renderer memory)]]
      (set-freq! 440)
      (call fill scratch 2048)
      (frame! raw render 0))
    (p/shell "magick" "montage" "-size" (str shader/width "x" shader/height) "-depth" "8"
             (str "rgba:" raw) "-tile" "2x2" "-geometry" "+4+4" "-background" ground
             "-define" "png:exclude-chunks=date,time"
             (str (fs/path out "scope.png")))
    (fs/delete raw)
    (ffi/free scratch)))

(defn- frames!
  "Writes the frames of a shader at the given times to a raw RGBA file."
  [raw shader-key times]
  (let [{:keys [render] :as compiled} (shader/shader shader-key)]
    (doseq [t times]
      (when (neg? (append-frame render (str raw) shader/width shader/height (float t)))
        (throw (ex-info "gallery: couldn't write a frame" {:raw (str raw)}))))
    compiled))

(defn- shader-pictures! []
  (let [size (str shader/width "x" shader/height)
        raw (fs/path out "frames.rgba")
        fps 15
        seconds 2]
    (fs/delete-if-exists raw)
    (doseq [k (keys shader/shaders)]
      (frames! raw k (map #(/ % (double fps)) (range (* fps seconds)))))
    (p/shell "magick" "-size" size "-depth" "8" "-delay" (str (quot 100 fps)) "-loop" "0"
             (str "rgba:" raw) (str (fs/path out "shader.gif")))
    (p/shell "gifsicle" "-O3" "--lossy=80" "--colors" "128" "-b" (str (fs/path out "shader.gif")))
    (fs/delete raw)
    (doseq [k (keys shader/shaders)]
      (frames! raw k [1.5])
      (p/shell "magick" "-size" size "-depth" "8" (str "rgba:" raw)
               "-scale" "200%" "-define" "png:exclude-chunks=date,time" (str (fs/path out (str "shader-" (name k) ".png"))))
      (fs/delete raw))))

(defn- samples
  "n samples of a synth voice that fits cycles whole cycles into them."
  [wave n cycles]
  (let [{:keys [fill set-freq!]} (synth/voice wave)
        call (ffi/pointer-fn [:pointer :uint32] :void)
        buffer (ffi/alloc (* 4 n))]
    (try
      (set-freq! (/ (* cycles synth/sample-rate) (double n)))
      (call fill buffer n)
      (mapv #(ffi/read buffer :float (* 4 %)) (range n))
      (finally (ffi/free buffer)))))

(defn- points [xs ys]
  (str/join " " (map #(format "%.1f,%.1f" (double %1) (double %2)) xs ys)))

(defn- svg [w h & body]
  (str "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " w " " h "\" width=\"" w
       "\" height=\"" h "\" font-family=\"ui-monospace, Menlo, monospace\" font-size=\"13\">\n"
       "<rect width=\"" w "\" height=\"" h "\" rx=\"10\" fill=\"" ground "\"/>\n"
       (str/join "\n" (flatten body))
       "\n</svg>\n"))

(defn- waves-picture! []
  (let [n 400
        row 80
        left 110
        width 500
        waves [:sine :triangle :square :saw]]
    (spit (str (fs/path out "synth-waves.svg"))
          (svg (+ left width 20) (+ 20 (* row (count waves)))
               (map-indexed
                (fn [i wave]
                  (let [mid (+ 10 (* row i) (/ row 2))
                        ys (map #(- mid (* 28 %)) (samples wave n 2))
                        xs (map #(+ left (* width (/ % (double (dec n))))) (range n))]
                    [(str "<line x1=\"" left "\" y1=\"" mid "\" x2=\"" (+ left width) "\" y2=\"" mid
                          "\" stroke=\"" faint "\" stroke-width=\"1\"/>")
                     (str "<text x=\"20\" y=\"" (+ mid 4) "\" fill=\"" ink "\">" (name wave) "</text>")
                     (str "<polyline fill=\"none\" stroke=\"" (nth accents i)
                          "\" stroke-width=\"2\" stroke-linejoin=\"round\" points=\"" (points xs ys) "\"/>")]))
                waves)))))

(defn- plot-picture! []
  (let [form '(* (sin (* 3 x)) (exp (- (* 0.3 (* x x)))))
        f (expr/compile-fn form)
        [w h] [630 300]
        [x0 x1] [-4.0 4.0]
        n 400
        xs (map #(+ x0 (* (- x1 x0) (/ % (double (dec n))))) (range n))
        px (fn [x] (+ 20 (* (- w 40) (/ (- x x0) (- x1 x0)))))
        py (fn [y] (- 170 (* 100 y)))]
    (spit (str (fs/path out "expr-plot.svg"))
          (svg w h
               (str "<line x1=\"20\" y1=\"" (py 0) "\" x2=\"" (- w 20) "\" y2=\"" (py 0)
                    "\" stroke=\"" faint "\"/>")
               (str "<line x1=\"" (px 0) "\" y1=\"50\" x2=\"" (px 0) "\" y2=\"" (- h 15)
                    "\" stroke=\"" faint "\"/>")
               (str "<polyline fill=\"none\" stroke=\"" (first accents)
                    "\" stroke-width=\"2.5\" stroke-linejoin=\"round\" points=\""
                    (points (map px xs) (map (comp py f) xs)) "\"/>")
               (str "<text x=\"20\" y=\"26\" fill=\"" ink "\">" (pr-str form) "</text>")
               (str "<text x=\"20\" y=\"44\" fill=\"" (second accents) "\">"
                    (str/replace (expr/c-expr form) "<" "&lt;") "</text>")))))

(defn -main [& _]
  (fs/create-dirs out)
  (shader-pictures!)
  (life-picture!)
  (boids-picture!)
  (julia-pictures!)
  (scope-picture!)
  (waves-picture!)
  (plot-picture!)
  (doseq [f (sort (map str (fs/list-dir out)))]
    (println f (fs/size f) "bytes")))
