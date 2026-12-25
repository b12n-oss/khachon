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

(ns net.b12n.khachon.native-build
  "Builds libtcc and TinyCC's runtime files from the pinned commit. Run it
  with `jolt native`.

  The source is exported with `git archive` from a local TinyCC checkout
  ($KHACHON_TINYCC_SRC, else ~/dev/b12n-oss/TinyCC--tinycc), so that checkout
  is never moved or dirtied. With neither, the commit is fetched from the
  pinned URL.

  libtcc is compiled from libtcc.c as ONE source file. TinyCC's own Makefile
  links its dylib with -flat_namespace and exports every internal global, and
  on macOS one of them (parse_flags) then binds to a read-only symbol of the
  same name in a system library: the first compile dies with a bus error.
  Built as one file those globals are static."
  (:require [babashka.fs :as fs]
            [babashka.process :as p]
            [clojure.string :as str]
            [net.b12n.khachon.native :as native]))

(def ^:private macos-sdks
  ["/Library/Developer/CommandLineTools/SDKs/MacOSX.sdk"
   "/Applications/Xcode.app/Contents/Developer/Platforms/MacOSX.platform/Developer/SDKs/MacOSX.sdk"])

(def ^:private runtime-sources
  "The sources of libtcc1.a on macOS arm64."
  ["lib/lib-arm64.c" "lib/stdatomic.c" "lib/atomic.S" "lib/builtin.c"
   "lib/alloca.S" "lib/alloca-bt.S" "lib/tcov.c"])

(def ^:private runtime-objects
  "The object files that sit beside libtcc1.a."
  ["lib/runmain.c" "lib/bt-exe.c" "lib/bt-log.c" "lib/bcheck.c"])

(defn- sh
  "Runs a command in dir and throws on a non-zero exit."
  [dir & args]
  (apply p/shell {:dir (str dir) :extra-env {"MACOSX_DEPLOYMENT_TARGET" "11.0"}} args))

(defn- checkout
  "The local TinyCC checkout to export from, or nil."
  []
  (let [env (System/getenv "KHACHON_TINYCC_SRC")
        default (str (System/getProperty "user.home") "/dev/b12n-oss/TinyCC--tinycc")]
    (cond
      env (if (fs/exists? (fs/path env ".git"))
            env
            (throw (ex-info (str "KHACHON_TINYCC_SRC is set to " env ", which isn't a git checkout")
                            {:path env})))
      (fs/exists? (fs/path default ".git")) default)))

(defn- fetch-source!
  "Fills src with the TinyCC tree at the pinned commit. Throws, before
  anything is built, when a local checkout doesn't have that commit."
  [src {:keys [sha url]}]
  (fs/delete-tree src)
  (fs/create-dirs src)
  (if-let [repo (checkout)]
    (let [tar (str (fs/path (fs/parent src) "tinycc-src.tar"))]
      (println "source:" repo "at" sha)
      (when-not (zero? (:exit (p/shell {:continue true :out :string :err :string}
                                       "git" "-C" (str repo) "cat-file" "-e" (str sha "^{commit}"))))
        (throw (ex-info (str "The TinyCC checkout at " repo " doesn't have commit " sha
                             ". Fetch it there, or unset KHACHON_TINYCC_SRC to download it.")
                        {:checkout (str repo) :sha sha})))
      ;; Two steps and no shell pipe: a pipe would report tar's exit status
      ;; and hide a failed git archive.
      (p/shell "git" "-C" (str repo) "archive" "--format=tar" "-o" tar sha)
      (p/shell "tar" "-xf" tar "-C" (str src))
      (fs/delete tar))
    (do (println "source:" url "at" sha)
        (sh src "git" "init" "-q")
        (sh src "git" "fetch" "-q" "--depth" "1" url sha)
        (sh src "git" "checkout" "-q" "FETCH_HEAD")))
  (when-not (fs/exists? (fs/path src "libtcc.c"))
    (throw (ex-info (str "No TinyCC source arrived in " src) {:src (str src)}))))

(defn- config-h [src]
  (str/join
   (for [[k v] [["TCC_VERSION" (pr-str (str/trim (slurp (str (fs/path src "VERSION")))))]
                ["TCC_TARGET_ARM64" 1]
                ["TCC_TARGET_MACHO" 1]
                ["CONFIG_CODESIGN" 1]
                ["CONFIG_DWARF_VERSION" 4]
                ["CONFIG_TCC_SYSINCLUDEPATHS"
                 (pr-str (str/join ":" (cons "{B}/include" (map #(str % "/usr/include") macos-sdks))))]]]
     (str "#define " k " " v "\n"))))

(defn- object-name [source]
  (str (fs/strip-ext (fs/file-name source)) ".o"))

(defn- build-runtime!
  "Compiles TinyCC's runtime files with the tcc that was just built."
  [src home]
  (let [tcc (str (fs/path src "tcc"))
        objects (fs/create-dirs (fs/path src "objects"))
        compile (fn [source out & opts]
                  (apply sh src tcc (str "-B" home) "-I." "-c" source "-o" (str out) opts))]
    (doseq [source runtime-sources]
      (compile source (fs/path objects (object-name source))))
    (apply sh src tcc "-ar" "rcs" (str (fs/path home "libtcc1.a"))
           (map #(str (fs/path objects (object-name %))) runtime-sources))
    (doseq [source runtime-objects]
      (apply compile source (fs/path home (object-name source))
             (when (= "lib/bcheck.c" source) ["-bt"])))))

(defn- check-one-source!
  "Fails if the dylib exports TinyCC's internal globals, the sign that it
  was not built as one source file."
  [dylib]
  (let [exported (:out (p/shell {:out :string} "nm" "-gU" (str dylib)))]
    (when (str/includes? exported "_parse_flags")
      (throw (ex-info "libtcc was not built as one source file: it exports _parse_flags"
                      {:dylib (str dylib)})))))

(defn -main [& _]
  (native/supported-host!)
  (let [pin native/pin
        target (fs/absolutize "target")
        src (fs/path target "tinycc-src")
        ;; Built here first and moved into place only once it has passed its
        ;; check, so a failed build never replaces a working one and a bad
        ;; dylib is never where find-library looks.
        stage (fs/path target "stage")
        home (fs/path stage "lib" "tcc")
        dylib (fs/path stage "lib" "libtcc.dylib")
        out (fs/path (native/install-dir))]
    (fetch-source! src pin)
    (fs/delete-tree stage)
    (fs/create-dirs home)
    (spit (str (fs/path src "config.h")) (config-h src))
    (sh src "cc" "-O2" "libtcc.c" "-o" (str dylib)
        "-dynamiclib" "-install_name" "@rpath/libtcc.dylib")
    (sh src "cc" "-O2" "tcc.c" "-o" "tcc")
    (fs/copy-tree (fs/path src "include") (fs/path home "include"))
    (fs/copy (fs/path src "tcclib.h") (fs/path home "include" "tcclib.h"))
    (build-runtime! src home)
    (check-one-source! dylib)
    (fs/copy (fs/path src "COPYING") (fs/path stage "COPYING"))
    (spit (str (fs/path stage "SOURCE")) (str (:url pin) "/tree/" (:sha pin) "\n"))
    (fs/delete-tree out)
    (fs/create-dirs (fs/parent out))
    (fs/move stage out)
    (println (str (fs/path out "lib" "libtcc.dylib")))))
