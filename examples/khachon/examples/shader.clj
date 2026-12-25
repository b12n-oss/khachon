;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.shader
  "A shader that runs on the CPU and can be edited while its window is open.
  A shader is a few C statements that set r, g and b for one pixel. khachon
  compiles them into a loop over the picture, and a raylib window draws the
  result sixty times a second.

    jolt examples:shader            cycle the built-in shaders
    jolt examples:shader FILE       show the statements in FILE, and compile
                                    them again whenever the file changes
    jolt examples:shader [FILE] 5   the same, but close after 5 seconds

  Needs raylib (`brew install raylib`). Set RAYLIB_PREFIX when it isn't under
  /opt/homebrew.

  Each shader's code goes in an automatic arena, so an old one is freed once
  the loop has let go of it. That is safe here because only the main thread
  ever runs a shader."
  (:require [clojure.java.io :as io]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc])
  (:import [clojure.lang ExceptionInfo]))

(def width 320)
(def height 180)
(def scale 3)

(def shaders
  "Shader bodies. Each sees u and v, the pixel's place with (0, 0) in the
  middle and v from -1 to 1, and t, the time in seconds. It sets r, g and b
  from 0 to 1."
  {:plasma
   "float k = sinf(u * 3.0f + t) + sinf(v * 4.0f - t * 1.3f)
            + sinf((u + v) * 2.5f + t * 0.7f);
    r = 0.5f + 0.5f * sinf(k * 3.1416f);
    g = 0.5f + 0.5f * sinf(k * 3.1416f + 2.094f);
    b = 0.5f + 0.5f * sinf(k * 3.1416f + 4.189f);"
   :rings
   "float d = sqrtf(u * u + v * v);
    float k = 0.5f + 0.5f * sinf(d * 24.0f - t * 5.0f);
    r = k * (1.0f - d * 0.5f);
    g = k * 0.6f;
    b = 0.3f + 0.5f * d;"
   :checker
   "float s = sinf(t * 0.5f), c = cosf(t * 0.5f);
    float x = (u * c - v * s) * 4.0f + t, y = (u * s + v * c) * 4.0f;
    int on = ((int) floorf(x) + (int) floorf(y)) & 1;
    r = on ? 0.95f : 0.09f;
    g = on ? 0.81f : 0.21f;
    b = on ? 0.29f : 0.16f;"
   ;; A ball over a checked floor, found by ray marching: step along the
   ;; pixel's ray by the distance to the nearest thing until something is
   ;; close. A second, shorter march from the floor toward the light gives
   ;; the ball's shadow. About 13 ms a frame on an M1 Pro, the slowest here.
   :ball
   "float cx = 1.3f * sinf(t), cy = 1.0f + 0.45f * fabsf(sinf(t * 2.5f)), cz = 1.3f * cosf(t);
    float dx = u, dy = -v - 0.2f, dz = 1.7f;
    float len = sqrtf(dx * dx + dy * dy + dz * dz);
    dx /= len; dy /= len; dz /= len;
    float x = 0.0f, y = 1.2f, z = -4.0f, far = 0.0f, ball = 1.0f;
    int hit = 0;
    for (int i = 0; i < 64 && far < 24.0f && !hit; i++) {
      ball = sqrtf((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)) - 1.0f;
      float d = ball < y ? ball : y;
      if (d < 0.01f) { hit = ball < y ? 1 : 2; break; }
      x += dx * d; y += dy * d; z += dz * d; far += d;
    }
    float lx = 0.48f, ly = 0.78f, lz = -0.39f;
    r = 0.45f + 0.25f * v; g = 0.62f + 0.2f * v; b = 0.85f;
    if (hit == 1) {
      float nx = x - cx, ny = y - cy, nz = z - cz;
      float lit = nx * lx + ny * ly + nz * lz;
      float k = 0.18f + 0.82f * (lit > 0.0f ? lit : 0.0f);
      float shine = powf(lit > 0.0f ? lit : 0.0f, 24.0f);
      r = 0.94f * k + shine; g = 0.81f * k + shine; b = 0.29f * k + shine;
    } else if (hit == 2) {
      float shade = 1.0f, sx = x, sy = 0.02f, sz = z;
      for (int i = 0; i < 24 && sy < 3.0f; i++) {
        float d = sqrtf((sx - cx) * (sx - cx) + (sy - cy) * (sy - cy) + (sz - cz) * (sz - cz)) - 1.0f;
        if (d < 0.01f) { shade = 0.35f; break; }
        sx += lx * d; sy += ly * d; sz += lz * d;
      }
      int on = ((int) floorf(x) + (int) floorf(z)) & 1;
      float fog = far > 20.0f ? 1.0f : far / 20.0f;
      float k = (on ? 0.55f : 0.2f) * shade * (1.0f - fog);
      r = k * 0.5f + r * fog; g = k + g * fog; b = k * 0.6f + b * fog;
    }"})

(defn shader-source
  "The C for a shader body: a function render that fills a w by h picture of
  RGBA bytes. The #line makes a compile error name the body's own line."
  [body]
  (str "#include <math.h>\n"
       "static unsigned char byte(float x) {\n"
       "  return x <= 0.0f ? 0 : x >= 1.0f ? 255 : (unsigned char) (x * 255.0f);\n"
       "}\n"
       "void render(unsigned char *out, int w, int h, float t) {\n"
       "  for (int py = 0; py < h; py++) {\n"
       "    for (int px = 0; px < w; px++) {\n"
       "      float u = (2.0f * px - w) / h, v = (2.0f * py - h) / h;\n"
       "      float r = 0.0f, g = 0.0f, b = 0.0f;\n"
       "      {\n#line 1 \"shader\"\n" body "\n      }\n"
       "      out[0] = byte(r); out[1] = byte(g); out[2] = byte(b); out[3] = 255;\n"
       "      out += 4;\n"
       "    }\n"
       "  }\n"
       "}\n"))

(defn shader
  "Compiles a shader body, or a key of shaders. Returns {:render pointer
  :code c}: keep the map for as long as the pointer is in use, since the
  code is freed once nothing holds :code."
  [body]
  (let [code (tcc/compile (ffi/auto-arena) (shader-source (get shaders body body)))]
    {:render (tcc/get-symbol code "render") :code code}))

(def ^:private window-source
  "#include <raylib.h>
   static unsigned char pixels[W * H * 4];
   static Texture2D texture;
   void open_window(void) {
     SetTraceLogLevel(LOG_WARNING);
     InitWindow(W * SCALE, H * SCALE, TITLE);
     SetTargetFPS(60);
     Image image = GenImageColor(W, H, BLACK);
     texture = LoadTextureFromImage(image);
     UnloadImage(image);
   }
   /* Draws one frame with render and says whether the window should close. */
   int frame(void (*render)(unsigned char *, int, int, float)) {
     render(pixels, W, H, (float) GetTime());
     UpdateTexture(texture, pixels);
     BeginDrawing();
     DrawTextureEx(texture, (Vector2){0, 0}, 0.0f, SCALE, WHITE);
     EndDrawing();
     return WindowShouldClose();
   }
   double seconds(void) { return GetTime(); }
   /* Where the mouse is, in the picture's pixels. */
   float pointer_x(void) { return GetMouseX() / (float) SCALE; }
   float pointer_y(void) { return GetMouseY() / (float) SCALE; }
   void close_window(void) {
     UnloadTexture(texture);
     CloseWindow();
   }")

(defn window
  "Compiles the raylib side: {:open! f :frame! f :seconds f :pointer f
  :close! f}. frame! takes a :render pointer, draws one frame and returns
  true when the window should close. A render function has the shape a shader
  has: void render(unsigned char *rgba, int w, int h, float t). pointer gives
  the mouse's place as [x y] in the picture's pixels."
  ([] (window "khachon shader"))
  ([title]
   (let [prefix (or (System/getenv "RAYLIB_PREFIX") "/opt/homebrew")
         code (tcc/compile (ffi/global-arena) window-source
                           {:defines {"W" (str width) "H" (str height) "SCALE" (str scale)
                                      "TITLE" (pr-str title)}
                            :include-paths [(str prefix "/include")]
                            :library-paths [(str prefix "/lib")]
                            :libraries ["raylib"]})
         open (ffi/pointer-fn [] :void)
         frame (ffi/pointer-fn [:pointer] :int)
         seconds (ffi/pointer-fn [] :double)
         close (ffi/pointer-fn [] :void)
         coordinate (ffi/pointer-fn [] :float)
         x-pointer (tcc/get-symbol code "pointer_x")
         y-pointer (tcc/get-symbol code "pointer_y")
         open-pointer (tcc/get-symbol code "open_window")
         frame-pointer (tcc/get-symbol code "frame")
         seconds-pointer (tcc/get-symbol code "seconds")
         close-pointer (tcc/get-symbol code "close_window")]
     {:open! (fn [] (open open-pointer))
      :frame! (fn [render] (not (zero? (frame frame-pointer render))))
      :seconds (fn [] (seconds seconds-pointer))
      :pointer (fn [] [(coordinate x-pointer) (coordinate y-pointer)])
      :close! (fn [] (close close-pointer))})))

(defn- try-shader
  "A shader for body, or nil with the compiler's message printed."
  [body]
  (try
    (shader body)
    (catch ExceptionInfo e
      (println (ex-message e))
      nil)))

(defn- from-file
  "Returns a function of the current shader that gives the shader to draw
  with: a new one when the file has changed and compiles, else the same."
  [path]
  (let [file (io/file path)
        seen (atom nil)]
    (fn [current]
      (let [modified (.lastModified file)]
        (if (= modified @seen)
          current
          (do (reset! seen modified)
              (if-let [fresh (try-shader (slurp file))]
                (do (println "compiled" path) fresh)
                current)))))))

(defn- cycling
  "Returns a function that gives the next built-in shader every few seconds."
  [seconds]
  (let [compiled (mapv (fn [k] [k (shader k)]) (keys shaders))
        shown (atom nil)]
    (fn [_]
      (let [[k s] (nth compiled (mod (quot (long (seconds)) 3) (count compiled)))]
        (when (not= k @shown)
          (reset! shown k)
          (println (name k)))
        s))))

(defn -main [& args]
  (let [limit (some parse-double args)
        path (first (remove parse-double args))
        {:keys [open! frame! seconds close!]} (window)
        choose (if path (from-file path) (cycling seconds))]
    (open!)
    (loop [current (or (choose nil) (shader :plasma))]
      (let [closing? (frame! (:render current))]
        (when-not (or closing? (and limit (>= (seconds) limit)))
          (recur (choose current)))))
    (close!)))
