# One loop, eight ways to run it

The loop counts the primes below 2,000,000 by trial division and answers
148,933. `net/b12n/khachon/bench/primes.clj` is plain Clojure with no
dependencies, so the same file runs on Jolt, babashka and the JVM.
`net/b12n/khachon/bench/tcc.clj` has the loop in C for khachon, and `primes.c`
is that C as a standalone program for the system compiler.

Measured on 2026-12-25 on an Apple M1 Pro: jolt v0.8.36, babashka v1.13.230,
Clojure 1.12.3 on OpenJDK 25.0.1, Apple clang 21, and TinyCC at `b7f9029d`.
Every number here is from one machine on one day, so read the ratios and not
the last digit.

## The loop alone

Time inside the process for one call, with startup left out. Each program
calls the loop five times. "First" is the first call and "best" is the
fastest.

| How the loop is compiled | First | Best |
|---|---|---|
| C, system compiler at `-O2` | 173 ms | 168 ms |
| Clojure on the JVM | 193 ms | 173 ms |
| C, system compiler at `-O0` | 247 ms | 243 ms |
| C in a string, compiled by khachon with TinyCC | 305 ms | 305 ms |
| Jolt | 411 ms | 398 ms |
| Jolt, built into a single binary | 403 ms | 397 ms |
| babashka | 13,436 ms | one call only |

TinyCC doesn't optimise, so its code lands behind the system compiler's
unoptimised build. Jolt compiles the Clojure loop to native code and gets
within about 30% of that. The JVM's compiler matches optimised C here once
the loop is warm, and it was nearly warm by the end of the first call.
babashka interprets the loop, about 34 times slower than Jolt, and that gap is
why moving a loop into C pays so well there.

`jolt script` and `jolt build --opt` gave the same loop time as plain Jolt
(397 ms and 395 ms).

## The whole process

Wall time from launch to exit for one count, startup and compiling included.
Mean of five runs with `hyperfine`, after one warmup run. babashka had two
runs.

| Command | Wall time | Peak memory |
|---|---|---|
| C binary, `-O2` | 189 ms | 1 MB |
| C binary, `-O0` | 262 ms | 1 MB |
| Jolt single binary calling khachon's C | 445 ms | 89 MB |
| Jolt single binary | 530 ms | 84 MB |
| `jolt script` | 602 ms | 157 MB |
| `jolt` | 604 ms | 151 MB |
| `jolt` calling khachon's C | 635 ms | 166 MB |
| Clojure on the JVM, started with `java -cp` | 818 ms | 140 MB |
| babashka | 13,721 ms | 90 MB |

The `jolt` calling khachon's C row had one slow run of 831 ms; its fastest was
554 ms.

Starting each runtime and doing nothing took 229 ms for `jolt -e nil`, 180 ms
for `bb -e nil` and 533 ms for `java -cp ... clojure.main -e nil`. So the JVM
has the fastest loop and still finishes last of the compiled ones, because
more than half of its time is startup.

## What you ship

| Artifact | Size |
|---|---|
| C binary | 34 KB |
| Jolt single binary | 14.3 MB |
| Jolt single binary that uses khachon | 15.5 MB |
| `libtcc.dylib` | 489 KB |
| `jolt` itself | 57.7 MB |
| `bb` itself | 75.7 MB |

A single binary that uses khachon is not self-contained. It still loads
`libtcc.dylib` and TinyCC's runtime files from where `jolt native` put them,
or from `KHACHON_LIBTCC`, and it compiles its C strings each time it starts.
That compile is quick: the binary with khachon's C finished sooner than the
one without.

## Not measured

- babashka.tinycc. It needs `babashka.ffi`, which babashka v1.13.230 doesn't
  have, so there is no number here for C in a string on babashka or on the
  JVM.
- Linux, and any other machine.
- A workload that allocates. This loop is integer arithmetic only, the case
  where C looks best.

## Run it

From the khachon checkout, after `jolt native`:

```shell
jolt bench                                       # Jolt, then khachon's C

jolt -A:bench script -m net.b12n.khachon.bench.primes
jolt -A:bench build -m net.b12n.khachon.bench.primes -o target/bench/primes-jolt
jolt -A:bench build -m net.b12n.khachon.bench.tcc -o target/bench/tcc-jolt

bb -cp bench -m net.b12n.khachon.bench.primes 2000000 1
clojure -Sdeps '{:paths ["bench"]}' -M -m net.b12n.khachon.bench.primes

mkdir -p target/bench
cc -O0 bench/primes.c -o target/bench/primes-O0 && target/bench/primes-O0
cc -O2 bench/primes.c -o target/bench/primes-O2 && target/bench/primes-O2
```

Each program takes the limit and the number of calls as arguments, and prints
the count with the first and best times.
