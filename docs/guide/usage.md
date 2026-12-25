# Writing C functions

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
