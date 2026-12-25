(ns net.b12n.khachon.examples.build-flags
  "Set a preprocessor symbol from Jolt with :defines, so one C string builds
  two different functions."
  (:require [net.b12n.khachon.core :as tcc]))

(def source
  "int scale(int x) { return x * FACTOR; }")

(tcc/defn doubled {:symbol "scale" :defines {"FACTOR" "2"}} [:int] :int source)
(tcc/defn tenfold {:symbol "scale" :defines {"FACTOR" "10"}} [:int] :int source)

(defn -main [& _]
  (println [(doubled 21) (tenfold 21)]))
