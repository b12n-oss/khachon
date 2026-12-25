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

(ns net.b12n.khachon.core
  "Compiles C code in memory with TinyCC and hands back what it defines.

  Every call into libtcc happens under one lock, so compiles run one at a
  time and are safe from any thread. Calling the compiled C is not locked:
  that is your C code's business."
  (:refer-clojure :exclude [compile defn])
  (:require [clojure.string :as str]
            [jolt.ffi :as ffi]
            [net.b12n.khachon.native :as native]
            [net.b12n.khachon.raw :as raw]))

;; TinyCC parses and generates code through global variables. Its own
;; semaphore covers tcc_compile only, and is itself created by an unguarded
;; first-use check, so this lock is what makes the library safe. `locking` is
;; re-entrant, which the arena cleanup relies on: jolt.ffi drains reclaimed
;; automatic arenas whenever an arena is created, and that can happen inside
;; a compile that already holds the lock.
(def ^:private lock (Object.))

(def ^:private counters (atom {:compiled 0 :freed 0}))

(clojure.core/defn stats
  "How many compiled states this process has made, freed and still holds:
  {:compiled n :freed n :live n}. A :live that keeps growing means something
  still reaches old code."
  []
  (let [{:keys [compiled freed] :as counts} @counters]
    (assoc counts :live (- compiled freed))))

(def option-keys
  "The options compile accepts, which are also the keys defn takes from its
  attribute map."
  [:options :include-paths :defines :files :library-paths :libraries :externs])

(def ^:private output-memory 1)

;; LC_NUMERIC_MASK in macOS's xlocale.h.
(def ^:private lc-numeric-mask 16)

(def ^:private c-locale (delay (raw/newlocale lc-numeric-mask "C" ffi/null)))

(clojure.core/defn- with-c-locale
  "Calls f with the C locale on this thread, so TinyCC reads 1.5 as 1.5 in a
  locale that writes a decimal comma."
  [f]
  (let [previous (raw/uselocale @c-locale)]
    (try (f) (finally (raw/uselocale previous)))))

;; The compile that holds the lock puts its own message vector here. libtcc
;; calls on-message on the compiling thread, during the compile.
(def ^:private sink (atom nil))

(def ^:private on-message
  (delay
    (ffi/callback (ffi/global-arena)
                  (fn [_ message]
                    (when-let [messages @sink]
                      (swap! messages conj (ffi/ptr->string message)))
                    nil)
                  [:pointer :pointer] :void)))

(clojure.core/defn- extern-pointer [[sym value]]
  (let [pointer (or (::pointer (meta value)) value)]
    (when-not (ffi/pointer? pointer)
      (throw (ex-info (str "Not a pointer or a function of khachon/defn: " sym " " (pr-str value))
                      {:symbol sym :value value})))
    pointer))

(clojure.core/defn- check-options! [opts]
  (when-let [unknown (seq (remove (set (conj option-keys ::file-name)) (keys opts)))]
    (throw (ex-info (str "khachon: unknown option " (str/join ", " (map pr-str unknown))
                         ". The options are " (str/join ", " (map pr-str option-keys)))
                    {:unknown (vec unknown) :options option-keys}))))

(clojure.core/defn- compile-state!
  [state tcc-dir src messages
   {:keys [options include-paths defines files library-paths libraries externs]
    ::keys [file-name]}]
  (let [check (fn [result]
                (when (neg? result)
                  (throw (ex-info (str/join "\n" @messages)
                                  {:type ::compile-error :src src :messages @messages}))))]
    (raw/tcc-set-lib-path state tcc-dir)
    (raw/tcc-set-error-func state ffi/null @on-message)
    (when options (check (raw/tcc-set-options state options)))
    (check (raw/tcc-set-output-type state output-memory))
    (doseq [path include-paths] (check (raw/tcc-add-include-path state (str path))))
    (doseq [[k v] defines] (raw/tcc-define-symbol state (name k) (some-> v str)))
    (doseq [[sym _ :as entry] externs]
      (check (raw/tcc-add-symbol state sym (extern-pointer entry))))
    (check (raw/tcc-compile-string
            state (if file-name (str "#line 1 \"" file-name "\"\n" src) src)))
    (doseq [file files] (check (raw/tcc-add-file state (str file))))
    (doseq [path library-paths] (check (raw/tcc-add-library-path state (str path))))
    (doseq [library libraries] (check (raw/tcc-add-library state library)))
    ;; Once only: a second tcc_relocate on one state calls exit().
    (check (raw/tcc-relocate state))))

