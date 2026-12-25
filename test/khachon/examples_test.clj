;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples-test
  "Each example under examples/ gives the answer its README entry shows."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [jolt.ffi :as ffi]
            [khachon.examples.brainfuck :as brainfuck]
            [khachon.examples.build-flags :as build-flags]
            [khachon.examples.checksum :as checksum]
            [khachon.examples.collatz :as collatz]
            [khachon.examples.counters :as counters]
            [khachon.examples.expr :as expr]
            [khachon.examples.mandelbrot :as mandelbrot]
            [khachon.examples.primes :as primes]
            [khachon.examples.probe :as probe]
            [khachon.examples.shader :as shader]
            [khachon.examples.sort :as sort]
            [khachon.examples.synth :as synth]
            [khachon.examples.terminal-width :as terminal-width])
  (:import [clojure.lang ExceptionInfo]))

(deftest mandelbrot-test
  (let [lines (str/split-lines (mandelbrot/mandelbrot))]
    (is (= 23 (count lines)))
    (is (every? #(= 72 (count %)) lines))
    (is (= "   @@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@.."
           (str/trimr (nth lines 11))))))

(deftest terminal-width-test
  (is (<= 0 (terminal-width/terminal-width))))

(deftest collatz-test
  (is (= 111 (collatz/collatz-steps 27))))

(deftest sort-test
  (is (= [31 92 3 23 4 15 35 65 79 89]
         (sort/sorted [31 4 15 92 65 35 89 79 3 23]))))

(deftest primes-test
  (is (= 1229 (primes/count-primes 10000) (primes/count-primes-c 10000))))

(deftest counters-test
  (let [t (counters/ticket) i (counters/invoice)]
    (is (= (inc t) (counters/ticket)))
    (is (= (inc i) (counters/invoice)))
    (is (not= t i))))

(deftest checksum-test
  (is (= 0x414fa339 (checksum/checksum "The quick brown fox jumps over the lazy dog"))))

(deftest build-flags-test
  (is (= [42 210] [(build-flags/doubled 21) (build-flags/tenfold 21)])))

(deftest brainfuck-test
  (is (= "ABCDEFGHIJKLMNOPQRSTUVWXYZ" (brainfuck/run brainfuck/alphabet)))
  (is (= "khachon\n" (brainfuck/run (brainfuck/program-for "khachon\n"))))
  (is (thrown-with-msg? ExceptionInfo #"brackets" (brainfuck/run "+[")))
  (is (thrown-with-msg? ExceptionInfo #"brackets" (brainfuck/run "]+["))))

(deftest expr-test
  (is (= "((x * x) + sin(x))" (expr/c-expr '(+ (* x x) (sin x)))))
  (let [f (expr/compile-fn '(- (pow x 3) (/ x 2) 1))]
    (is (= [-1.0 -0.5 6.0] (map f [0 1 2]))))
  (is (thrown-with-msg? ExceptionInfo #"can't compile" (expr/c-expr '(launch x)))))

(deftest probe-test
  (is (= 8 (probe/c-sizeof "struct winsize" "sys/ioctl.h")))
  (is (= 2 (probe/c-offsetof "struct winsize" "ws_col" "sys/ioctl.h")))
  (is (= 4 (probe/c-value "1 << 2"))))

(defn- samples
  "The first n samples a synth voice writes at a quarter of the sample rate,
  so each sample is a quarter of a cycle on from the last."
  [wave n]
  (let [{:keys [fill set-freq! frames-played]} (synth/voice wave)
        call (ffi/pointer-fn [:pointer :uint32] :void)
        buffer (ffi/alloc (* 4 n))]
    (try
      (set-freq! (/ synth/sample-rate 4))
      (call fill buffer n)
      [(mapv #(ffi/read buffer :float (* 4 %)) (range n)) (frames-played)]
      (finally (ffi/free buffer)))))

(deftest synth-voice-test
  (testing "the voice fills a buffer when called as raylib would call it; no audio device needed"
    (let [[[a b c d] played] (samples :sine 4)]
      (is (= [0.0 1.0 -1.0] [a b d]))
      (is (< (abs c) 1e-6))
      (is (= 4 played)))
    (is (= [[1.0 1.0 -1.0 -1.0] 4] (samples :square 4))))
  (testing "a waveform can be any C expression over t"
    (is (= [0.0 0.125 0.25 0.375] (first (samples "0.5f * t" 4))))))

(defn- pixels
  "The RGBA bytes a shader body writes for a w by h picture at time zero."
  [body w h]
  (let [{:keys [render]} (shader/shader body)
        call (ffi/pointer-fn [:pointer :int :int :float] :void)
        buffer (ffi/alloc (* 4 w h))]
    (try
      (call render buffer w h 0.0)
      (mapv #(ffi/read buffer :uint8 %) (range (* 4 w h)))
      (finally (ffi/free buffer)))))

(deftest shader-test
  (testing "a body sets one pixel's colour, clamped to a byte; no window needed"
    (is (= [255 127 0 255] (pixels "r = 2.0f; g = 0.5f; b = -1.0f;" 1 1))))
  (testing "u runs left to right with zero in the middle"
    (is (= [0 0 0 255, 0 0 0 255, 255 0 0 255, 255 0 0 255]
           (pixels "r = u < 0.0f ? 0.0f : 1.0f;" 4 1))))
  (testing "the built-in shaders compile"
    (is (every? :render (map shader/shader (keys shader/shaders)))))
  (testing "a mistake in a body is reported at the body's own line"
    (is (thrown-with-msg? ExceptionInfo #"shader:2: error: 'oops' undeclared"
                          (shader/shader "r = 1.0f;\ng = oops;")))))
