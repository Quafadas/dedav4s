package userland

import munit.FunSuite
import viz.ChartLibrary
import viz.PlotTarget
import viz.UnitTarget

// Lives outside package viz on purpose: users must be able to write their own targets.
class UserTargetTest extends FunSuite:

  test("a target defined outside package viz receives the spec") {
    var seen: Option[(ujson.Value, ChartLibrary)] = None

    val recording: UnitTarget = new UnitTarget:
      def show(spec: ujson.Value, library: ChartLibrary): Unit = seen = Some((spec, library))

    val asPlotTarget: PlotTarget = recording
    val spec = ujson.Obj("width" -> 400)
    asPlotTarget.show(spec, ChartLibrary.Vega)

    assertEquals(seen, Some((spec, ChartLibrary.Vega)))
  }
end UserTargetTest
