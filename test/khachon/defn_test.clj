;; Copyright (c) 2026 Burin Choomnuan
;; Portions ported from babashka.tinycc
;; (https://github.com/babashka/babashka.tinycc),
;; Copyright (c) 2026 Michiel Borkent, MIT License. See NOTICE.
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.defn-test
  (:require [clojure.test :refer [deftest is testing]]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc])
  (:import [clojure.lang ExceptionInfo]))

(tcc/defn add
  "Adds two ints."
  [:int :int] :int
  "int add(int a, int b) { return a + b; }")

(tcc/defn sum-squares {:externs {"square" (ffi/callback (ffi/global-arena) (fn [x] (* x x)) [:int] :int)}}
  [:int] :int
  "int square(int);
   int sum_squares(int n) {
     int sum = 0;
     for (int i = 1; i <= n; i++) sum += square(i);
     return sum;
   }")

(tcc/defn positive? [:int] :bool
  "_Bool positive_QMARK_(int x) { return x > 0; }")

(tcc/defn ^:private renamed {:symbol "original" :defines {"N" 3}} [] :int
  "int original(void) { return N; }")

(tcc/defn twice {:externs {"add" add}} [:int] :int
  "int add(int, int);
   int twice(int a) { return add(a, a); }")

(defn- call
  "Calls the current value of the var sym in this namespace."
  [sym & args]
  (apply (deref (ns-resolve 'khachon.defn-test sym)) args))

(defmacro ^:private in-this-ns [& body]
  `(binding [*ns* (the-ns 'khachon.defn-test)] ~@body))

(deftest defn-test
  (testing "a C function is callable from Clojure"
    (is (= 3 (add 1 2))))
  (testing "the docstring and metadata are on the var"
    (is (= "Adds two ints." (:doc (meta #'add))))
    (is (:private (meta #'renamed)))
    (is (not (contains? (meta #'renamed) :defines))))
  (testing "the name is munged to a C name"
    (is (true? (positive? 1))))
  (testing "C calls Clojure"
    (is (= 14 (sum-squares 3))))
  (testing ":symbol sets the C name"
    (is (= 3 (renamed))))
  (testing "C calls a khachon function"
    (is (= 10 (twice 5))))
  (testing "an error contains the C name and line"
    (is (thrown-with-msg? ExceptionInfo #"broken:2: error: 'x' undeclared"
                          (in-this-ns (eval `(tcc/defn ~'broken [] :int "int broken(void) {\n return x;\n}"))))))
  (testing "ex-data of an error has the type, code and messages"
    (let [src "int broken(void) { return x; }"
          e (try (in-this-ns (eval `(tcc/defn ~'broken [] :int ~src)))
                 (catch Exception e (first (filter ex-data (iterate ex-cause e)))))]
      (is (= {:type ::tcc/compile-error :src src :messages ["broken:1: error: 'x' undeclared"]}
             (ex-data e)))))
  (testing "a name that is not in the C code throws"
    (is (thrown-with-msg? ExceptionInfo #"Symbol not found: other"
                          (in-this-ns (eval `(tcc/defn ~'other [] :int "int f(void) { return 1; }"))))))
  (testing "the wrong number of arguments to the macro throws"
    (is (thrown-with-msg? Exception #"needs argtypes, a return type and C code"
                          (in-this-ns (eval `(tcc/defn ~'short [] :int)))))))

(defn increment [x] (inc x))

(deftest redefinition-test
  (testing "C calls the old function until its defn is evaluated again"
    (in-this-ns
      (let [callee #(eval `(tcc/defn ~'callee [] :int ~(str "int callee(void) { return " % "; }")))
            caller #(eval '(khachon.core/defn caller {:externs {"callee" callee}} [] :int
                             "int callee(void); int caller(void) { return callee(); }"))]
        (callee 1)
        (caller)
        (callee 2)
        (is (= [2 1] [(call 'callee) (call 'caller)]))
        (is (thrown? Exception (callee "x")))
        (is (= 2 (call 'callee)))
        (caller)
        (is (= 2 (call 'caller))))))
  (testing "C calls the new root value of a var in a callback"
    (ffi/with-open [arena (ffi/confined-arena)]
      ;; jolt.ffi/callback takes a function, not a var (jolt v0.8.36), so the
      ;; wrapper is what looks the var up on each call.
      (let [callback (ffi/callback arena (fn [x] (increment x)) [:int] :int)
            code (tcc/compile arena "int g(int); int f(int x) { return g(x); }" {:externs {"g" callback}})
            f (ffi/pointer-fn [:int] :int)
            p (tcc/get-symbol code "f")]
        (is (= 6 (f p 5)))
        (with-redefs [increment (fn [x] (* 10 x))]
          (is (= 50 (f p 5))))))))

(defn- settle!
  "Collects and drains until pred holds or the rounds run out, ten unless
  given. Returns pred's last value."
  ([pred] (settle! pred 10))
  ([pred rounds]
   (loop [n 0]
     (System/gc)
     (ffi/drain-auto-arenas!)
     (or (pred) (when (< n rounds) (recur (inc n)))))))

(deftest release-after-redefinition-test
  (let [before (do (settle! (constantly false)) (:live (tcc/stats)))]
    (in-this-ns
      (dotimes [i 200]
        (eval `(tcc/defn ~'churn [] :int ~(str "int churn(void) { return " i "; }")))))
    (is (= 199 (call 'churn)))
    ;; One state is the live churn. Jolt keeps a few more reachable for a
    ;; while (2 to 4 measured, the same after 2400 redefinitions as after
    ;; 200), so the bound is a handful and not exactly one.
    ;; The count goes in the assertion itself, so a failure says how many
    ;; states were still live and not only that the bound didn't hold.
    (let [after-ten (do (settle! #(<= (:live (tcc/stats)) (+ before 8)))
                        (- (:live (tcc/stats)) before))
          left (do (settle! #(<= (:live (tcc/stats)) (+ before 8)) 60)
                   (- (:live (tcc/stats)) before))]
      (println "release-after-redefinition: left after ten rounds" after-ten "and after sixty more" left)
      (is (<= left 8)))))

(defn- freed-flag
  "The atom that turns true when the code behind the var sym is freed. Only
  the atom is returned, so holding it keeps nothing alive."
  [sym]
  (::tcc/closed (::tcc/code (meta (deref (ns-resolve 'khachon.defn-test sym))))))

(deftest externs-keep-old-code-alive-test
  (in-this-ns
    (eval '(khachon.core/defn callee2 [] :int "int callee2(void) { return 1; }"))
    (eval '(khachon.core/defn caller2 {:externs {"callee2" callee2}} [] :int
             "int callee2(void); int caller2(void) { return callee2(); }")))
  (let [old-callee (freed-flag 'callee2)
        old-caller (freed-flag 'caller2)]
    (in-this-ns
      (eval '(khachon.core/defn callee2 [] :int "int callee2(void) { return 2; }")))
    (settle! (constantly false))
    (testing "the caller keeps the code it linked against alive, and still runs it"
      (is (false? @old-callee))
      (is (= [2 1] [(call 'callee2) (call 'caller2)])))
    (in-this-ns
      (eval '(khachon.core/defn caller2 {:externs {"callee2" callee2}} [] :int
               "int callee2(void); int caller2(void) { return callee2(); }")))
    (testing "once the caller is redefined, the old caller and the old callee are freed"
      (is (= 2 (call 'caller2)))
      (is (settle! #(and @old-caller @old-callee))))))

(def ^:private depth (atom 0))

(def running-callback
  (ffi/callback (ffi/global-arena)
                (fn [x]
                  (when (= 1 (swap! depth inc))
                    ;; Redefine the function that is running right now, then
                    ;; give the collector every chance to free its old code.
                    (in-this-ns
                      (eval '(khachon.core/defn looper [:int] :int
                               "int looper(int n) { return 1000; }")))
                    (settle! (constantly false)))
                  x)
                [:int] :int))

(tcc/defn looper {:externs {"cb" running-callback}} [:int] :int
  "int cb(int);
   int looper(int n) { int s = 0; for (int i = 0; i < n; i++) s += cb(i); return s; }")

(deftest running-code-survives-redefinition-test
  (testing "a call that is in C when its var is redefined finishes in the old code"
    (reset! depth 0)
    ;; Called through the var and not through a local: a local would keep
    ;; the old function, and so its code, reachable for the whole call.
    (is (= 45 (looper 10)))
    (is (= 1000 (call 'looper 10)))))
