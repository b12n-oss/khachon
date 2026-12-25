;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.native-test
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [clojure.java.io :as io]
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

(deftest failed-build-keeps-the-install-test
  (testing "a checkout without the pinned commit fails by name and leaves the working build alone"
    (fs/with-temp-dir [dir {}]
      (p/shell {:dir (str dir) :out :string :err :string} "git" "init" "-q")
      (let [installed (:path (native/find-library {}))
            {:keys [out err exit]} (p/shell {:out :string :err :string :continue true
                                             :extra-env {"KHACHON_TINYCC_SRC" (str dir)}}
                                            "jolt" "-A:dev" "-m" "net.b12n.khachon.native-build")]
        (is (not (zero? exit)))
        (is (str/includes? (str out err) (subs (:sha native/pin) 0 12)))
        (is (.exists (io/file installed)))))))
