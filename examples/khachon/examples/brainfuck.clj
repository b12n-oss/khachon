;; Copyright (c) 2026 Burin Choomnuan
;;
;; This program and the accompanying materials are made available under the
;; terms of the Eclipse Public License 2.0 which is available at
;; https://www.eclipse.org/legal/epl-2.0/
;;
;; SPDX-License-Identifier: EPL-2.0

(ns khachon.examples.brainfuck
  "A Brainfuck compiler in three steps: Jolt turns the program into C text,
  TinyCC compiles the text in memory, and the result runs as native code.
  The C is built at run time, which a string allows and a .c file doesn't."
  (:require [clojure.string :as str]
            [jolt.ffi :as ffi]
            [khachon.core :as tcc]))

(def alphabet
  "Prints A to Z. The first loop makes 64 from 8 times 8, the second makes
  the count of 26, and the last prints a letter and steps to the next."
  "++++++++[>++++++++<-]>+>+++++[<<+++++>>-]<<+[>.+<-]")

(defn program-for
  "A Brainfuck program that prints text: for each character, move the one
  cell up or down from the last character's code, then print it."
  [text]
  (str/join
   (map (fn [from to]
          (let [step (- (int to) (int from))]
            (str (str/join (repeat (abs step) (if (neg? step) "-" "+"))) ".")))
        (cons (char 0) text)
        text)))

(defn- statement
  "The C for a run of one Brainfuck command."
  [[command :as run]]
  (let [n (count run)]
    (case command
      \+ (str "*p += " n ";")
      \- (str "*p -= " n ";")
      \> (str "p += " n ";")
      \< (str "p -= " n ";")
      \. (str/join (repeat n "if (o < end) *o++ = *p;"))
      \, (str/join (repeat n "*p = 0;"))
      \[ (str/join (repeat n "while (*p) {"))
      \] (str/join (repeat n "}")))))

(defn c-source
  "The C for a Brainfuck program: a function run that returns what the
  program printed. Input reads as zero. Throws when the brackets don't pair."
  [program]
  (let [commands (filter (set "+-<>.,[]") program)
        depths (reductions + (map {\[ 1 \] -1} (filter #{\[ \]} commands)))]
    (when (or (some neg? depths) (not= 0 (or (last depths) 0)))
      (throw (ex-info "Brainfuck: the brackets don't pair" {:program program})))
    (str "#include <string.h>\n"
         "static unsigned char tape[30000];\n"
         "static char out[65536];\n"
         "char *run(void) {\n"
         "  unsigned char *p = tape;\n"
         "  char *o = out, *end = out + sizeof out - 1;\n"
         "  memset(tape, 0, sizeof tape);\n"
         (str/join (map #(str "  " (statement %) "\n") (partition-by identity commands)))
         "  *o = 0;\n"
         "  return out;\n"
         "}\n")))

(defn run
  "Compiles a Brainfuck program and returns what it prints. The compiled
  code is freed when the call returns."
  [program]
  (ffi/with-open [arena (ffi/confined-arena)]
    ((ffi/pointer-fn [] :string)
     (tcc/get-symbol (tcc/compile arena (c-source program)) "run"))))

(defn -main [& _]
  (println (run alphabet))
  (print (run (program-for "khachon\n"))))
