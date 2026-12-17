package viz

import os.ResourcePath

/** Plots from classpath resources, as os-lib reads them. os-lib has no resource support on Scala Native. */
private[viz] trait PlatformPlottable:

  // given pprp: PlatformPlot[ResourcePath] = new PlatformPlot[ResourcePath]:
  extension (plottable: ResourcePath)(using plotTarget: LowPriorityPlotTarget, chartLibrary: ChartLibrary)
    def plot(
        mods: Seq[ujson.Value => Unit]
    ): VizReturn =
      val spec = os.read(plottable)
      val modifiedSpec = ujson.read(spec).applyMods(mods)
      plotTarget.show(modifiedSpec, chartLibrary)

    end plot

    def plot: VizReturn =
      val spec = os.read(plottable)
      plotTarget.show(ujson.read(spec), chartLibrary)

    end plot

  end extension

end PlatformPlottable
