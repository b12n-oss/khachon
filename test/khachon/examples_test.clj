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
            [khachon.examples.boids :as boids]
            [khachon.examples.brainfuck :as brainfuck]
            [khachon.examples.build-flags :as build-flags]
            [khachon.examples.checksum :as checksum]
            [khachon.examples.collatz :as collatz]
            [khachon.examples.counters :as counters]
            [khachon.examples.expr :as expr]
            [khachon.examples.julia :as julia]
            [khachon.examples.life :as life]
            [khachon.examples.mandelbrot :as mandelbrot]
            [khachon.examples.primes :as primes]
            [khachon.examples.probe :as probe]
            [khachon.examples.scope :as scope]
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
  (testing "the ball shader finds sky, ball and floor down the middle of a picture"
    (let [picture (partition 4 (pixels (:ball shader/shaders) 32 18))
          at (fn [x y] (nth picture (+ x (* 32 y))))
          [sky-r _ sky-b] (at 16 0)
          [ball-r ball-g ball-b] (at 16 9)
          [floor-r floor-g floor-b] (at 16 17)]
      (is (> sky-b sky-r))
      (is (> ball-r ball-g ball-b))
      (is (> floor-g floor-r))
      (is (> floor-g floor-b))))
  (testing "the built-in shaders compile"
    (is (every? :render (map shader/shader (keys shader/shaders)))))
  (testing "a mistake in a body is reported at the body's own line"
    (is (thrown-with-msg? ExceptionInfo #"shader:2: error: 'oops' undeclared"
                          (shader/shader "r = 1.0f;\ng = oops;")))))

(defn- generations
  "The live cells after n generations of rule on an 8 by 8 grid that starts
  with the cells at places alive."
  [rule places n]
  (let [cells (life/grid 8 8)
        {:keys [step!]} (life/stepper rule 8 8)]
    (try
      (life/set-alive! cells 8 places)
      (dotimes [_ n] (step! cells))
      (life/alive cells 8 8)
      (finally (ffi/free cells)))))

