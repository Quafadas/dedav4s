// import viz.PlotTargets.websocket // for local testing

import viz.extensions.*
import com.microsoft.playwright.*;
import com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat
import viz.PlotTargets.tempHtmlFile
import viz.Plottable.*
import scala.compiletime.uninitialized
import viz.Macros.Implicits.given
import scala.concurrent.Future
import viz.*
import io.undertow.Undertow
import java.net.HttpURLConnection
import java.net.URL
import com.microsoft.playwright.options.WaitUntilState
// import scala.concurrent.ExecutionContext.Implicits.global

class PlaywrightTest extends munit.FunSuite:
  val VIZ_SERVER_PORT = 8085
  val VIZ_SERVER_ENDPOINT = s"http://localhost:$VIZ_SERVER_PORT/view"

  var pw: Playwright = uninitialized
  var browser: Browser = uninitialized
  var page: Page = uninitialized

  var handler: viz.websockets.WebsocketVizServer = uninitialized
  var server: Undertow = uninitialized

  override def beforeAll(): Unit =

    // System.setProperty("playwright.driver.impl", "jsnev.DriverJar")
    pw = Playwright.create()
    browser = pw.chromium().launch();
    page = browser.newPage();

    handler = new viz.websockets.WebsocketVizServer(VIZ_SERVER_PORT) {}
    server = Undertow.builder
      .addHttpListener(VIZ_SERVER_PORT, "localhost")
      .setHandler(handler.defaultHandler)
      .build
    server.start()
    println(s"Server started on port $VIZ_SERVER_PORT")
  end beforeAll

  override def afterEach(context: AfterEach): Unit =
    handler.charts.clear()
  end afterEach

  private def navigateTo(toCheck: VizReturn, page: Page) =
    toCheck match
      case path: os.Path =>
        // println(path)
        val _ = page.navigate(s"file://$path")
      case _ =>
        fail("no path")
    end match
  end navigateTo

  test("can plot pie chart") {
    import viz.vegaFlavour
    import viz.PlotTargets.tempHtmlFile
    val aSeq = (1 to 5).map(i => (i.toDouble, i.toString()))
    val tmp = aSeq.plotPieChart(
      List(
        (spec: ujson.Value) => spec("height") = 500,
        (spec: ujson.Value) => spec("width") = 500
      )
    )

    navigateTo(tmp, page)

    val _ = page.waitForSelector("div#vis")
    assertThat(page.locator("div#vis")).isVisible()
    assertThat(page.locator("svg.marks")).isVisible()
    assertThat(page.locator("svg.marks")).hasAttribute("height", "500")
    assertThat(page.locator("svg.marks")).hasAttribute("width", "500")
  }

  test("title") {
    import viz.vegaFlavour
    import viz.PlotTargets.tempHtmlFile
    val aSeq = (1 to 5).map(i => (i.toDouble, i.toString()))
    val tmp = aSeq.plotBarChart(
      List((spec: ujson.Value) => spec("title") = ujson.Obj("text" -> "my title"))
    )
    navigateTo(tmp, page)
    val _ = page.waitForSelector("div#vis")
    assertThat(page.locator("svg.marks")).isVisible()
  }

  test("Plotting an echart") {
    import viz.echartsFlavour
    // import viz.PlotTargets.desktopBrowser
    import viz.PlotTargets.doNothing
    import viz.NtCirce.given

    // println("Plotting")
    echartsPlot.plot()
  }

  test("that we can plot a named tuple") {
    import viz.vegaFlavour
    import viz.NtCirce.given
    import viz.PlotTargets.tempHtmlFile

    navigateTo(
      barPlot.plot(),
      page
    )
    val _ = page.waitForSelector("div#vis")
    assertThat(page.locator("svg.marks")).isVisible()
  }

  test("that we can use the viz server") {
    import viz.vegaFlavour
    import viz.PlotTargets.websocket
    import viz.NtCirce.given

    val id = barPlot.description
    val url = s"$VIZ_SERVER_ENDPOINT/$id"

    barPlot.plot()

    page.navigate(url)
    page.waitForLoadState()

    assertThat(page.locator("svg.marks")).isVisible()
  }

  test("that we can plot an echart on viz server") {
    import viz.echartsFlavour
    import viz.PlotTargets.websocket
    import viz.NtCirce.given

    // Because NamedTuples are converted to ujson.Value,
    // their hashes differ from those sent to the server.
    val jsonSpec = upickle.default.writeJs(echartsPlot)

    val id = jsonSpec.hashCode
    val url = s"$VIZ_SERVER_ENDPOINT/$id"

    jsonSpec.plot(List.empty)

    page.navigate(url)
    page.waitForLoadState()

    assertThat(page.locator("div.chart canvas")).isVisible()
  }

  // Characters that would break the page if the text weren't escaped, and some that need the right charset.
  private val mermaidDiagram = Mermaid("""graph TD
    |  A["Zürich → <b>x</b>"] --> B["it's a #quot;test#quot; \\ </script>"]
    |  B --> C{"done?"}""".stripMargin)

  private def assertDiagramDrawn() =
    assertThat(page.locator("svg#mermaid-diagram")).isVisible()
    assertThat(page.locator("svg#mermaid-diagram g.node")).hasCount(3)
    assertThat(page.locator("svg#mermaid-diagram")).containsText("Zürich →")
    assertThat(page.locator("svg#mermaid-diagram")).containsText("done?")
  end assertDiagramDrawn

  test("mermaid diagram in a html file") {
    import viz.PlotTargets.tempHtmlFile
    navigateTo(mermaidDiagram.plot, page)
    assertDiagramDrawn()
  }

  test("mermaid labels longer than mermaid's default 200 pixels stay on one line") {
    import viz.PlotTargets.tempHtmlFile
    val formula = "f(x) = a * x^3 + b * x^2 + c * x + d"
    navigateTo(Mermaid(s"""graph TD\n  A["x"] --> B["$formula"]""").plot, page)
    val nodes = page.locator("svg#mermaid-diagram g.node")
    assertThat(nodes).hasCount(2)
    assertEqualsDouble(nodes.nth(1).boundingBox().height, nodes.nth(0).boundingBox().height, 1)
  }

  test("mermaid text that doesn't parse shows the reason") {
    import viz.PlotTargets.tempHtmlFile
    navigateTo(Mermaid("graph TD\n  A --> --> B").plot, page)
    assertThat(page.locator("pre.error")).containsText("line 2")
  }

  test("mermaid diagram on the viz server") {
    import viz.PlotTargets.websocket
    mermaidDiagram.plot
    page.navigate(s"$VIZ_SERVER_ENDPOINT/${ujson.Str(mermaidDiagram.text).hashCode}")
    assertDiagramDrawn()
  }

  val barPlot = (
    `$schema` = "https://vega.github.io/schema/vega-lite/v5.json",
    description = "BarChart",
    data = (
      values = Seq(
        (a = "A", b = 28),
        (a = "B", b = 55),
        (a = "C", b = 43),
        (a = "D", b = 91),
        (a = "E", b = 81),
        (a = "F", b = 53),
        (a = "G", b = 19),
        (a = "H", b = 87),
        (a = "I", b = 52)
      )
    ),
    mark = "bar",
    encoding = (
      x = (field = "a", `type` = "nominal", axis = (labelAngle = 0)),
      y = (field = "b", `type` = "quantitative")
    )
  )

  val echartsPlot = (
    title = (
      text = "ECharts Example"
    ),
    xAxis = (
      data = Seq("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    ),
    tooltip = (fake = ""),
    yAxis = (fake = ""),
    series = (
      name = "sales",
      `type` = "bar",
      data = Seq(120, 200, 150, 80, 70, 110, 130)
    )
  )

  override def afterAll(): Unit =
    page.close()
    browser.close()
    pw.close()

    server.stop()

    super.afterAll()
  end afterAll

end PlaywrightTest
