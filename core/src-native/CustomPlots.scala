package viz

import scala.util.Using

/** The specs behind the custom plots in [[extensions]], read from the embedded resources.
  *
  * Each call parses a fresh copy: plotting applies its mods to the spec in place.
  */
object CustomPlots:
  def sankey: ujson.Value = resource("Sankey.json")
  def sunburstDrag: ujson.Value = resource("SunburstDrag.json")
  def simpleRegression: ujson.Value = resource("SimpleRegression.json")
  def seriesScatter: ujson.Value = resource("SeriesScatter.json")
  def kdeHistogram: ujson.Value = resource("kdeHistogram.vg.json")

  private def resource(name: String): ujson.Value =
    val stream = Option(getClass.getResourceAsStream(s"/$name"))
      .getOrElse(throw new IllegalStateException(s"missing resource $name"))
    Using.resource(stream)(s => ujson.read(s.readAllBytes()))
  end resource
end CustomPlots
