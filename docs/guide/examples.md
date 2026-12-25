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
| `shader` | a picture computed per pixel in C, edited while its window is open | khachon |
| `life` | Conway's Life and its relatives, with each rule written as C by Jolt | khachon |
| `scope` | the synth drawn as it plays, from memory two pieces of C share | khachon |
| `boids` | a flock whose birds are C structs that Jolt reads and writes in place | khachon |
| `julia` | a Julia set whose constant follows the mouse | khachon |

`synth` plays a scale in four waveforms. It needs raylib
(`brew install raylib`), so `jolt examples` leaves it out. Run it with
`jolt examples:synth`, or `jolt examples:synth 0` to run it muted.

`shader`, `life`, `scope`, `boids` and `julia` need raylib too. A shader is a few C statements that set `r`, `g`
and `b` for one pixel from its place `u`, `v` and the time `t`. khachon
compiles them into a loop over a 320 by 180 picture, and a raylib window
draws it sixty times a second. `jolt examples:shader` cycles four built-in
shaders, the last a ray-marched ball over a checked floor. Give it a file and it shows the statements in that file, and
compiles them again each time you save:

```shell
echo 'r = 0.5f + 0.5f * u; g = 0.5f + 0.5f * v; b = 0.5f + 0.5f * sinf(t);' > /tmp/mine.c
jolt examples:shader /tmp/mine.c
```

A mistake prints the compiler's message, such as
`shader:1: error: 'oops' undeclared`, and the window keeps the last shader
that compiled. A number after the file closes the window after that many
seconds.

<p align="center"><img src="../images/gallery/shader-plasma.png" alt="The plasma shader: bands of rainbow colour bending around soft blobs" width="480"></p>

`life` runs Conway's Life and its relatives on a 160 by 90 grid, in the same
kind of window. A rule such as `B36/S23` lists how many neighbours bring a
cell to life and how many keep it alive. Jolt writes the C for a rule and
khachon compiles it. The grid is memory Jolt owns, so when the rule changes
the new one takes over the same cells. `jolt examples:life` cycles five
rules, and `jolt examples:life B36/S23` runs one.

`scope` is the synth with a picture. The voice copies each sample it plays
into a ring, on raylib's audio thread, and the window draws the newest part
of that ring on the main thread. The two were compiled apart and share the
ring because Jolt allocated it and named it to both through `:externs`.
`jolt examples:scope` plays and draws, and `jolt examples:scope 0` draws
without sound.

`boids` is a flock of 400 birds. A bird is a C struct of four floats, and the
flock is an array of them that Jolt allocated. C steps the array, and Jolt
reads or changes a bird at its byte offsets, so nothing is copied either way.
The weights of the three steering rules are written into the C as constants,
which makes a new mood a new step function for the same birds.
`jolt examples:boids` cycles three moods, and the mouse is a hawk the flock
flees.

`julia` draws a Julia set whose constant follows the mouse. The constant is
two floats Jolt allocated: Jolt writes them from the pointer's place and the
C reads them each frame. Until the mouse first moves, the constant goes round
a circle by itself.

The [gallery](gallery.md) has all four shaders moving, Life changing rules,
the flock, the Julia set, the scope's traces, the synth's waveforms and a
plot from `expr`.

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
