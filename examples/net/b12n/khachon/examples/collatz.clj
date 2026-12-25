;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.examples.collatz
  "The Quickstart function: how many steps the Collatz rule takes to bring a
  number down to 1. Halve an even number, and turn an odd n into 3n + 1."
  (:require [net.b12n.khachon.core :as tcc]))

(tcc/defn collatz-steps [:long] :int
  "int collatz_steps(long n) {
     int steps = 0;
     while (n != 1) {
       n = n % 2 ? 3 * n + 1 : n / 2;
       steps++;
     }
     return steps;
   }")

(defn -main [& _]
  (println (collatz-steps 27)))
