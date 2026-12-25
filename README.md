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

[Getting started](docs/guide/getting-started.md) has the requirements and a
second function that uses a system header.

## Examples

`jolt examples` runs eleven programs under `examples/`, and
`jolt examples:<name>` runs one. Six more need raylib installed: `synth`
plays a scale through raylib's audio thread, `scope` draws that sound as it
plays, `shader` draws a picture from C you can edit while it runs, `life`
runs Conway's Life and its relatives, `boids` flies a flock that flees the
mouse, and `julia` is a Julia set you steer with it.
[Examples](docs/guide/examples.md) describes each.

<p align="center"><img src="docs/images/gallery/shader.gif" alt="An animation of four shaders in turn: drifting rainbow plasma, orange and blue rings moving outward, a yellow and green checkerboard that turns as it slides, and a yellow ball bouncing in a circle over a checked floor" width="640"></p>

That is `shader`: each picture is a few C statements for one pixel, compiled
by khachon and drawn sixty times a second. The last one finds its ball and
shadow by ray marching. Next is `life`, one grid handed
from Life to Maze to Day and Night, each rule written as C by Jolt.

<p align="center"><img src="docs/images/gallery/life.gif" alt="An animation of a cellular automaton: scattered yellow cells flicker under Life, grow into green mazes with bright edges under Maze, then break up under Day and Night" width="640"></p>

Then `boids`, 400 birds held as C structs that Jolt reads in place, and
`julia`, whose constant follows the mouse in the window.

<p align="center">
  <img src="docs/images/gallery/boids.gif" alt="An animation of 400 yellow birds with short trails on dark green: they stream in groups, then ball up into tight swarms, then spread evenly across the picture" width="400">
  <img src="docs/images/gallery/julia.gif" alt="An animation of a Julia set in blue and white on a sand-coloured ground, turning and changing shape from scattered dust to spirals to a connected fractal and back" width="400">
</p>

Below, the four voices of `synth` and a Clojure form that `expr` compiled to
C and plotted.

<p align="center">
  <img src="docs/images/gallery/synth-waves.svg" alt="Four waveforms, two cycles each: a sine, a triangle, a square and a sawtooth" width="400">
  <img src="docs/images/gallery/expr-plot.svg" alt="A plot of sin(3x) times a bell curve: a wave that is tallest near zero and dies away on both sides" width="400">
</p>

The [gallery](docs/guide/gallery.md) has more, and `jolt gallery` draws every
picture again from the examples' own code.

## The guide

- [Getting started](docs/guide/getting-started.md)
- [Writing C functions](docs/guide/usage.md), with the options and errors
- [Examples](docs/guide/examples.md) and the [gallery](docs/guide/gallery.md)
- [Threads and memory](docs/guide/threads-and-memory.md)
- [Development](docs/guide/development.md)

`jolt site:serve` shows the same pages as a site on your own machine, with
search. It isn't published anywhere.

The [changelog](CHANGELOG.md) has what changed.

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
