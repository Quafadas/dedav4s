package viz

import munit.FunSuite

class MermaidTest extends FunSuite:

  private val text = "graph TD\n  A[\"a \\ b\"] --> B"

  test("plot hands the target the text, and picks the library itself") {
    var seen: Option[(ujson.Value, ChartLibrary)] = None
    given UnitTarget = new UnitTarget:
      def show(spec: ujson.Value, library: ChartLibrary): Unit = seen = Some((spec, library))

    val _ = Mermaid(text).plot
    assertEquals(seen, Some((ujson.Str(text), ChartLibrary.Mermaid)))
  }

  test("printlnTarget prints mermaid as is, and other specs as JSON") {
    def printed(spec: ujson.Value, library: ChartLibrary): String =
      val out = java.io.ByteArrayOutputStream()
      Console.withOut(out)(PlotTargets.printlnTarget.show(spec, library))
      out.toString("UTF-8")
    end printed

    assertEquals(printed(ujson.Str(text), ChartLibrary.Mermaid), text + "\n")
    assertEquals(printed(ujson.Obj("width" -> 400), ChartLibrary.Vega), "{\"width\":400}\n")
  }
end MermaidTest
