;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns net.b12n.khachon.native
  "Finds the libtcc that `jolt native` built, and loads it.

  libtcc is a separate shared library. TinyCC is LGPL, so khachon never links
  it in or copies its source: the native task builds it from an unmodified
  checkout at the commit in resources/khachon/tinycc.edn.

  Search order:
    1. $KHACHON_LIBTCC, a path to a libtcc.dylib whose sibling tcc/ directory
       holds TinyCC's runtime files (libtcc1.a and include/)
    2. ~/.local/opt/khachon/tinycc-<first 12 of the sha>/lib/libtcc.dylib"
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [jolt.ffi :as ffi]))

(def pin
  "The TinyCC commit this version of khachon builds and expects:
  {:sha :version :url}."
  (edn/read-string (slurp (io/resource "khachon/tinycc.edn"))))

(def ^:private lib-name "libtcc.dylib")

(defn install-dir
  "The prefix `jolt native` installs into. It is named for the pinned commit,
  so a build of another commit is never loaded by mistake."
  []
  (str (System/getProperty "user.home")
       "/.local/opt/khachon/tinycc-" (subs (:sha pin) 0 12)))

(defn- located [path found-by]
  {:path path
   :tcc-dir (str (io/file (.getParentFile (io/file path)) "tcc"))
   :found-by found-by})

(defn find-library
  "Where libtcc is, as {:path p :tcc-dir d :found-by :env|:install}. Throws
  when $KHACHON_LIBTCC names a missing file, and when nothing is built yet.
  env is a map of environment variables and prefix an install directory; both
  default to the real ones."
  ([] (find-library (System/getenv)))
  ([env] (find-library env (install-dir)))
  ([env prefix]
   (if-let [p (get env "KHACHON_LIBTCC")]
     (if (.exists (io/file p))
       (located p :env)
       (throw (ex-info (str "KHACHON_LIBTCC is set to " p ", which doesn't exist")
                       {:path p})))
     (let [p (str prefix "/lib/" lib-name)]
       (if (.exists (io/file p))
         (located p :install)
         (throw (ex-info (str "khachon: libtcc isn't built yet. Run `jolt native` in a khachon"
                              " checkout, or set KHACHON_LIBTCC to a libtcc.dylib. Looked for " p)
                         {:path p})))))))

(defn supported-host!
  "Throws unless this is macOS on arm64, the one host khachon builds for."
  []
  (let [os (System/getProperty "os.name")
        arch (System/getProperty "os.arch")]
    (when-not (and (= "Mac OS X" os) (contains? #{"aarch64" "arm64"} arch))
      (throw (ex-info (str "khachon supports macOS on arm64 only, and this is " os " on " arch)
                      {:os os :arch arch})))))

(defonce ^:private loaded (atom nil))

(defn load!
  "Loads libtcc once per process and returns find-library's map."
  []
  (or @loaded
      (do (supported-host!)
          (let [{:keys [path] :as found} (find-library)]
            (try
              (ffi/load-library path)
              (catch Throwable e
                (throw (ex-info (str "khachon: couldn't load libtcc from " path
                                     ". Rebuild it with `jolt native` or set KHACHON_LIBTCC.")
                                {:path path} e))))
            (reset! loaded found)))))
