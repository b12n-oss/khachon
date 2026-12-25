<p align="center">
  <img src="docs/branding/khachon-mark.svg" width="96" height="96" alt="khachon mark: a hanging cluster of small yellow five-lobed flowers on a twining vine with a heart-shaped leaf, on a deep green circle">
</p>

# khachon

khachon (ขจร) is named for the Thai flower, the cowslip creeper, a vine with
small clustered flowers that grows on whatever stands next to it (see
[The name](#the-name)).

Compile and call C from [Jolt](https://github.com/jolt-lang/jolt) with
[TinyCC](https://repo.or.cz/tinycc.git). You write a C function in a string
beside the Clojure that uses it, and call it like any other function. It is a
port of [babashka.tinycc](https://github.com/babashka/babashka.tinycc) and
keeps its API.

This is a first version for macOS on Apple silicon. Breaking changes will be
in the [changelog](CHANGELOG.md).

## Quickstart

Build libtcc once, from a khachon checkout. This needs git and the Xcode
command line tools, and takes about a minute:

```shell
jolt native
```

Add khachon to your project's `deps.edn` as a `:local/root` or git
dependency, then write a function in C and call it. This one counts how many
steps the Collatz rule takes to bring a number down to 1:

```clojure
(require '[khachon.core :as tcc])

(tcc/defn collatz-steps [:long] :int
  "int collatz_steps(long n) {
     int steps = 0;
     while (n != 1) {
       n = n % 2 ? 3 * n + 1 : n / 2;
       steps++;
     }
     return steps;
   }")

(collatz-steps 27) ;;=> 111
```

C headers work too. This gets the width of the terminal:

```clojure
(tcc/defn terminal-width [] :int
  "#include <sys/ioctl.h>
   int terminal_width(void) {
     struct winsize size = {0};
     ioctl(1, TIOCGWINSZ, &size);
     return size.ws_col;
   }")

(terminal-width) ;;=> 120 in a terminal that wide, 0 when stdout is a pipe
```

## Examples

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
[bench/README.md](bench/README.md) has the same loop on Jolt, a Jolt single
binary, babashka, the JVM and the system C compiler, side by side.

## Use

`tcc/defn` takes the argument types, the return type and the C code:

```clojure
(require '[jolt.ffi :as ffi]
         '[khachon.core :as tcc])

(tcc/defn add
  "Adds two ints."
  [:int :int] :int
  "int add(int a, int b) { return a + b; }")

(add 1 2) ;;=> 3
```

The types are `jolt.ffi` types, written as literals. The name is munged to a C
name, so `sum-squares` is `sum_squares` in C and `positive?` is
`positive_QMARK_`. To use another C name, set `:symbol` in the attribute map.

To call one C function from another, declare it in C and pass it in
`:externs`:

```clojure
(tcc/defn twice
  {:externs {"add" add}}
  [:int] :int
  "int add(int, int);
   int twice(int a) { return add(a, a); }")

(twice 5) ;;=> 10
```

C code is linked when it is compiled. After you redefine `add`, `twice` still
calls the old `add` until you evaluate `twice` again. Reloading the namespace
does both.

To call a Jolt function from C, pass a `jolt.ffi` callback in `:externs`:

```clojure
(defn square [x] (* x x))

(tcc/defn sum-squares
  {:externs {"square" (ffi/callback (ffi/global-arena) (fn [x] (square x)) [:int] :int)}}
  [:int] :int
  "int square(int);
   int sum_squares(int n) {
     int sum = 0;
     for (int i = 1; i <= n; i++) sum += square(i);
     return sum;
   }")

(sum-squares 10) ;;=> 385

(defn square [x] (* 2 x x))
(sum-squares 10) ;;=> 770
```

The `(fn [x] (square x))` wrapper is what makes C call the new `square` after
you redefine it. Passing the var `#'square`, as you would with babashka.ffi,
fails when C calls it on jolt v0.8.36.

For code with several functions, or code you want freed at a chosen moment,
use `tcc/compile` with an arena. `tcc/get-symbol` returns a pointer, and
`ffi/pointer-fn` makes a function that calls through one:

```clojure
(ffi/with-open [arena (ffi/confined-arena)]
  (let [code (tcc/compile arena "int inc_int(int x) { return x + 1; }
                                 int dec_int(int x) { return x - 1; }")
        call (ffi/pointer-fn [:int] :int)]
    [(call (tcc/get-symbol code "inc_int") 1)
     (call (tcc/get-symbol code "dec_int") 1)])) ;;=> [2 0]
```

Don't call a pointer after its arena closes. `get-symbol` itself throws once
the arena has closed.

Coming from babashka.tinycc, two things differ. Where it has
`(ffi/cfn pointer argtypes rettype)`, here `(ffi/pointer-fn argtypes rettype)`
makes a function that takes the pointer as its first argument. And a struct
passed by value is a pointer to its bytes, not a map: see `jolt.ffi`'s
`[:by-value [:struct ...]]`.

## Options

`tcc/compile` takes these in a map after the code, and `tcc/defn` takes them
in its attribute map. A key outside this list throws.

| Option | Value |
|---|---|
| `:externs` | map of C name to a pointer or a function of `tcc/defn` |
| `:defines` | map of preprocessor symbol to value |
| `:include-paths` | directories to search for headers |
| `:files` | C files, object files and libraries to add |
| `:libraries` | names of libraries to link, such as `"z"` |
| `:library-paths` | directories to search for libraries |
| `:options` | string of TinyCC command line options |

## Errors

C that doesn't compile throws an exception with the compiler's message:

```clojure
(tcc/defn wrong [:int] :int
  "int wrong(int a) { return a + b; }")
;; wrong:1: error: 'b' undeclared
```

The `ex-data` has the messages in `:messages`, the code in `:src`, and
`:khachon.core/compile-error` as `:type`. Warnings are printed to
`*err*`.

An error while C code runs, such as the use of an invalid pointer, can stop
the whole process. So can some internal errors in TinyCC, which calls `exit`
in a few places.

## Threads

Compiles run one at a time. TinyCC keeps its parser in global variables, so
khachon puts one lock around every call it makes into libtcc, and you can
compile from any thread.

Calling compiled C is not locked. A `static` or global variable in a C string
is shared by every caller of that code, so C that isn't safe to call from two
threads still isn't. Each `tcc/defn` and each `tcc/compile` gets its own
globals.

If something else in the process calls libtcc directly, it is outside the
lock, and libtcc is not safe to use from two threads at once.

## Memory

The code of a `tcc/defn` is freed after the function has been redefined and
nothing can call the old one any more. You can redefine a function all day at
the nREPL. A function that linked the old one through `:externs` keeps it
alive until that function is redefined too, and a call that is already in C
finishes in the code it started in. The collector decides when, so a few old
versions can stay for a while.

`(tcc/stats)` shows the counts:

```clojure
(tcc/stats) ;;=> {:compiled 7, :freed 2, :live 5}
```

What khachon can't see:

- A pointer you take out of a function and hand to C yourself, outside
  `:externs`. Keep the function reachable for as long as C holds the pointer.
- Memory that compiled C allocates with `malloc`. Free it in C.
- A `:string` return value. The text is copied into a Jolt string and C's
  pointer is not freed. For memory C allocated, return `:pointer`, read it,
  and call the deallocator.

## Requirements

- macOS on Apple silicon. Linux is not done yet.
- Jolt v0.8.36 or newer.
- The Xcode command line tools, for `jolt native` and for C library headers
  such as `string.h`.

`jolt native` installs into `~/.local/opt/khachon/`, in a directory named for
the TinyCC commit in `resources/khachon/tinycc.edn`. To use a libtcc built
somewhere else, set `KHACHON_LIBTCC` to its `libtcc.dylib`. TinyCC's runtime
files must be in a `tcc` directory beside it. The library has to be compiled
from `libtcc.c` as one source file, as `jolt native` does it: a `libtcc.dylib`
from TinyCC's own `make` crashes on the first compile on macOS.

The build takes TinyCC's source from `KHACHON_TINYCC_SRC` if that is set,
then from `~/dev/b12n-oss/TinyCC--tinycc` if it exists, and otherwise
downloads the pinned commit.

## Development

```shell
jolt native   # build libtcc
jolt test     # run the tests
jolt examples # run the examples
jolt bench    # time one loop in Jolt and in C
jolt lint     # clj-kondo
jolt env      # which libtcc would load
```

## The name

Khachon (ขจร) is the Thai name for *Telosma cordata*, the cowslip creeper or
Tonkin jasmine, which some parts of Thailand call salit (สลิด). It's a slender
vine in the dogbane family that twines up a fence, a trellis or the nearest
tree, and it has heart-shaped leaves in pairs. The flowers hang in clusters,
small and yellow-green with five lobes, and they smell strongest in the
evening. People cook them too, most often stir-fried with egg. As an ordinary
word, khachon means to spread or drift on the air, the way a scent does.

<p align="center"><img src="docs/images/khachon-smith-sowerby.jpg" alt="Botanical plate of Telosma cordata: a twining stem with heart-shaped leaves in pairs and hanging clusters of small yellow flowers and buds" width="240"></p>

*Telosma cordata* from James Edward Smith and James Sowerby's *Icones pictae
plantarum rariorum* (1790 to 1793), cleaned and colour adjusted by a Commons
editor. Public domain, via
[Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Telosma_cordata_SmSo.png).
The mark in `docs/branding/khachon-mark.svg`, with a 512 px `khachon-mark.png`
beside it, was drawn for this project. It shows one cluster hanging from the
vine, with a leaf and a tendril, on a deep green circle.

## License

khachon is released under the [Eclipse Public License 2.0](LICENSE).

khachon is a port of [babashka.tinycc](https://github.com/babashka/babashka.tinycc)
by Michiel Borkent, which is MIT. Its API, its tests and the steps of
its native build started there, and each source file that has code from it
says so in its header. [NOTICE](NOTICE) lists those files, and
`licenses/babashka.tinycc/LICENSE` has that project's licence text.

TinyCC is not part of khachon. `jolt native` builds it on your machine from
unmodified source, and khachon loads it as a separate library. TinyCC has the
LGPL, and some of its runtime files have other terms. See [NOTICE](NOTICE)
and the texts in `licenses/tinycc/`.