(clojure.core/defn compile
  "Compiles the C code in src in memory and returns the compiled code, for
  get-symbol. arena is a jolt.ffi arena that owns the code and frees it when
  it closes. opts may hold:

  - :externs: map of C name to a pointer, or to a function of khachon's defn,
    that src can use
  - :defines: map of preprocessor symbol to value
  - :include-paths: directories to search for headers
  - :files: C files, object files and libraries to add
  - :libraries: names of libraries to link, such as \"z\"
  - :library-paths: directories to search for libraries
  - :options: string of tcc command line options

  Prints compiler warnings to *err*. Throws with the compiler's messages when
  src does not compile: the ex-data has :type
  :net.b12n.khachon.core/compile-error, :src and :messages. An option key
  outside the list throws too."
  ([arena src] (compile arena src nil))
  ([arena src opts]
   (check-options! opts)
   ;; Not behind a delay: a delay would remember a failed load, and the user
   ;; who then runs `jolt native` would keep getting the old error. load!
   ;; remembers only a success.
   (let [{:keys [tcc-dir]} (native/load!)]
     (locking lock
       (let [messages (atom [])
             closed (atom false)
             state (raw/tcc-new)
             ;; Runs when the arena closes, and straight away when the compile
             ;; fails. The flag makes the second of those a no-op.
             free! (fn [_]
                     (locking lock
                       (when (compare-and-set! closed false true)
                         (raw/tcc-delete state)
                         (swap! counters update :freed inc))))]
         (swap! counters update :compiled inc)
         (try
           ;; Registered before anything else can throw, so no path leaves
           ;; the state without an owner. Size 1: the state is opaque, and
           ;; jolt.ffi refuses a size of 0.
           (ffi/reinterpret state 1 arena free!)
           (reset! sink messages)
           (with-c-locale #(compile-state! state tcc-dir src messages opts))
           (catch Throwable e
             (free! state)
             (throw e))
           (finally (reset! sink nil)))
         (when-let [warnings (seq @messages)]
           (binding [*out* *err*]
             (run! println warnings)))
         {::arena arena
          ::state state
          ::closed closed
          ;; What the code links against. Holding the values keeps a defn
          ;; function's own code alive for as long as this code is.
          ::holds (vec (vals (:externs opts)))})))))

(clojure.core/defn get-symbol
  "Returns a pointer to the C function or global variable sym in compiled,
  which is the return value of compile. The pointer is valid until the arena
  of compiled closes. Throws if compiled does not contain sym, and if its
  arena has already closed."
  [{::keys [state closed]} sym]
  (locking lock
    (when @closed
      (throw (ex-info (str "khachon: the code that held " sym " has been freed, its arena closed")
                      {:type ::closed :symbol sym})))
    (let [pointer (raw/tcc-get-symbol state sym)]
      (when (or (nil? pointer) (ffi/null? pointer))
        (throw (ex-info (str "Symbol not found: " sym) {:symbol sym})))
      pointer)))

(clojure.core/defn compiled-fn
  "What defn expands to; not for calling directly. Compiles src into an
  automatic arena of its own and returns the function make-fn builds for the
  C function c-name.

  make-fn gets a vector of the function pointer and the compiled code, and
  the function it returns closes over that vector. That is what keeps the
  code alive: the collector frees the arena, and with it the code, only when
  nothing can reach the function any more."
  [src opts c-name make-fn]
  (locking lock
    (let [code (compile (ffi/auto-arena) src opts)
          pointer (get-symbol code c-name)]
      (with-meta (make-fn [pointer code])
        {::pointer pointer ::code code}))))

(clojure.core/defn keep-reachable
  "Part of what defn expands to; not for calling directly. Does nothing with
  x. A defn function calls it on its code after the C call returns, so the
  code is still referenced while C runs. Without it the var would be the
  only thing holding the code, and redefining the var during a call (from a
  callback, or from another nREPL session) would let the collector free C
  code that is still on the stack."
  [x]
  (identical? x lock))

(clojure.core/defn- call-params
  "Parameter symbols for a function over argtypes and rettype, or nil when
  the C function is variadic. A struct returned by value adds one parameter
  in front, its destination pointer, as jolt.ffi/pointer-fn expects."
  [argtypes rettype]
  (when-not (some #{:&} argtypes)
    (let [by-value? (and (vector? rettype) (= :by-value (first rettype)))]
      (vec (repeatedly (cond-> (count argtypes) by-value? inc) #(gensym "arg"))))))

(defmacro defn
  "Defines name as the function with that name in the C code src:

      (tcc/defn add
        \"Adds two ints.\"
        [:int :int] :int
        \"int add(int a, int b) { return a + b; }\")

  The C name is the munged name, or :symbol in the attribute map. argtypes
  and rettype are jolt.ffi types, written as literals. The attribute map also
  accepts the options of compile.

  The code is freed once the function has been redefined and nothing else
  can call the old one. A function that names this one in its :externs keeps
  the version it linked against until it is redefined too.
  Throws in the same way as compile and get-symbol."
  {:arglists '([name docstring? attr-map? argtypes rettype src])}
  [name & args]
  (let [[docstring args] (if (string? (first args)) [(first args) (rest args)] [nil args])
        [attr-map args] (if (map? (first args)) [(first args) (rest args)] [nil args])
        _ (when-not (= 3 (count args))
            (throw (ex-info "khachon/defn needs argtypes, a return type and C code" {:name name})))
        [argtypes rettype src] args
        c-name (:symbol attr-map (munge (str name)))
        attrs (cond-> (apply dissoc attr-map :symbol option-keys)
                docstring (assoc :doc docstring))
        opts (assoc (select-keys attr-map option-keys) ::file-name c-name)
        call (gensym "call")
        cell (gensym "cell")
        params (call-params argtypes rettype)]
    `(let [~call (ffi/pointer-fn ~argtypes ~rettype)]
       (def ~(vary-meta name merge attrs)
         (compiled-fn ~src ~opts ~c-name
                      (fn [~cell]
                        ~(if params
                           `(fn ~params
                              (let [result# (~call (nth ~cell 0) ~@params)]
                                (keep-reachable ~cell)
                                result#))
                           `(fn [& args#]
                              (let [result# (apply ~call (nth ~cell 0) args#)]
                                (keep-reachable ~cell)
                                result#)))))))))
