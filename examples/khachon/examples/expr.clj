;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.expr
  "Compile a Clojure form to a C function at run time. The form is data, so
  Jolt can walk it and write the C that TinyCC then compiles."
  (:require [clojure.string :as str]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc]))

(def ^:private infix '{+ "+" - "-" * "*" / "/"})

(def ^:private calls
  "Clojure name to the math.h function, with how many arguments it takes."
  '{sin ["sin" 1] cos ["cos" 1] tan ["tan" 1] sqrt ["sqrt" 1] exp ["exp" 1]
    log ["log" 1] abs ["fabs" 1] pow ["pow" 2]})

(defn c-expr
  "The C expression for form, over one variable x. A form is a number, the
  symbol x, or a list of an operator and its arguments."
  [form]
  (cond
    (number? form) (str (double form))
    (= 'x form) "x"
    (seq? form)
    (let [[op & args] form
          cs (map c-expr args)]
      (cond
        (and (= '- op) (= 1 (count cs))) (str "(-" (first cs) ")")
        (and (infix op) (<= 2 (count cs))) (str "(" (str/join (str " " (infix op) " ") cs) ")")
        (and (calls op) (= (second (calls op)) (count cs)))
        (str (first (calls op)) "(" (str/join ", " cs) ")")
        :else (throw (ex-info (str "expr: can't compile " (pr-str form)) {:form form}))))
    :else (throw (ex-info (str "expr: can't compile " (pr-str form)) {:form form}))))

(defn c-source [form]
  (str "#include <math.h>\ndouble f(double x) { return " (c-expr form) "; }\n"))

(defn compile-fn
  "A Jolt function of x that runs form as compiled C. The code goes in the
  global arena, so it stays for the life of the process."
  [form]
  (let [call (ffi/pointer-fn [:double] :double)
        pointer (tcc/get-symbol (tcc/compile (ffi/global-arena) (c-source form)) "f")]
    (fn [x] (call pointer (double x)))))

(defn -main [& _]
  (let [form '(+ (* x x) (sin x))
        f (compile-fn form)]
    (println (pr-str form))
    (print (c-source form))
    (doseq [x [0 1 2 3]]
      (println "  f(" x ") =" (f x)))))
