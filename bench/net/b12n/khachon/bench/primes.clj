;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.bench.primes
  "Counts the primes below a limit by trial division. Plain Clojure with no
  dependencies, so the same file runs on Jolt, babashka and the JVM.")

(defn count-primes ^long [^long limit]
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

(defn rounds
  "Calls f n times. Answers [result first-ms best-ms]."
  [f n]
  (let [timed (fn [] (let [start (System/nanoTime)
                           result (f)]
                       [result (/ (- (System/nanoTime) start) 1000000.0)]))
        runs (vec (repeatedly n timed))]
    [(ffirst runs) (second (first runs)) (apply min (map second runs))]))

(defn report [label [result first-ms best-ms]]
  (println (format "%s count=%d first=%.0fms best=%.0fms" label result first-ms best-ms)))

(defn -main [& [limit times]]
  (let [limit (if limit (Long/parseLong limit) 2000000)
        times (if times (Long/parseLong times) 5)]
    (report "loop" (rounds #(count-primes limit) times))))
