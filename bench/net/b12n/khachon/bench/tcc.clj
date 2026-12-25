(ns net.b12n.khachon.bench.tcc
  "The same count in C, compiled by khachon when this namespace loads."
  (:require [net.b12n.khachon.bench.primes :as primes]
            [net.b12n.khachon.core :as tcc]))

(tcc/defn count-primes-c [:int] :int
  "int count_primes_c(int limit) {
     int total = 0;
     for (int n = 2; n < limit; n++) {
       int prime = 1;
       for (int d = 2; d * d <= n; d++)
         if (n % d == 0) { prime = 0; break; }
       total += prime;
     }
     return total;
   }")

(defn -main [& [limit times]]
  (let [limit (if limit (Long/parseLong limit) 2000000)
        times (if times (Long/parseLong times) 5)]
    (primes/report "tinycc" (primes/rounds #(count-primes-c limit) times))))
