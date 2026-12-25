;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.examples.primes
  "Count the primes below a limit, in Jolt and in C, and time both. Don't
  expect much from moving a loop like this: TinyCC compiles fast and doesn't
  optimise, and Jolt compiles its own loops to native code."
  (:require [net.b12n.khachon.core :as tcc]))

(defn count-primes [limit]
  (loop [n 2 total 0]
    (if (>= n limit)
      total
      (recur (inc n)
             (if (loop [d 2]
                   (cond (> (* d d) n) true
                         (zero? (rem n d)) false
                         :else (recur (inc d))))
               (inc total)
               total)))))

(tcc/defn count-primes-c [:int] :int
  "int count_primes_c(int limit) {
     int total = 0;
     for (int n = 2; n < limit; n++) {
       int prime = 1;
       for (int d = 2; d * d <= n; d++)
         if (n % d == 0) { prime = 0; break; }
       total += prime;
     }
     return total;
   }")

(defn- timed [f]
  (let [start (System/nanoTime)
        result (f)]
    [result (quot (- (System/nanoTime) start) 1000000)]))

(defn -main [& _]
  (let [limit 2000000
        [jolt-count jolt-ms] (timed #(count-primes limit))
        [c-count c-ms] (timed #(count-primes-c limit))]
    (println "primes below" limit)
    (println "  Jolt:" jolt-count "in" jolt-ms "ms")
    (println "  C:   " c-count "in" c-ms "ms")))
