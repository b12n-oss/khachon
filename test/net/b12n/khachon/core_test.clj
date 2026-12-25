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

(ns net.b12n.khachon.core-test
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [jolt.ffi :as ffi]
            [net.b12n.khachon.core :as tcc])
  (:import [clojure.lang ExceptionInfo]))

(defmacro run
  "Compiles src, calls its function f with args and returns the result.
  A macro because pointer-fn needs its types as literals."
  [src opts f argtypes rettype & args]
  `(ffi/with-open [arena# (ffi/confined-arena)]
     ((ffi/pointer-fn ~argtypes ~rettype)
      (tcc/get-symbol (tcc/compile arena# ~src ~opts) ~f)
      ~@args)))

(deftest locale-test
  (testing "a decimal number in C keeps its fraction in a locale with a decimal comma"
    (let [set-locale (fn [locale]
                       (run "#include <locale.h>
                             int f(const char *name) { return setlocale(LC_NUMERIC, name) != 0; }"
                            nil "f" [:string] :int locale))]
      (try
        (when (zero? (set-locale "nl_NL.UTF-8"))
          (println "Locale nl_NL.UTF-8 is not installed"))
        (is (= 1.5 (run "double f(void) { return 1.5; }" nil "f" [] :double)))
        (finally (set-locale ""))))))

(deftest compile-test
  (testing "several functions and a global variable come from one compile"
    (ffi/with-open [arena (ffi/confined-arena)]
      (let [code (tcc/compile arena "int counter = 5;
                                     int inc_counter(void) { return ++counter; }
                                     int dec_counter(void) { return --counter; }")
            call (ffi/pointer-fn [] :int)
            inc-counter #(call (tcc/get-symbol code "inc_counter"))
            dec-counter #(call (tcc/get-symbol code "dec_counter"))]
        (is (= [6 7 6] [(inc-counter) (inc-counter) (dec-counter)]))
        (is (= 6 (ffi/read (ffi/reinterpret (tcc/get-symbol code "counter") 4) :int)))
        (is (thrown-with-msg? ExceptionInfo #"Symbol not found: missing"
                              (tcc/get-symbol code "missing"))))))
  (testing "a struct is passed and returned by value"
    (ffi/with-open [arena (ffi/confined-arena)]
      (let [point (ffi/layout [:struct [[:x :int] [:y :int]]])
            in (ffi/alloc arena point)
            out (ffi/alloc arena point)
            code (tcc/compile arena "struct point { int x, y; };
                                     struct point swap(struct point p) { struct point q = {p.y, p.x}; return q; }")
            swap (ffi/pointer-fn [[:by-value [:struct [[:x :int] [:y :int]]]]]
                                 [:by-value [:struct [[:x :int] [:y :int]]]])]
        (ffi/write in point {:x 1 :y 2})
        (swap (tcc/get-symbol code "swap") out in)
        (is (= {:x 2 :y 1} (ffi/read out point))))))
  (testing "a system header and the C library are available"
    (is (= 3 (run "#include <string.h>
                   int len(const char *s) { return strlen(s); }"
                  nil "len" [:string] :int "abc"))))
  (testing ":defines sets preprocessor symbols"
    (is (= 42 (run "#ifdef FLAG
                    int f(void) { return N; }
                    #endif"
                   {:defines {"N" 42 "FLAG" nil}} "f" [] :int))))
  (testing ":include-paths and :files use other files"
    (fs/with-temp-dir [dir {}]
      (spit (str (fs/path dir "seven.h")) "int seven(void);")
      (spit (str (fs/path dir "seven.c")) "int seven(void) { return 7; }")
      (is (= 14 (run "#include \"seven.h\"
                      int f(void) { return seven() * 2; }"
                     {:include-paths [dir] :files [(fs/path dir "seven.c")]} "f" [] :int)))))
  (testing ":options sets command line options"
    (is (= 9 (run "int f(void) { return N; }" {:options "-DN=9"} "f" [] :int))))
  (testing "a warning is printed to *err*"
    (let [err (java.io.StringWriter.)]
      (binding [*err* err]
        (run "int f(void) { char *p = 1; return p != 0; }" nil "f" [] :int))
      (is (str/includes? (str err) "warning:"))))
  (testing "an unknown library throws"
    (is (thrown-with-msg? ExceptionInfo #"library 'nosuchlib' not found"
                          (run "int f(void) { return 1; }" {:libraries ["nosuchlib"]} "f" [] :int))))
  (testing "a value in :externs that is not a pointer throws"
    (is (thrown-with-msg? ExceptionInfo #"Not a pointer or a function of khachon/defn: g"
                          (run "int f(void) { return 1; }" {:externs {"g" str}} "f" [] :int)))))

(deftest failure-leaves-nothing-test
  (let [before (:live (tcc/stats))]
    (dotimes [_ 20]
      (is (thrown? ExceptionInfo
                   (ffi/with-open [arena (ffi/confined-arena)]
                     (tcc/compile arena "int f(void) { return x; }")))))
    (is (= before (:live (tcc/stats))))))

(deftest compile-error-data-test
  (let [src "int broken(void) { return x; }"
        e (try (ffi/with-open [arena (ffi/confined-arena)] (tcc/compile arena src))
               (catch ExceptionInfo e e))]
    (is (= ::tcc/compile-error (:type (ex-data e))))
    (is (= src (:src (ex-data e))))
    (is (= 1 (count (:messages (ex-data e)))))
    (is (str/includes? (first (:messages (ex-data e))) "error: 'x' undeclared"))))

(deftest closed-test
  (let [code (ffi/with-open [arena (ffi/confined-arena)]
               (tcc/compile arena "int f(void) { return 1; }"))]
    (is (= ::tcc/closed (:type (ex-data (try (tcc/get-symbol code "f")
                                             (catch ExceptionInfo e e))))))))

(deftest unknown-option-test
  (is (thrown-with-msg? ExceptionInfo #":include-path"
                        (ffi/with-open [arena (ffi/confined-arena)]
                          (tcc/compile arena "int f(void) { return 1; }" {:include-path ["x"]})))))

(deftest two-threads-test
  (let [good (future (ffi/with-open [arena (ffi/confined-arena)]
                       (dotimes [_ 30] (tcc/compile arena "int g(void) { return 7; }"))
                       :ok))
        bad (future (vec (for [_ (range 30)]
                           (try (ffi/with-open [arena (ffi/confined-arena)]
                                  (tcc/compile arena "int b(void) { return y; }"))
                                (catch ExceptionInfo e (:messages (ex-data e)))))))]
    (is (= :ok @good))
    (is (every? #(and (= 1 (count %)) (str/includes? (first %) "'y' undeclared")) @bad))))

(deftest load-failure-is-not-remembered-test
  (testing "after a failed load, the next use tries again, so `jolt native` then retry works in one REPL"
    ;; A process of its own: this one has loaded libtcc already.
    (let [form '(do (require '[jolt.ffi :as ffi]
                             '[net.b12n.khachon.core :as tcc]
                             '[net.b12n.khachon.native :as native])
                    (let [real native/load!
                          calls (atom 0)
                          compile-one #(ffi/with-open [arena (ffi/confined-arena)]
                                         (tcc/compile arena "int f(void) { return 1; }")
                                         :compiled)]
                      (with-redefs [native/load! (fn []
                                                   (if (= 1 (swap! calls inc))
                                                     (throw (ex-info "not built" {}))
                                                     (real)))]
                        (println (try (compile-one) (catch Exception e (ex-message e))))
                        (println (try (compile-one) (catch Exception e (ex-message e)))))))
          {:keys [out exit]} (p/shell {:out :string :err :string :continue true}
                                      "jolt" "-A:test" "-e" (pr-str form))]
      (is (zero? exit))
      (is (= ["not built" ":compiled"] (take-last 2 (str/split-lines (str/trim out))))))))
