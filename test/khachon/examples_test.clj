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
            [clojure.test :refer [deftest is]]
            [khachon.examples.brainfuck :as brainfuck]
            [khachon.examples.build-flags :as build-flags]
            [khachon.examples.checksum :as checksum]
            [khachon.examples.collatz :as collatz]
            [khachon.examples.counters :as counters]
            [khachon.examples.expr :as expr]
            [khachon.examples.mandelbrot :as mandelbrot]
            [khachon.examples.primes :as primes]
            [khachon.examples.probe :as probe]
            [khachon.examples.sort :as sort]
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
