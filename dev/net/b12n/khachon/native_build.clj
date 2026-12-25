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
  "Fills src with the TinyCC tree at the pinned commit."
  [src {:keys [sha url]}]
  (fs/delete-tree src)
  (fs/create-dirs src)
  (if-let [repo (checkout)]
    (do (println "source:" repo "at" sha)
        (sh src "sh" "-c" (str "git -C '" repo "' archive " sha " | tar -x -C .")))
    (do (println "source:" url "at" sha)
        (sh src "git" "init" "-q")
        (sh src "git" "fetch" "-q" "--depth" "1" url sha)
        (sh src "git" "checkout" "-q" "FETCH_HEAD"))))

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
        src (fs/absolutize (fs/path "target" "tinycc-src"))
        out (fs/path (native/install-dir))
        home (fs/path out "lib" "tcc")
        dylib (fs/path out "lib" "libtcc.dylib")]
    (fetch-source! src pin)
    (fs/delete-tree out)
    (fs/create-dirs home)
    (spit (str (fs/path src "config.h")) (config-h src))
    (sh src "cc" "-O2" "libtcc.c" "-o" (str dylib)
        "-dynamiclib" "-install_name" "@rpath/libtcc.dylib")
    (sh src "cc" "-O2" "tcc.c" "-o" "tcc")
    (fs/copy-tree (fs/path src "include") (fs/path home "include"))
    (fs/copy (fs/path src "tcclib.h") (fs/path home "include" "tcclib.h"))
    (build-runtime! src home)
    (check-one-source! dylib)
    (fs/copy (fs/path src "COPYING") (fs/path out "COPYING"))
    (spit (str (fs/path out "SOURCE")) (str (:url pin) "/tree/" (:sha pin) "\n"))
    (println (str dylib))))
