# Contributing

khachon is small, and a change usually touches one file under `src/khachon/`
and its test. This page says how to build it, check it and send a change.

## Build and check

```shell
jolt native   # build libtcc, once, about a minute
jolt test     # the whole suite
jolt lint     # clj-kondo, which should report nothing
jolt examples # eleven programs that should all run
```

[Development](development.md) lists every task. The tests need `jolt native`
first, since they compile real C.

CI runs the same four commands on every push to `main` and every pull
request: the lint on Linux, and the build, tests and examples on a macOS
arm64 runner. The workflow is `.github/workflows/ci.yml`.

## What a change needs

- A test that fails without it. Tests that open no window and play no sound
  are the ones that run everywhere, so an example's logic is tested through
  its functions and not through raylib.
- The EPL-2.0 header at the top of a new `.clj` or `.c` file. Copy it from
  `src/khachon/native.clj`.
- A line in `CHANGELOG.md` under Unreleased, and the guide page that covers
  the feature. The README stays short.
- `NOTICE` kept in step when a file gains or loses code ported from
  babashka.tinycc.

## Rules that keep it working

[Threads and memory](threads-and-memory.md) explains the lock.

- Every libtcc call goes through the one lock in `khachon.core`, and nothing
  outside `core` requires `khachon.raw`.
- A function made by `defn` keeps its compiled code reachable until the C
  call returns.
- No TinyCC source goes in the repository. TinyCC is LGPL 2.1, and khachon
  builds it from a pinned commit into a separate library.

## Sending a change

Open an issue first for anything larger than a fix, so the shape can be
agreed before the work. A pull request should say what it changes and how you
checked it, with the output of `jolt test`.

Contributions are accepted under EPL-2.0, the project's licence.
