# Changelog

## Unreleased

- First version: `defn`, `compile`, `get-symbol` and `stats`, on macOS arm64.
- Examples under `examples/`, run with `jolt examples`. Two are from
  babashka.tinycc's README.
- Three examples that write their C at run time: `brainfuck`, `expr` and
  `probe`.
- `synth`, an example where raylib's audio thread calls a C function compiled
  by khachon. `jolt examples:synth` plays it, and it needs raylib installed.
- `shader`, an example that draws a picture per pixel from a few C statements
  in a raylib window, and compiles them again when their file changes.
- A fourth built-in shader, `ball`: a ray-marched ball and its shadow over a
  checked floor.
- `life`, Conway's Life and its relatives with each rule written as C by Jolt,
  and `scope`, an oscilloscope that draws the synth as it plays.
- `boids`, a flock whose birds are C structs that Jolt reads and writes in
  place, and `julia`, a Julia set whose constant follows the mouse.
- A home page for the docs site, `docs/templates/home.html`, with the gallery's
  pictures on it.
- A `site` workflow that builds the docs site and publishes it to
  <https://b12n-oss.github.io/khachon/>.
- A CI workflow that lints, builds libtcc, and runs the tests and examples on
  macOS arm64.
- A gallery page in the guide, with pictures that `jolt gallery` draws from the
  examples' own code. Three of them are in the README.
- `jolt examples:<name>` runs one example.
- The README is short now, and its reference sections are pages under
  `docs/guide/`. `jolt site:serve` shows them as a site on your own machine.
- `bench/`: one loop timed on Jolt, a Jolt single binary, khachon's C,
  babashka, the JVM and the system C compiler.
