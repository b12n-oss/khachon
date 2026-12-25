;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.test-runner
  "Runs every khachon test namespace listed in test-namespaces, and exits
  non-zero on any failure or error. A new test namespace is added to the
  vector."
  (:require [clojure.test :as t]))

(def test-namespaces
  '[khachon.core-test
    khachon.defn-test
    khachon.examples-test
    khachon.native-test])

(defn -main [& _]
  (apply require test-namespaces)
  (let [{:keys [fail error]} (apply t/run-tests test-namespaces)]
    (System/exit (if (zero? (+ fail error)) 0 1))))
