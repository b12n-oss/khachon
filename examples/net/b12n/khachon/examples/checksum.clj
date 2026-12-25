(ns net.b12n.khachon.examples.checksum
  "Link a system library. :libraries names zlib, and the C code calls its
  crc32 through the library's own header."
  (:require [net.b12n.khachon.core :as tcc]))

(tcc/defn checksum
  {:libraries ["z"]}
  [:string] :uint32
  "#include <string.h>
   #include <zlib.h>
   unsigned int checksum(const char *text) {
     return crc32(0, (const unsigned char *) text, strlen(text));
   }")

(defn -main [& _]
  (println (format "%08x" (checksum "The quick brown fox jumps over the lazy dog"))))
