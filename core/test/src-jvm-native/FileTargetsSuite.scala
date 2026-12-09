package viz

class FileTargetsSuite extends munit.FunSuite:

  private val spec =
    ujson.Obj("$schema" -> "https://vega.github.io/schema/vega/v5.json", "description" -> "a test plot")

  test("the configuration loads, and sets no output directory by default") {
    assertEquals(PlotTargets.outPath, None)
  }

  test("tempHtmlFile writes a page that embeds the spec with vega-embed") {
    val path = PlotTargets.tempHtmlFile.show(spec, ChartLibrary.Vega).asInstanceOf[os.Path]
    val html = os.read(path)
    assert(path.last.endsWith(".html"), path.last)
    assert(html.contains("vegaEmbed"), html)
    assert(html.contains(spec.toString), html)
  }

  test("tempHtmlFile writes an echarts page for echarts options") {
    val option = ujson.Obj("series" -> ujson.Arr(ujson.Obj("type" -> "bar", "data" -> ujson.Arr(1, 2, 3))))
    val html = os.read(PlotTargets.tempHtmlFile.show(option, ChartLibrary.Echarts).asInstanceOf[os.Path])
    assert(html.contains("echarts.init"), html)
    assert(html.contains(option.toString), html)
  }

  test("tempFileSpec writes the spec itself") {
    val path = PlotTargets.tempFileSpec.show(spec, ChartLibrary.Vega).asInstanceOf[os.Path]
    assertEquals(ujson.read(os.read(path)), spec)
  }

  test("plotting a resource spec through the shared Plottable extensions") {
    import viz.Plottable.*
    given LowPriorityPlotTarget = PlotTargets.tempFileSpec
    given ChartLibrary = ChartLibrary.Vega
    val path = CustomPlots.simpleRegression.plot.asInstanceOf[os.Path]
    assert(ujson.read(os.read(path)).obj.contains("marks"))
  }
end FileTargetsSuite
