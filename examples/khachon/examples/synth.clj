;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.synth
  "A small synth on raylib's audio stream. raylib asks for samples from an
  audio thread of its own, through a C function pointer. The function here is
  plain C compiled by TinyCC, so no Jolt code runs on that thread: Jolt only
  sets the pitch and swaps the waveform from the main thread.

  Needs raylib (`brew install raylib`). Set RAYLIB_PREFIX when it isn't under
  /opt/homebrew. Run it with `jolt examples:synth`, or `jolt examples:synth 0`
  for no sound.

  A voice's code goes in the global arena and is never freed. The audio
  thread may be inside it at any moment, so there is no safe time to free it."
  (:require [jolt.ffi :as ffi]
            [khachon.core :as tcc]))

(def sample-rate 44100)

(def waves
  "Waveforms as C expressions over t, the phase, which runs from 0 to 1."
  {:sine "sinf(6.2831853f * t)"
   :square "(t < 0.5f ? 1.0f : -1.0f)"
   :triangle "(1.0f - 4.0f * fabsf(t - 0.5f))"
   :saw "(2.0f * t - 1.0f)"})

(def ^:private voice-source
  "#include <math.h>
   static float freq = 440.0f, phase = 0.0f;
   static long played = 0;
   #ifdef SCOPE
   /* Memory the scope example shares with its picture: the last SCOPE
      samples played, and where the next one goes. */
   extern float scope_ring[];
   extern int scope_cursor[];
   #endif
   void set_freq(float hz) { freq = hz; }
   long frames_played(void) { return played; }
   void fill(void *buffer, unsigned int frames) {
     float *out = buffer;
     for (unsigned int i = 0; i < frames; i++) {
       float t = phase;
       out[i] = WAVE;
   #ifdef SCOPE
       scope_ring[scope_cursor[0]] = out[i];
       scope_cursor[0] = (scope_cursor[0] + 1) % SCOPE;
   #endif
       phase += freq / RATE;
       if (phase >= 1.0f) phase -= 1.0f;
     }
     played += frames;
   }")

(defn- voice-with [_wave opts]
  (let [code (tcc/compile (ffi/global-arena) voice-source opts)
        set-freq (ffi/pointer-fn [:float] :void)
        frames-played (ffi/pointer-fn [] :long)
        set-freq-pointer (tcc/get-symbol code "set_freq")
        frames-played-pointer (tcc/get-symbol code "frames_played")]
    {:fill (tcc/get-symbol code "fill")
     :set-freq! (fn [hz] (set-freq set-freq-pointer (float hz)))
     :frames-played (fn [] (frames-played frames-played-pointer))}))

(defn voice
  "Compiles a voice for a waveform, a key of waves or a C expression over t.
  Returns {:fill pointer :set-freq! f :frames-played f}. fill is what raylib
  calls: void fill(void *buffer, unsigned int frames), mono 32-bit floats.

  With {:ring pointer :cursor pointer :size n}, the voice also copies each
  sample into a ring of n floats and keeps the next index in the int at
  cursor. The scope example draws from that ring."
  ([wave] (voice wave nil))
  ([wave {:keys [ring cursor size]}]
   (voice-with wave (cond-> {:defines {"WAVE" (get waves wave wave)
                                       "RATE" (str sample-rate ".0f")}}
                      ring (assoc-in [:defines "SCOPE"] (str size))
                      ring (assoc :externs {"scope_ring" ring "scope_cursor" cursor})))))

(def ^:private player-source
  "#include <raylib.h>
   static AudioStream stream;
   void start(AudioCallback fill, float volume) {
     SetTraceLogLevel(LOG_WARNING);
     InitAudioDevice();
     SetMasterVolume(volume);
     stream = LoadAudioStream(RATE, 32, 1);
     SetAudioStreamCallback(stream, fill);
     PlayAudioStream(stream);
   }
   void use(AudioCallback fill) { SetAudioStreamCallback(stream, fill); }
   void stop(void) {
     StopAudioStream(stream);
     UnloadAudioStream(stream);
     CloseAudioDevice();
   }")

(defn player
  "Compiles the raylib side: {:start! f :use! f :stop! f}. start! takes a
  voice's fill pointer and a volume from 0 to 1, use! swaps in another fill
  pointer while the stream plays, and stop! closes the audio device."
  []
  (let [prefix (or (System/getenv "RAYLIB_PREFIX") "/opt/homebrew")
        code (tcc/compile (ffi/global-arena) player-source
                          {:defines {"RATE" (str sample-rate)}
                           :include-paths [(str prefix "/include")]
                           :library-paths [(str prefix "/lib")]
                           :libraries ["raylib"]})
        start (ffi/pointer-fn [:pointer :float] :void)
        use (ffi/pointer-fn [:pointer] :void)
        stop (ffi/pointer-fn [] :void)
        start-pointer (tcc/get-symbol code "start")
        use-pointer (tcc/get-symbol code "use")
        stop-pointer (tcc/get-symbol code "stop")]
    {:start! (fn [fill volume] (start start-pointer fill (float volume)))
     :use! (fn [fill] (use use-pointer fill))
     :stop! (fn [] (stop stop-pointer))}))

(def ^:private scale
  "C major from middle C, in hertz."
  [261.63 293.66 329.63 349.23 392.00 440.00 493.88 523.25])

(defn -main [& [volume]]
  (let [volume (if volume (parse-double volume) 0.2)
        {:keys [start! use! stop!]} (player)
        voices (mapv (fn [wave] [wave (voice wave)]) [:sine :triangle :square :saw])]
    (start! (:fill (second (first voices))) volume)
    (doseq [[wave {:keys [fill set-freq! frames-played]}] voices]
      (set-freq! (first scale))
      (use! fill)
      (doseq [hz scale]
        (set-freq! hz)
        (Thread/sleep 120))
      (println (name wave) "played" (frames-played) "frames"))
    (stop!)))
