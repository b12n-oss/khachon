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

(ns net.b12n.khachon.raw
  "The libtcc functions khachon calls, under their C names in kebab-case, and
  two libc functions for the locale fix.

  Don't call these from your own code. TinyCC keeps its parser state in
  globals and only its compile step takes a lock, so two threads here can
  corrupt each other. net.b12n.khachon.core puts one lock around every call.

  Each binding resolves its symbol on the first call, after
  net.b12n.khachon.native/load! has loaded the library."
  (:require [jolt.ffi :as ffi]))

(def tcc-new (ffi/cfn "tcc_new" [] :pointer))
(def tcc-delete (ffi/cfn "tcc_delete" [:pointer] :void))
(def tcc-set-lib-path (ffi/cfn "tcc_set_lib_path" [:pointer :string] :void))
(def tcc-set-error-func (ffi/cfn "tcc_set_error_func" [:pointer :pointer :pointer] :void))
(def tcc-set-options (ffi/cfn "tcc_set_options" [:pointer :string] :int))
(def tcc-set-output-type (ffi/cfn "tcc_set_output_type" [:pointer :int] :int))
(def tcc-add-include-path (ffi/cfn "tcc_add_include_path" [:pointer :string] :int))
(def tcc-define-symbol (ffi/cfn "tcc_define_symbol" [:pointer :string :string] :void))
(def tcc-add-library-path (ffi/cfn "tcc_add_library_path" [:pointer :string] :int))
(def tcc-add-library (ffi/cfn "tcc_add_library" [:pointer :string] :int))
(def tcc-add-file (ffi/cfn "tcc_add_file" [:pointer :string] :int))
(def tcc-add-symbol (ffi/cfn "tcc_add_symbol" [:pointer :string :pointer] :int))
(def tcc-compile-string (ffi/cfn "tcc_compile_string" [:pointer :string] :int))
(def tcc-relocate (ffi/cfn "tcc_relocate" [:pointer] :int))
(def tcc-get-symbol (ffi/cfn "tcc_get_symbol" [:pointer :string] :pointer))

(def newlocale (ffi/cfn "newlocale" [:int :string :pointer] :pointer))
(def uselocale (ffi/cfn "uselocale" [:pointer] :pointer))
