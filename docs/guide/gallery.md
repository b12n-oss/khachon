# Gallery

What the examples make. `jolt gallery` draws every picture on this page from
the examples' own code: the shader frames come from the shader's render
function, the waveforms from the synth's voices, and the plot from a function
that `expr` compiled. Nothing is captured from the screen.

## A shader you edit while it runs

`jolt examples:shader` opens a window and cycles these three. Each is a few C
statements that set a pixel's colour, compiled into a loop over the picture.

<p align="center"><img src="../images/gallery/shader.gif" alt="An animation of three shaders in turn: drifting rainbow plasma, orange and blue rings moving outward, and a yellow and green checkerboard that turns as it slides" width="640"></p>

<p align="center">
  <img src="../images/gallery/shader-plasma.png" alt="The plasma shader: bands of rainbow colour bending around soft blobs" width="210">
  <img src="../images/gallery/shader-rings.png" alt="The rings shader: orange rings at the centre fading to blue toward the edges" width="210">
  <img src="../images/gallery/shader-checker.png" alt="The checker shader: a tilted yellow and dark green checkerboard" width="210">
</p>

The plasma is this much C:

```c
float k = sinf(u * 3.0f + t) + sinf(v * 4.0f - t * 1.3f)
        + sinf((u + v) * 2.5f + t * 0.7f);
r = 0.5f + 0.5f * sinf(k * 3.1416f);
g = 0.5f + 0.5f * sinf(k * 3.1416f + 2.094f);
b = 0.5f + 0.5f * sinf(k * 3.1416f + 4.189f);
```

Put statements like these in a file, run `jolt examples:shader FILE`, and the
window follows each save.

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
