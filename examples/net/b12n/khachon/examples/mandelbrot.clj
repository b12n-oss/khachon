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

(ns net.b12n.khachon.examples.mandelbrot
  "Draw the Mandelbrot set as text.

  From the Examples section of babashka.tinycc's README,
  https://github.com/babashka/babashka.tinycc#examples
  Copyright (c) 2026 Michiel Borkent, MIT License. Only the require changed."
  (:require [net.b12n.khachon.core :as tcc]))

(tcc/defn mandelbrot [] :string
  "char *mandelbrot(void) {
     static char out[23 * 73 + 1];
     char *p = out;
     for (int row = 0; row < 23; row++) {
       for (int col = 0; col < 72; col++) {
         double cr = col / 24.0 - 2.1, ci = row / 10.0 - 1.1, r = 0, i = 0;
         int n = 0;
         while (n < 90 && r * r + i * i < 4) {
           double t = r * r - i * i + cr;
           i = 2 * r * i + ci;
           r = t;
           n++;
         }
         *p++ = \" .:-=+*#%@\"[n / 10];
       }
       *p++ = '\\n';
     }
     return out;
   }")

(defn -main [& _]
  (print (mandelbrot))
  (flush))
