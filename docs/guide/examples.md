# Examples

The programs in `examples/` each have a `-main`. Run them all with
`jolt examples`, or one by name with `jolt examples:mandelbrot`.

The first two are from the
[Examples section of babashka.tinycc's README](https://github.com/babashka/babashka.tinycc#examples),
by Michiel Borkent. They run here with only the `require` changed.

| Example | What it shows | From |
|---|---|---|
| `mandelbrot` | a C loop that returns text, drawn below | babashka.tinycc |
| `terminal-width` | a macro and a struct from a system header | babashka.tinycc |
| `collatz` | the Quickstart function | khachon |
| `sort` | C's `qsort` asking a Jolt function for the order | khachon |
| `checksum` | zlib's `crc32` through `:libraries` | khachon |
| `counters` | `static` state, separate for each `tcc/defn` | khachon |
| `build-flags` | one C string built twice with `:defines` | khachon |
| `primes` | the same loop in Jolt and in C, timed | khachon |
| `brainfuck` | a Brainfuck program turned into C text, then compiled and run | khachon |
| `expr` | a Clojure form like `(+ (* x x) (sin x))` compiled to a C function | khachon |
| `probe` | `sizeof`, `offsetof` and macro values, asked of the C compiler | khachon |
| `synth` | a C function that raylib's audio thread calls for samples | khachon |

`synth` plays a scale in four waveforms. It needs raylib
(`brew install raylib`), so `jolt examples` leaves it out. Run it with
`jolt examples:synth`, or `jolt examples:synth 0` to run it muted.

```clojure
(print (mandelbrot))
```

```text
                                               . ..
                                              ..:-
                                            .+@@@@-.
                                      .    ..@@@@@..       .
                                    .-@-.@@@@@@@@@@@@@:..=.:.
                                   ...@@@@@@@@@@@@@@@@@@@@=.
                    .             .-@@@@@@@@@@@@@@@@@@@@@@@. .
                     .-...:.:.  ..@@@@@@@@@@@@@@@@@@@@@@@@@@.
                    ..:@@@@@@@@..=@@@@@@@@@@@@@@@@@@@@@@@@@@-
                 ....@@@@@@@@@@@*@@@@@@@@@@@@@@@@@@@@@@@@@@@
   @@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@..
                 ....@@@@@@@@@@@*@@@@@@@@@@@@@@@@@@@@@@@@@@@
                    ..:@@@@@@@@..=@@@@@@@@@@@@@@@@@@@@@@@@@@-
                     .-...:.:.  ..@@@@@@@@@@@@@@@@@@@@@@@@@@.
                    .             .-@@@@@@@@@@@@@@@@@@@@@@@. .
                                   ...@@@@@@@@@@@@@@@@@@@@=.
                                    .-@-.@@@@@@@@@@@@@:..=.:.
                                      .    ..@@@@@..       .
                                            .+@@@@-.
                                              ..:-
                                               . ..
```

Sorting with a Jolt comparator, where C calls back for every comparison:

```clojure
(defn by-last-digit [a b]
  (compare [(mod a 10) a] [(mod b 10) b]))

(tcc/defn sort-ints
  {:externs {"order" (ffi/callback (ffi/global-arena)
                                   (fn [a b] (by-last-digit a b))
                                   [:int :int] :int)}}
  [:pointer :int] :void
  "#include <stdlib.h>
   int order(int, int);
   static int compare(const void *a, const void *b) {
     return order(*(const int *) a, *(const int *) b);
   }
   void sort_ints(int *xs, int n) { qsort(xs, n, sizeof(int), compare); }")

(sorted [31 4 15 92 65 35 89 79 3 23]) ;;=> [31 92 3 23 4 15 35 65 79 89]
```

Linking a system library:

```clojure
(tcc/defn checksum
  {:libraries ["z"]}
  [:string] :uint32
  "#include <string.h>
   #include <zlib.h>
   unsigned int checksum(const char *text) {
     return crc32(0, (const unsigned char *) text, strlen(text));
   }")

(format "%08x" (checksum "The quick brown fox jumps over the lazy dog")) ;;=> "414fa339"
```

The `primes` example is there to set expectations. TinyCC compiles fast and
doesn't optimise, and Jolt compiles its own loops to native code, so moving a
loop into C gains little: 305 ms against 398 ms for counting the primes below
2,000,000. The same loop took 13 seconds on babashka, which interprets it, and
that is where this trick pays most. Reach for C here to use a header, a
library or a few lines of existing C, more than for speed.
[bench/README.md](https://github.com/b12n-oss/khachon/blob/main/bench/README.md) has the same loop on Jolt, a Jolt single
binary, babashka, the JVM and the system C compiler, side by side.
