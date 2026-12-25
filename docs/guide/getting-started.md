# Getting started

khachon needs one native library, TinyCC's libtcc, which it builds for you from
source. After that a C function is a few lines in any Jolt project.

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

## A first function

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

The next page to read is [Writing C functions](usage.md), and
[Examples](examples.md) has seventeen programs to run.