(deftest life-test
  (testing "a rule is read as neighbour counts"
    (is (= {:born #{3 6} :survive #{2 3}} (life/parse-rule "B36/S23")))
    (is (thrown-with-msg? ExceptionInfo #"not a rule" (life/parse-rule "23/3"))))
  (testing "in Life a glider moves one cell down and right every four generations"
    (let [glider #{[1 0] [2 1] [0 2] [1 2] [2 2]}]
      (is (= (set (map (fn [[x y]] [(inc x) (inc y)]) glider))
             (generations "B3/S23" glider 4)))))
  (testing "a blinker turns and turns back, and the grid wraps at its edges"
    (is (= #{[0 0] [0 1] [0 7]} (generations "B3/S23" #{[7 0] [0 0] [1 0]} 1)))
    (is (= #{[7 0] [0 0] [1 0]} (generations "B3/S23" #{[7 0] [0 0] [1 0]} 2))))
  (testing "another rule gives another world from the same cells: in Seeds the
            pair dies and its neighbours on both sides are born, one side
            through the edge"
    (is (= #{[1 0] [1 1] [7 0] [7 1]} (generations "B2/S" #{[0 0] [0 1]} 1)))))

(deftest scope-test
  (let [{:keys [ring cursor size] :as memory} (scope/shared)
        {:keys [fill set-freq!]} (synth/voice :square memory)
        call (ffi/pointer-fn [:pointer :uint32] :void)
        scratch (ffi/alloc (* 4 8))]
    (try
      (testing "a voice given a ring copies what it plays there and moves the cursor"
        (set-freq! (/ synth/sample-rate 4))
        (call fill scratch 8)
        (is (= [1.0 1.0 -1.0 -1.0 1.0 1.0 -1.0 -1.0]
               (mapv #(ffi/read ring :float (* 4 %)) (range 8))))
        (is (= 8 (ffi/read cursor :int 0)))
        (is (= 4096 size)))
      (testing "the picture, compiled apart, draws a trace from the same ring"
        (let [{:keys [render]} (scope/renderer memory)
              draw (ffi/pointer-fn [:pointer :int :int :float] :void)
              picture (ffi/alloc (* 4 64 32))]
          (try
            (draw render picture 64 32 0.0)
            (let [reds (set (map #(ffi/read picture :uint8 (* 4 %)) (range (* 64 32))))]
              (is (contains? reds 240))
              (is (contains? reds 23)))
            (finally (ffi/free picture)))))
      (finally (ffi/free scratch)))))

(defn- pair-after
  "Two birds after one step of a mood, read back from the C array."
  [mood a b]
  (let [birds (boids/flock 2)
        {:keys [step!]} (boids/stepper (merge {:cohere 0.0 :align 0.0 :separate 0.0} mood))]
    (try
      (boids/set-bird! birds 0 a)
      (boids/set-bird! birds 1 b)
      (step! birds 2)
      [(boids/bird birds 0) (boids/bird birds 1)]
      (finally (ffi/free birds)))))

(deftest boids-test
  (testing "Jolt writes a bird into the C array and reads the same bird back"
    (let [birds (boids/flock 3)]
      (try
        (boids/set-bird! birds 2 {:x 1.5 :y 2.5 :vx -0.5 :vy 0.25})
        (is (= {:x 1.5 :y 2.5 :vx -0.5 :vy 0.25} (boids/bird birds 2)))
        (is (= {:x 0.0 :y 0.0 :vx 0.0 :vy 0.0} (boids/bird birds 1)))
        (finally (ffi/free birds)))))
  (let [gap (fn [[a b]] (Math/abs (double (- (:x b) (:x a)))))
        still (fn [x] {:x x :y 50.0 :vx 0.0 :vy 0.0})]
    (testing "cohesion alone draws two birds in sight of each other together"
      (is (< (gap (pair-after {:cohere 0.05} (still 100.0) (still 110.0))) 10.0)))
    (testing "separation alone pushes two crowded birds apart"
      (is (> (gap (pair-after {:separate 0.1} (still 100.0) (still 103.0))) 3.0)))
    (testing "birds out of sight of each other are left alone"
      (is (= 60.0 (gap (pair-after {:cohere 0.05 :separate 0.1} (still 100.0) (still 160.0)))))))
  (testing "alignment alone turns two headings toward each other"
    (let [[a b] (pair-after {:align 0.5}
                            {:x 100.0 :y 50.0 :vx 1.5 :vy 0.0}
                            {:x 105.0 :y 50.0 :vx 0.0 :vy 1.5})]
      (is (pos? (+ (* (:vx a) (:vx b)) (* (:vy a) (:vy b)))))))
  (testing "a bird flees a hawk beside it"
    (let [birds (boids/flock 1)
          {:keys [step!]} (boids/stepper {:cohere 0.0 :align 0.0 :separate 0.0})]
      (try
        (boids/set-bird! birds 0 {:x 100.0 :y 50.0 :vx 0.0 :vy 0.0})
        (step! birds 1 [90.0 50.0])
        (is (> (:x (boids/bird birds 0)) 100.0))
        (finally (ffi/free birds))))))

(deftest julia-test
  (let [c (julia/constant)
        {:keys [render]} (julia/renderer c)
        draw (ffi/pointer-fn [:pointer :int :int :float] :void)
        picture (ffi/alloc (* 4 32 18))
        pixel (fn [x y] (mapv #(ffi/read picture :uint8 (+ % (* 4 (+ x (* 32 y))))) (range 3)))
        ground [23 53 42]]
    (try
      (testing "with c at zero the set is a disc: the middle stays and a corner flies off"
        (draw render picture 32 18 0.0)
        (is (= ground (pixel 16 9)))
        (is (not= ground (pixel 0 0))))
      (testing "the C reads the constant Jolt wrote: far from zero, nothing stays"
        (julia/set-c! c [2.0 2.0])
        (draw render picture 32 18 0.0)
        (is (not= ground (pixel 16 9))))
      (testing "a place in the picture maps to the point of the plane shown there"
        (is (= [0.0 0.0] (julia/pointer->c [160 90])))
        (is (= [0.0 -1.3] (julia/pointer->c [160 0]))))
      (finally (ffi/free picture) (ffi/free c)))))
