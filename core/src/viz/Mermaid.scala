package viz

/** A [[https://mermaid.js.org Mermaid]] diagram, given as Mermaid's own text syntax.
  * {{{
  * import viz.Mermaid
  * import viz.PlotTargets.desktopBrowser
  *
  * Mermaid("graph TD; A-->B").plot
  * }}}
  *
  * It is a type of its own because Mermaid text isn't JSON: `.plot` on a `String` parses the string as a JSON spec. It
  * also means there is no `ChartLibrary` to import.
  */
final case class Mermaid(text: String):

  /** Targets receive the diagram as a `ujson.Str`, with [[ChartLibrary.Mermaid]]. */
  def plot(using plotTarget: LowPriorityPlotTarget): VizReturn =
    plotTarget.show(ujson.Str(text), ChartLibrary.Mermaid)
end Mermaid

/** The spec as its library's users would write it: JSON, except for Mermaid, which is plain text. */
private[viz] def specText(spec: ujson.Value, lib: ChartLibrary): String =
  lib match
    case ChartLibrary.Mermaid                     => spec.strOpt.getOrElse(spec.toString)
    case ChartLibrary.Vega | ChartLibrary.Echarts => spec.toString
