# Mermaid diagrams

[Mermaid](https://mermaid.js.org/) draws flowcharts, sequence diagrams and more from a short text description. Wrap that text in `Mermaid` and plot it:

```scala
import viz.Mermaid
import viz.PlotTargets.desktopBrowser

Mermaid("""graph TD
  A["x"] --> C["x * y"]
  B["y"] --> C
""").plot
```

`Mermaid` is needed because `.plot` on a plain `String` expects a JSON spec. There is no charting library to import, and mods don't apply, since there is no JSON to modify.

If the text doesn't parse, the page shows Mermaid's error message in place of the diagram.

All [plot targets](plotTargets.md) work, except `almond_js`, which throws an exception:

- `svg` and `png` write an image file at the diagram's own size. In a PNG, the lines of a multi-line label are left-aligned rather than centred.
- `almond` shows the diagram in a notebook as an SVG, so it survives exporting the notebook or pushing it to GitHub.
- `websocket` and `publishToPort` show the latest diagram at the server's root, http://localhost:8085.
