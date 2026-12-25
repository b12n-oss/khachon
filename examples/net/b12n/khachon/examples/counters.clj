;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.examples.counters
  "C state that lasts between calls. Each tcc/defn is compiled on its own, so
  two functions with a static of the same name each get their own."
  (:require [net.b12n.khachon.core :as tcc]))

(tcc/defn ticket [] :int
  "static int last = 0;
   int ticket(void) { return ++last; }")

(tcc/defn invoice [] :int
  "static int last = 999;
   int invoice(void) { return ++last; }")

(defn -main [& _]
  (println [(ticket) (ticket) (invoice) (ticket) (invoice)]))
