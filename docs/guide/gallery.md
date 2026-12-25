# Gallery

What the examples make. `jolt gallery` draws every picture on this page from
the examples' own code: the shader, life, boids, julia and scope frames come
from their render functions, the waveforms from the synth's voices, and the plot from a function
that `expr` compiled. Nothing is captured from the screen.

## A shader you edit while it runs

`jolt examples:shader` opens a window and cycles these four. Each is a few C
statements that set a pixel's colour, compiled into a loop over the picture.

<p align="center"><img src="../images/gallery/shader.gif" alt="An animation of four shaders in turn: drifting rainbow plasma, orange and blue rings moving outward, a yellow and green checkerboard that turns as it slides, and a yellow ball bouncing in a circle over a checked floor" width="640"></p>

<p align="center">
  <img src="../images/gallery/shader-plasma.png" alt="The plasma shader: bands of rainbow colour bending around soft blobs" width="158">
  <img src="../images/gallery/shader-rings.png" alt="The rings shader: orange rings at the centre fading to blue toward the edges" width="158">
  <img src="../images/gallery/shader-checker.png" alt="The checker shader: a tilted yellow and dark green checkerboard" width="158">
  <img src="../images/gallery/shader-ball.png" alt="The ball shader: a lit yellow ball and its shadow over a green checked floor under a blue sky" width="158">
</p>

The plasma is this much C:

```c
float k = sinf(u * 3.0f + t) + sinf(v * 4.0f - t * 1.3f)
        + sinf((u + v) * 2.5f + t * 0.7f);
r = 0.5f + 0.5f * sinf(k * 3.1416f);
g = 0.5f + 0.5f * sinf(k * 3.1416f + 2.094f);
b = 0.5f + 0.5f * sinf(k * 3.1416f + 4.189f);
```

The ball is about thirty lines. It steps along each pixel's ray by the
distance to the nearest thing, the ball or the floor, until something is
close, then steps from the floor toward the light to find the shadow. A frame
takes about 13 ms on an M1 Pro, against 2 ms for the plasma, so it is close
to what sixty frames a second allows without an optimising compiler.

Put statements like these in a file, run `jolt examples:shader FILE`, and the
window follows each save.

## Life, and what another rule makes of it

`jolt examples:life` steps a grid of cells in C that Jolt wrote from a rule.
Here one grid starts under Life (`B3/S23`), is handed to Maze (`B3/S12345`),
then to Day and Night (`B3678/S34678`). A cell is bright when it is born and
turns green as it ages.

<p align="center"><img src="../images/gallery/life.gif" alt="An animation of a cellular automaton: scattered yellow cells flicker under Life, grow into green mazes with bright edges under Maze, then break up under Day and Night" width="640"></p>

## A flock

`jolt examples:boids` flies 400 birds by three rules: move toward the birds
you can see, match their heading, don't crowd. Here one flock goes through
three sets of weights, called flock, swarm and scatter. In the window the
mouse is a hawk, which a generated picture can't show.

<p align="center"><img src="../images/gallery/boids.gif" alt="An animation of 400 yellow birds with short trails on dark green: they stream in groups, then ball up into tight swarms, then spread evenly across the picture" width="640"></p>

Each bird is a C struct in an array Jolt owns, so Jolt can read one while C
moves them all:

```clojure
(boids/bird birds 0)
;; => {:x 184.03587, :y 2.5152993, :vx 1.0080006, :vy -1.0713072}
```

## A Julia set that follows the mouse

`jolt examples:julia` colours each point by how soon it flies off when it is
squared and added to a constant, over and over. In the window the constant
follows the mouse. Here it goes once round a circle.

<p align="center"><img src="../images/gallery/julia.gif" alt="An animation of a Julia set in blue and white on a sand-coloured ground, turning and changing shape from scattered dust to spirals to a connected fractal and back" width="640"></p>

<p align="center"><img src="../images/gallery/julia.png" alt="A still Julia set: a chain of blue and white spirals across a sand-coloured ground" width="480"></p>

## An oscilloscope on the audio thread

`jolt examples:scope` draws the synth while it plays. These are its traces
for the four voices at 440 Hz. The voice writes the ring on raylib's audio
thread and the picture reads it on the main thread.

<p align="center"><img src="../images/gallery/scope.png" alt="Four oscilloscope traces in yellow on a dark green grid: a sine, a triangle, a square and a sawtooth" width="640"></p>

## A synth's four voices

`jolt examples:synth` plays a scale in each of these. The picture is two
cycles of what each voice writes into raylib's audio buffer, read back from
the same C function the audio thread calls.

<p align="center"><img src="../images/gallery/synth-waves.svg" alt="Four waveforms, two cycles each: a sine, a triangle, a square and a sawtooth" width="630"></p>

Each voice is one C expression over the phase `t`, such as
`(t < 0.5f ? 1.0f : -1.0f)` for the square.

## A Clojure form, compiled and plotted

`expr` turns a quoted form into a C function. The first line in the picture
is the form, the second is the C it became, and the curve is that compiled
function called 400 times.

<p align="center"><img src="../images/gallery/expr-plot.svg" alt="A plot of sin(3x) times a bell curve: a wave that is tallest near zero and dies away on both sides" width="630"></p>

## A Mandelbrot set in text

`jolt examples:mandelbrot` returns this as one string from a C loop:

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

## A Brainfuck program, compiled

`jolt examples:brainfuck` turns two Brainfuck programs into C, compiles them
and prints what they print. The second program is itself written by Jolt, from
the text it should print.

```text
ABCDEFGHIJKLMNOPQRSTUVWXYZ
khachon
```

## Questions for the C compiler

`jolt examples:probe` asks for sizes, offsets and a macro's value, on macOS
arm64:

```text
struct winsize is 8 bytes
  ws_col starts at byte 2
TIOCGWINSZ is 1074295912
struct stat is 144 bytes
  st_size starts at byte 96
```
