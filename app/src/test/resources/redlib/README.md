Redlib page fixtures for the Redlib source tests.

These were written by hand from Redlib's own templates (redlib-org/redlib `templates/*.html`,
main branch, 2026-12-18), keeping its element structure, ids, classes and attributes, with
made-up content. Public instances refuse non-browser clients, so real pages could not be
saved from them. `anubis.html` and `decoy.html` are shortened copies of what two public
instances actually returned to a script.

Update them when Redlib changes its templates. `LiveRedlibTest` checks a real instance
(`STEALTH_REDLIB_INSTANCE=your.instance ./gradlew testDebugUnitTest --tests '*LiveRedlibTest' --rerun`).

`search.html` wraps its results in an extra `div.search_results`, as some forks do, to check that
listings don't depend on where posts sit in the page.

`TEMPLATES_COMMIT` is the last redlib-org/redlib commit that changed `templates/` when these
fixtures were written (2026-10-21). The weekly "Live checks" workflow opens an issue when
Redlib's templates change after it; update the fixtures, then the commit.
