;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.examples.all
  "Runs every example in turn. `jolt examples` calls this."
  (:require [net.b12n.khachon.examples.build-flags :as build-flags]
            [net.b12n.khachon.examples.checksum :as checksum]
            [net.b12n.khachon.examples.collatz :as collatz]
            [net.b12n.khachon.examples.counters :as counters]
            [net.b12n.khachon.examples.mandelbrot :as mandelbrot]
            [net.b12n.khachon.examples.primes :as primes]
            [net.b12n.khachon.examples.sort :as sort]
            [net.b12n.khachon.examples.terminal-width :as terminal-width]))

(def examples
  [["mandelbrot" mandelbrot/-main]
   ["terminal-width" terminal-width/-main]
   ["collatz" collatz/-main]
   ["sort" sort/-main]
   ["primes" primes/-main]
   ["counters" counters/-main]
   ["checksum" checksum/-main]
   ["build-flags" build-flags/-main]])

(defn -main [& _]
  (doseq [[title run] examples]
    (println (str "== " title))
    (run)))
