;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.all
  "Runs every example in turn. `jolt examples` calls this."
  (:require [khachon.examples.brainfuck :as brainfuck]
            [khachon.examples.build-flags :as build-flags]
            [khachon.examples.checksum :as checksum]
            [khachon.examples.collatz :as collatz]
            [khachon.examples.counters :as counters]
            [khachon.examples.expr :as expr]
            [khachon.examples.mandelbrot :as mandelbrot]
            [khachon.examples.primes :as primes]
            [khachon.examples.probe :as probe]
            [khachon.examples.sort :as sort]
            [khachon.examples.terminal-width :as terminal-width]))

(def examples
  [["mandelbrot" mandelbrot/-main]
   ["terminal-width" terminal-width/-main]
   ["collatz" collatz/-main]
   ["sort" sort/-main]
   ["primes" primes/-main]
   ["counters" counters/-main]
   ["checksum" checksum/-main]
   ["build-flags" build-flags/-main]
   ["brainfuck" brainfuck/-main]
   ["expr" expr/-main]
   ["probe" probe/-main]])

(defn -main [& _]
  (doseq [[title run] examples]
    (println (str "== " title))
    (run)))
