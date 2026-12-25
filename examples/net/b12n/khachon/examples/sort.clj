;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.examples.sort
  "Sort an array with C's qsort, with the order decided by a Jolt function.
  C calls back into Jolt for every comparison."
  (:require [jolt.ffi :as ffi]
            [net.b12n.khachon.core :as tcc]))

(defn by-last-digit
  "Orders ints by their last digit, then by value."
  [a b]
  (compare [(mod a 10) a] [(mod b 10) b]))

(tcc/defn sort-ints
  {:externs {"order" (ffi/callback (ffi/global-arena)
                                   (fn [a b] (by-last-digit a b))
                                   [:int :int] :int)}}
  [:pointer :int] :void
  "#include <stdlib.h>
   int order(int, int);
   static int compare(const void *a, const void *b) {
     return order(*(const int *) a, *(const int *) b);
   }
   void sort_ints(int *xs, int n) { qsort(xs, n, sizeof(int), compare); }")

(defn sorted [xs]
  (ffi/with-alloc [p (* 4 (count xs))]
    (ffi/write-array p :int (int-array xs))
    (sort-ints p (count xs))
    (vec (ffi/read-array p :int (count xs)))))

(defn -main [& _]
  (println (sorted [31 4 15 92 65 35 89 79 3 23])))
