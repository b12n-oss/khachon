# Threads and memory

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
