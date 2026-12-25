# khachon guide

khachon compiles C in memory with TinyCC and hands the result to
[Jolt](https://github.com/jolt-lang/jolt) as an ordinary function. You write
the C in a string beside the Clojure that uses it. It is a port of
[babashka.tinycc](https://github.com/babashka/babashka.tinycc) and keeps its
API.

## Pages

Start with [Getting started](getting-started.md), which builds libtcc and
defines a first function.

- [Writing C functions](usage.md): `defn`, `compile` and `get-symbol`, the
  options they take, and what an error looks like.
- [Examples](examples.md): seventeen programs, from a Mandelbrot set to a
  synth on raylib's audio thread and a shader you edit while it runs.
- [Gallery](gallery.md): what the examples draw, play and print.
- [Threads and memory](threads-and-memory.md): the one lock around libtcc,
  and when compiled code is freed.
- [Development](development.md): the tasks, the tests and this site.

## Limits

- macOS on Apple silicon only. Linux is not done yet.
- TinyCC compiles fast and doesn't optimise. Reach for C to use a header, a
  library or a few lines of existing C, more than for speed.
- TinyCC is LGPL and stays a separate library, built on your machine by
  `jolt native`.
