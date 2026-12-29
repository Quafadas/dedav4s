package viz

class NativeBrowserSuite extends munit.FunSuite:

  private val file = os.root / "tmp" / "plot-1.html"

  test("macOS opens the file with open") {
    assertEquals(PlotTargets.openCommand(file, "Mac OS X"), Seq("open", file.toString))
  }

  test("Windows opens the file with explorer.exe") {
    assertEquals(PlotTargets.openCommand(file, "Windows 11"), Seq("explorer.exe", file.toString))
  }

  test("Linux and anything else opens the file with xdg-open") {
    assertEquals(PlotTargets.openCommand(file, "Linux"), Seq("xdg-open", file.toString))
    assertEquals(PlotTargets.openCommand(file, "FreeBSD"), Seq("xdg-open", file.toString))
  }

  test("the JSON is read out of a highlighted Vega-Lite example page") {
    val page =
      """<html><body><pre><code class="language-json"><span class="p">{</span>
        |  &quot;mark&quot;: &quot;bar&quot;, "description": "a &lt;b&gt; &amp; &#39;c&#39; &#x263A;"
        |}</code></pre><code class="language-json">{"second": true}</code></body></html>""".stripMargin
    val spec = ujson.read(PlatformGetSpec.exampleSpec(page))
    assertEquals(spec("mark").str, "bar")
    assertEquals(spec("description").str, "a <b> & 'c' ☺")
  }

  test("a page with no JSON block is reported") {
    intercept[RuntimeException](PlatformGetSpec.exampleSpec("<html></html>"))
  }
end NativeBrowserSuite
