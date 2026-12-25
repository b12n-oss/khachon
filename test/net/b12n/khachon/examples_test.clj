;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.examples-test
  "Each example under examples/ gives the answer its README entry shows."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [net.b12n.khachon.examples.build-flags :as build-flags]
            [net.b12n.khachon.examples.checksum :as checksum]
            [net.b12n.khachon.examples.collatz :as collatz]
            [net.b12n.khachon.examples.counters :as counters]
            [net.b12n.khachon.examples.mandelbrot :as mandelbrot]
            [net.b12n.khachon.examples.primes :as primes]
            [net.b12n.khachon.examples.sort :as sort]
            [net.b12n.khachon.examples.terminal-width :as terminal-width]))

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
