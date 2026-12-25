# Development

The tasks run from a khachon checkout with `jolt <task>`.

```shell
jolt native   # build libtcc
jolt test     # run the tests
jolt examples # run the examples
jolt bench    # time one loop in Jolt and in C
jolt lint     # clj-kondo
jolt env      # which libtcc would load
```

`jolt gallery` draws the pictures in `docs/images/gallery` again from the
examples. It needs ImageMagick and gifsicle.

`jolt examples:<name>` runs one example, such as `jolt examples:probe`.
[Examples](examples.md) lists them.

## The docs site

These pages are also a site you can read on your own machine, with search:

```shell
jolt site:serve   # build, then serve at /khachon/ on the first free port from 3000
jolt site:build   # build into _site/ only
jolt site:clean   # delete _site/
```

The site is built by [docs-engine](https://github.com/jlt-commons/docs-engine),
which the tasks look for at `$JLT_DOCS_ENGINE`, then
`~/dev/jlt-commons/docs-engine`, then `../docs-engine`. The `site` workflow
builds it on every push and publishes `main` to
<https://b12n-oss.github.io/khachon/>.

The home page is `docs/templates/home.html`, a template that extends the
engine's own page. The guide's first page, `index.md`, is under Docs. The
site's colours are in `docs/branding/khachon.css`, which the three
templates in `docs/templates` load after the engine's stylesheet.
