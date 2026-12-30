package viz.notebook

import munit.FunSuite
import viz.ChartLibrary

class NotebookTargetsSuite extends FunSuite:

  private val vegaBar = ujson.read(os.read(os.resource / "test.vg.json"))

  private val liteBar = ujson.read("""{
    "$schema": "https://vega.github.io/schema/vega-lite/v6.json",
    "description": "letters",
    "data": {"values": [{"a": "A", "b": 28}, {"a": "B", "b": 55}, {"a": "C", "b": 43}]},
    "mark": "bar",
    "encoding": {"x": {"field": "a", "type": "nominal"}, "y": {"field": "b", "type": "quantitative"}}
  }""")

  private val echartsBar = ujson.read("""{
    "title": {"text": "letters"},
    "xAxis": {"type": "category", "data": ["A", "B", "C"]},
    "yAxis": {"type": "value"},
    "series": [{"type": "bar", "data": [28, 55, 43]}]
  }""")

  test("vega outputs: interactive mimetype, svg, text, then the editor link") {
    val outputs = NotebookTargets.outputs(liteBar, ChartLibrary.Vega, NotebookOptions())
    assertEquals(outputs.length, 2)
    val plot = outputs.head.detailedData
    assertEquals(plot.keys.toList, List(NotebookTargets.VegaLiteMime, "image/svg+xml", "text/plain"))
    assert(plot(NotebookTargets.VegaLiteMime).isInstanceOf[almond.interpreter.api.DisplayData.Value.Json])
    assertEquals(plot("text/plain").asString, Some("Vega-Lite plot: letters"))
    val link = outputs(1).detailedData
    assertEquals(link.keys.toList, List("text/markdown", "text/html", "text/plain"))
    assert(link("text/markdown").asString.exists(_.contains("https://vega.github.io/editor/#/url/vega-lite/")))

    val vegaPlot = NotebookTargets.outputs(vegaBar, ChartLibrary.Vega, NotebookOptions(editorLink = false))
    assertEquals(vegaPlot.length, 1)
    assertEquals(vegaPlot.head.detailedData.keys.head, NotebookTargets.VegaMime)
  }

  test("echarts outputs: svg and text") {
    val outputs = NotebookTargets.outputs(echartsBar, ChartLibrary.Echarts, NotebookOptions())
    assertEquals(outputs.map(_.detailedData.keys.toList), Seq(List("image/svg+xml", "text/plain")))
  }

  test("mermaid outputs: svg and the text, or fenced markdown when there is no svg") {
    def outputs(text: String, options: NotebookOptions) =
      NotebookTargets
        .outputs(ujson.Str(text), ChartLibrary.Mermaid, options)
        .map(_.detailedData.toList.map((mime, value) => mime -> value.asString.get))
    def markdown(text: String) = Seq(List("text/markdown" -> s"```mermaid\n$text\n```", "text/plain" -> text))

    val text = "graph TD\n  A --> B"
    val Seq(List((mime, svg), plain)) = outputs(text, NotebookOptions()): @unchecked
    assertEquals(mime, "image/svg+xml")
    assert(svg.startsWith("<svg"), svg.take(100))
    assertEquals(plain, "text/plain" -> text)

    assertEquals(outputs(text, NotebookOptions(staticSvg = false)), markdown(text))
    val invalid = "graph TD\n  A --> --> B"
    assertEquals(outputs(invalid, NotebookOptions()), markdown(invalid))
  }

  test("a failed static render still publishes the interactive plot") {
    val spec = ujson.copy(liteBar)
    spec("data") = ujson.Obj("url" -> "data/cars.json")
    val keys = NotebookTargets.outputs(spec, ChartLibrary.Vega, NotebookOptions()).head.detailedData.keys.toList
    assertEquals(keys, List(NotebookTargets.VegaLiteMime, "text/plain"))
  }

  test("huge specs get no editor link") {
    val big = ujson.copy(liteBar)
    big("data") = ujson.Obj("values" -> ujson.Arr.from((1 to 20000).map(i => ujson.Obj("a" -> s"k$i", "b" -> i))))
    assertEquals(NotebookTargets.editorLink(big, lite = true), None)
  }
  private def publishedLite(outputs: Seq[almond.interpreter.api.DisplayData]): ujson.Value =
    outputs.head.detailedData(NotebookTargets.VegaLiteMime) match
      case almond.interpreter.api.DisplayData.Value.Json(json) => ujson.read(json)
      case other                                               => fail(s"expected json, got $other")

  private def svgSize(svg: String): (String, String) =
    val attr = (name: String) => s"""<svg[^>]*\\s$name="([^"]+)"""".r.findFirstMatchIn(svg).map(_.group(1)).get
    (attr("width"), attr("height"))
  end svgSize

  test("container-sized vega-lite is published at the options' size, matching the svg") {
    val spec = ujson.copy(liteBar)
    spec("width") = "container"
    spec("height") = "container"
    val options = NotebookOptions(width = 500, height = 300, editorLink = false)
    val outputs = NotebookTargets.outputs(spec, ChartLibrary.Vega, options)

    val published = publishedLite(outputs)
    assertEquals(published("width"), ujson.Num(500))
    assertEquals(published("height"), ujson.Num(300))
    assertEquals(published("autosize"), ujson.Obj("type" -> "fit", "contains" -> "padding"))
    assertEquals(spec("width"), ujson.Str("container"), "the caller's spec is left alone")

    val svg = outputs.head.detailedData("image/svg+xml").asString.get
    assertEquals(svgSize(svg), ("500", "300"))
    val fromPublished = viz.static.StaticRenderer.vegaSvg(published, 1, 1).toOption.get
    assertEquals(svgSize(fromPublished), svgSize(svg), "the interactive plot renders at the svg's size")
  }

  test("sizeContainers: one dimension, nested views, and the spec's own autosize") {
    val widthOnly = ujson.Obj("width" -> "container", "height" -> 100, "mark" -> "bar")
    val sized = NotebookTargets.sizeContainers(widthOnly, 640, 400)
    assertEquals(sized("width"), ujson.Num(640))
    assertEquals(sized("height"), ujson.Num(100))
    assertEquals(sized("autosize")("type"), ujson.Str("fit-x"))

    val nested = ujson.read("""{"autosize": "pad", "hconcat": [
      {"width": "container", "mark": "bar"},
      {"layer": [{"height": "container", "mark": "line"}]}
    ]}""")
    val sizedNested = NotebookTargets.sizeContainers(nested, 640, 400)
    assertEquals(sizedNested("hconcat")(0)("width"), ujson.Num(640))
    assertEquals(sizedNested("hconcat")(1)("layer")(0)("height"), ujson.Num(400))
    assertEquals(sizedNested("autosize"), ujson.Str("pad"))

    val fixed = ujson.Obj("width" -> 200, "mark" -> "bar")
    assertEquals(NotebookTargets.sizeContainers(fixed, 640, 400), fixed)
  }
end NotebookTargetsSuite
