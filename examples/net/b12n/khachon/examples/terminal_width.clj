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

(ns net.b12n.khachon.examples.terminal-width
  "Use a macro and a struct from a C header to get the width of the terminal.

  From the Examples section of babashka.tinycc's README,
  https://github.com/babashka/babashka.tinycc#examples
  Copyright (c) 2026 Michiel Borkent, MIT License. Only the require changed."
  (:require [net.b12n.khachon.core :as tcc]))

(tcc/defn terminal-width [] :int
  "#include <sys/ioctl.h>
   int terminal_width(void) {
     struct winsize size = {0};
     ioctl(1, TIOCGWINSZ, &size);
     return size.ws_col;
   }")

(defn -main [& _]
  ;; 0 when stdout is a pipe and not a terminal.
  (println (terminal-width)))
