;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.probe
  "Ask the C compiler what a header says: the size of a type, where a field
  sits in a struct, the value of a macro. Each answer is a one-line C
  function compiled and called on the spot. It's a way to check a struct
  layout written by hand for jolt.ffi against the header it copies."
  (:require [clojure.string :as str]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc]))

(defn c-value
  "The value of the C integer expression expr, with headers included."
  [expr & headers]
  (ffi/with-open [arena (ffi/confined-arena)]
    ((ffi/pointer-fn [] :long)
     (tcc/get-symbol
      (tcc/compile arena
                   (str "#include <stddef.h>\n"
                        (str/join (map #(str "#include <" % ">\n") headers))
                        "long probe(void) { return (long)(" expr "); }\n"))
      "probe"))))

(defn c-sizeof
  "The size of a C type in bytes."
  [type & headers]
  (apply c-value (str "sizeof(" type ")") headers))

(defn c-offsetof
  "How many bytes into the struct type its field starts."
  [type field & headers]
  (apply c-value (str "offsetof(" type ", " field ")") headers))

(defn -main [& _]
  (println "struct winsize is" (c-sizeof "struct winsize" "sys/ioctl.h") "bytes")
  (println "  ws_col starts at byte" (c-offsetof "struct winsize" "ws_col" "sys/ioctl.h"))
  (println "TIOCGWINSZ is" (c-value "TIOCGWINSZ" "sys/ioctl.h"))
  (println "struct stat is" (c-sizeof "struct stat" "sys/stat.h") "bytes")
  (println "  st_size starts at byte" (c-offsetof "struct stat" "st_size" "sys/stat.h")))
