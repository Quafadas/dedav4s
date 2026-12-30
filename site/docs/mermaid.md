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

Most [plot targets](plotTargets.md) work. The exceptions are `svg` and `png`, and `almond_js`, which throw an exception. With the `websocket` and `publishToPort` targets, find the latest diagram at the server's root, http://localhost:8085.
