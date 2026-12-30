package viz

import munit.FunSuite

class MermaidFileTest extends FunSuite:

  test("tempFileSpec writes mermaid as is, not as a JSON string") {
    val text = "graph TD\n  A[\"a\"] --> B"
    Mermaid(text).plot(using PlotTargets.tempFileSpec) match
      case path: os.Path => assertEquals(os.read(path), text)
      case ()            => fail("no path")
    end match
  }
end MermaidFileTest
