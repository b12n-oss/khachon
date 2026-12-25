(ns net.b12n.khachon.native-test
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [net.b12n.khachon.native :as native])
  (:import [clojure.lang ExceptionInfo]))

(deftest find-library-test
  (testing "the install directory is named for the pinned commit"
    (is (str/ends-with? (native/install-dir) "/.local/opt/khachon/tinycc-b7f9029d4683")))
  (testing "a missing override throws and names the variable"
    (is (thrown-with-msg? ExceptionInfo #"KHACHON_LIBTCC"
                          (native/find-library {"KHACHON_LIBTCC" "/nonexistent/libtcc.dylib"}))))
  (testing "nothing built yet says how to build it"
    (let [e (try (native/find-library {} "/nonexistent/prefix") (catch ExceptionInfo e e))]
      (is (str/includes? (ex-message e) "jolt native"))
      (is (str/includes? (ex-message e) "KHACHON_LIBTCC")))))

(deftest load-test
  (testing "the built library loads and its runtime directory is beside it"
    (let [{:keys [path tcc-dir]} (native/load!)]
      (is (.exists (io/file path)))
      (is (.exists (io/file tcc-dir "libtcc1.a")))
      (is (.exists (io/file tcc-dir "include" "tccdefs.h"))))))
