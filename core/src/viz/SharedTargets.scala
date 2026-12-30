package viz

//type VizReturn

trait LowPriorityPlotTarget:
  def show(spec: ujson.Value, library: ChartLibrary): VizReturn
end LowPriorityPlotTarget

/** Where a chart goes when `.plot` is called. Implement this (or [[UnitTarget]]) and put it in given scope to send
  * charts somewhere of your own choosing.
  */
trait PlotTarget extends LowPriorityPlotTarget

/** A [[PlotTarget]] that returns nothing, which is what most targets are. For example:
  * {{{
  * given logged: viz.UnitTarget with
  *   def show(spec: ujson.Value, library: viz.ChartLibrary): Unit =
  *     println(s"plotting a $library chart")
  *     viz.PlotTargets.desktopBrowser.show(spec, library)
  * }}}
  */
trait UnitTarget extends PlotTarget:
  def show(spec: ujson.Value, library: ChartLibrary): Unit
end UnitTarget

trait SharedTargets:

  given doNothing: UnitTarget with
    override def show(spec: ujson.Value, library: ChartLibrary): Unit = ()
  end doNothing

  given printlnTarget: UnitTarget with
    override def show(spec: ujson.Value, library: ChartLibrary): Unit =
      println(specText(spec, library))
  end printlnTarget
end SharedTargets
