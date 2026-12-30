package viz.static

import java.net.InetSocketAddress
import java.util.concurrent.Executors

import scala.concurrent.Await
import scala.concurrent.ExecutionContext
import scala.concurrent.Future
import scala.concurrent.duration.*

import com.sun.net.httpserver.HttpServer
import munit.FunSuite
import viz.ChartLibrary
import viz.CustomPlots
import viz.Utils

class StaticRendererSuite extends FunSuite:

  override val munitTimeout = 3.minutes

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

  private def svgOf(result: Either[String, String]): String =
    result match
      case Right(svg)   => svg
      case Left(reason) => fail(s"expected an svg, got: $reason")

  private def svgSize(svg: String): (Double, Double) =
    def attr(name: String) = raw"""<svg[^>]*\s$name="([\d.]+)"""".r.findFirstMatchIn(svg).map(_.group(1).toDouble)
    (attr("width").getOrElse(fail("svg has no width")), attr("height").getOrElse(fail("svg has no height")))
  end svgSize

  test("vega v5 spec renders, with an opaque background") {
    val svg = svgOf(StaticRenderer.vegaSvg(vegaBar, 640, 400))
    assert(svg.startsWith("<svg"), svg.take(100))
    assert(svg.contains("""fill="white""""), "expected a white background rect")
    assert(svg.contains("""role-mark"""), "expected rendered marks")
  }

  test("vega spec on the v6 schema renders") {
    val v6 = ujson.copy(vegaBar)
    v6("$schema") = "https://vega.github.io/schema/vega/v6.json"
    assert(svgOf(StaticRenderer.vegaSvg(v6, 640, 400)).startsWith("<svg"))
  }

  test("vega-lite spec is compiled then rendered") {
    val svg = svgOf(StaticRenderer.vegaSvg(liteBar, 640, 400))
    assert(svg.contains("role-mark"))
    assert(svg.contains(">B<"), "expected axis labels")
  }

  test("specs sized to their container get the static size") {
    val vega = ujson.copy(vegaBar)
    Utils.fillDiv(vega)
    val (w, h) = svgSize(svgOf(StaticRenderer.vegaSvg(vega, 640, 400)))
    assertEqualsDouble(w, 640, 1)
    assertEqualsDouble(h, 400, 1)

    val lite = ujson.copy(liteBar)
    Utils.fillDiv(lite)
    val (lw, _) = svgSize(svgOf(StaticRenderer.vegaSvg(lite, 640, 400)))
    assertEqualsDouble(lw, 640, 1)
  }

  test("specs bundled in core render") {
    for path <- Seq(CustomPlots.sankey, CustomPlots.simpleRegression, CustomPlots.seriesScatter) do
      val svg = StaticRenderer.vegaSvg(ujson.read(os.read(path)), 640, 400)
      assert(svg.isRight, s"$path: $svg")
  }

  test("echarts option renders at the requested size") {
    val svg = svgOf(StaticRenderer.echartsSvg(echartsBar, 500, 300))
    assertEquals(svgSize(svg), (500d, 300d))
    assert(svg.contains("letters"))
  }

  test("data urls are fetched over http") {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext(
      "/data.json",
      exchange =>
        val body = """[{"a": "X", "b": 3}, {"a": "Y", "b": 7}]""".getBytes("UTF-8")
        exchange.sendResponseHeaders(200, body.length)
        exchange.getResponseBody.write(body)
        exchange.close()
    )
    server.start()
    try
      val spec = ujson.copy(liteBar)
      spec("data") = ujson.Obj("url" -> s"http://127.0.0.1:${server.getAddress.getPort}/data.json")
      val svg = svgOf(StaticRenderer.vegaSvg(spec, 640, 400))
      assert(svg.contains(">Y<"), "expected labels from the fetched data")
    finally server.stop(0)
    end try
  }

  test("relative data urls fail cleanly") {
    val spec = ujson.copy(liteBar)
    spec("data") = ujson.Obj("url" -> "data/cars.json")
    assert(StaticRenderer.vegaSvg(spec, 640, 400).isLeft)
  }

  test("invalid specs fail with a reason, and the renderer keeps working") {
    val bad = ujson.read("""{"$schema": "https://vega.github.io/schema/vega/v5.json", "marks": [{"type": "nope"}]}""")
    val result = StaticRenderer.vegaSvg(bad, 640, 400)
    assert(result.left.exists(_.nonEmpty), result.toString)
    assert(StaticRenderer.vegaSvg(liteBar, 640, 400).isRight)
  }

  test("concurrent renders are serialised") {
    val pool = Executors.newFixedThreadPool(8)
    given ExecutionContext = ExecutionContext.fromExecutor(pool)
    try
      val results = Await.result(
        Future.sequence((1 to 16).map { i =>
          Future(
            if i % 2 == 0 then StaticRenderer.vegaSvg(liteBar, 640, 400)
            else StaticRenderer.echartsSvg(echartsBar, 640, 400)
          )
        }),
        2.minutes
      )
      assert(results.forall(_.isRight), results.filter(_.isLeft).toString)
    finally pool.shutdown()
    end try
  }

  test("vega-lite detection") {
    assert(StaticRenderer.isVegaLite(liteBar))
    assert(!StaticRenderer.isVegaLite(vegaBar))
    assert(StaticRenderer.isVegaLite(ujson.read("""{"mark": "bar"}""")))
    assert(StaticRenderer.isVegaLite(ujson.read("""{"layer": []}""")))
    assert(!StaticRenderer.isVegaLite(ujson.read("""{"marks": [], "data": []}""")))
  }

  test("compressForUrl matches lz-string") {
    // reference values from lz-string's compressToEncodedURIComponent
    assertEquals(StaticRenderer.compressForUrl("hello"), Right("BYUwNmD2Q"))
  }

  private def pngSize(bytes: Array[Byte]): (Int, Int) =
    val image = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(bytes))
    assert(image != null, "not a readable PNG")
    (image.getWidth, image.getHeight)
  end pngSize

  test("png is the svg rasterised at the requested scale") {
    val bytes = StaticRenderer.png(echartsBar, ChartLibrary.Echarts, 500, 300, 2.0)
    assertEquals(bytes.map(pngSize), Right((1000, 600)))

    val vega = StaticRenderer.png(liteBar, ChartLibrary.Vega, 640, 400, 1.0)
    assert(vega.isRight, vega.left.toString)
  }

  test("png draws the chart, not a blank image") {
    val bytes = StaticRenderer.png(vegaBar, ChartLibrary.Vega, 640, 400, 1.0).fold(fail(_), identity)
    val image = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(bytes))
    val colours =
      (for x <- 0 until image.getWidth by 4; y <- 0 until image.getHeight by 4 yield image.getRGB(x, y)).toSet
    assert(colours.size > 2, s"expected more than a background, got ${colours.size} colours")
  }

  test("svgToPng rejects something that isn't svg") {
    assert(StaticRenderer.svgToPng("not svg", 1.0).isLeft)
  }

  test("svg and png targets write files") {
    val svgPath = StaticTargets.svg.show(liteBar, ChartLibrary.Vega).asInstanceOf[os.Path]
    assert(os.read(svgPath).startsWith("<svg"))
    val pngPath = StaticTargets.png.show(echartsBar, ChartLibrary.Echarts).asInstanceOf[os.Path]
    assertEquals(svgPath.ext, "svg")
    assertEquals(pngPath.ext, "png")
    assertEquals(pngSize(os.read.bytes(pngPath)), (1280, 800))
  }

  test("file targets throw when the render fails") {
    val spec = ujson.copy(liteBar)
    spec("data") = ujson.Obj("url" -> "data/cars.json")
    intercept[Exception](StaticTargets.png.show(spec, ChartLibrary.Vega))
  }

  private val diagrams = Seq(
    "flowchart" -> "graph TD\n  A[\"x <br/> Zürich →\"] --> B{\"a < b\"}\n  subgraph s [Group]\n  B -->|yes| C((z))\n  end",
    "sequence" -> "sequenceDiagram\n  Alice->>Bob: Hello\n  Note over Alice,Bob: chat",
    "class" -> "classDiagram\n  Animal <|-- Duck\n  Animal : +int age",
    "state" -> "stateDiagram-v2\n  [*] --> Still\n  Still --> [*]",
    "er" -> "erDiagram\n  CUSTOMER ||--o{ ORDER : places",
    "gantt" -> "gantt\n  dateFormat YYYY-MM-DD\n  section A\n  One :a1, 2026-01-01, 30d",
    "pie" -> "pie title Pets\n  \"Dogs\" : 3\n  \"Cats\" : 2",
    "mindmap" -> "mindmap\n  root((mind))\n    one\n    two",
    "gitgraph" -> "gitGraph\n  commit\n  branch dev\n  commit"
  )

  test("mermaid diagrams render to well formed svg that needs no browser") {
    for (kind, text) <- diagrams do
      val svg = svgOf(StaticRenderer.mermaidSvg(text))
      val _ = javax.xml.parsers.DocumentBuilderFactory.newInstance.newDocumentBuilder
        .parse(java.io.ByteArrayInputStream(svg.getBytes("UTF-8")))
      val (width, height) = svgSize(svg)
      assert(width > 0 && height > 0, s"$kind: $width x $height")
      for browserOnly <- Seq("var(", "color(", "<foreignObject", "<style") do
        assert(!svg.contains(browserOnly), s"$kind contains $browserOnly")
      end for
    end for
  }

  test("mermaid png is the svg's size, in colour") {
    val text = diagrams.toMap.apply("flowchart")
    val (width, height) = svgSize(svgOf(StaticRenderer.mermaidSvg(text)))
    val bytes = StaticRenderer.png(ujson.Str(text), ChartLibrary.Mermaid, 1, 1, 1.0).fold(fail(_), identity)
    assertEquals(pngSize(bytes), (math.ceil(width).toInt, math.ceil(height).toInt))
    val image = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(bytes))
    val pixels = for x <- 0 until image.getWidth; y <- 0 until image.getHeight yield image.getRGB(x, y)
    assertEquals(image.getRGB(0, 0), 0xffffffff, "white background")
    assert(pixels.contains(0xfff0f1fe), "the nodes' fill")
    // Fills that JSVG can't read come out black
    assert(pixels.count(_ == 0xff000000) < pixels.size / 100, "expected hardly any black")
  }

  test("mermaid diagrams have different ids, so they can share a page") {
    val ids = Seq("graph TD; A-->B", "graph TD; A-->C").map { text =>
      """id="([^"]+)"""".r.findFirstMatchIn(svgOf(StaticRenderer.mermaidSvg(text))).map(_.group(1))
    }
    assertEquals(ids.distinct.size, 2)
  }

  test("mermaid text that doesn't parse gives mermaid's reason, and the renderer keeps working") {
    val result = StaticRenderer.mermaidSvg("graph TD\n  A --> --> B")
    assert(result.left.exists(_.contains("line 2")), result.toString)
    assert(StaticRenderer.mermaidSvg("graph TD; A-->B").isRight)
    assert(StaticRenderer.vegaSvg(liteBar, 640, 400).isRight)
  }

  test("mermaid through the svg and png targets") {
    val diagram = viz.Mermaid("graph TD; A-->B")
    assert(os.read(diagram.plot(using StaticTargets.svg).asInstanceOf[os.Path]).startsWith("<svg"))
    assert(pngSize(os.read.bytes(diagram.plot(using StaticTargets.png).asInstanceOf[os.Path]))._1 > 0)
  }
end StaticRendererSuite
