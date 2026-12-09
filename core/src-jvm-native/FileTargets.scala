package viz

private[viz] sealed trait Extension(val ext: String)

private[viz] case object Png extends Extension(".png")
private[viz] case object Svg extends Extension(".svg")
private[viz] case object Pdf extends Extension(".pdf")
private[viz] case object Html extends Extension(".html")
private[viz] case object Txt extends Extension(".txt")

private[viz] trait TempFileTarget(val ext: Extension) extends PlotTarget:
  def showWithTempFile(spec: String, path: os.Path, lib: ChartLibrary): Unit
end TempFileTarget

/** Targets that write the plot to a file, and the desktop browser target which then opens that file. Shared by the JVM
  * and Native platforms; each supplies its own [[openBrowserWindow]].
  */
private[viz] trait FileTargets:

  /** Opens `uri`, a file written by one of these targets, in the user's browser. */
  def openBrowserWindow(uri: java.net.URI): Unit

  lazy val conf = org.ekrich.config.ConfigFactory.load()

  lazy val outPath: Option[String] =
    if conf.hasPath("dedavOutPath") then Some(conf.getString("dedavOutPath"))
    else None

  def outPathRoot: Option[String] = outPath

  /** WSL sets WSL_DISTRO_NAME in every shell, and its kernels identify as microsoft */
  lazy val isWsl: Boolean =
    sys.env.contains("WSL_DISTRO_NAME") ||
      scala.util.Try(os.read(os.root / "proc" / "version").toLowerCase.contains("microsoft")).getOrElse(false)

  /** Hands the file to Windows: wslpath gives a \\wsl.localhost\... path a Windows browser can read. */
  protected def openFromWsl(path: os.Path): Unit =
    val winPath = os.proc("wslpath", "-w", path.toString).call().out.trim()
    // explorer.exe exits with 1 even when it succeeds
    val _ = os.proc("explorer.exe", winPath).call(check = false)
  end openFromWsl

  private[viz] def tempFileHtml(spec: String, lib: ChartLibrary): String =
    lib match
      case ChartLibrary.Vega =>
        raw"""<!DOCTYPE html>
            <html>
            <head>
            <meta charset="utf-8" />
            <!-- Import Vega & Vega-Lite -->
            <script src="https://cdn.jsdelivr.net/npm/vega@5"></script>
            <script src="https://cdn.jsdelivr.net/npm/vega-lite@5"></script>
            <!-- Import vega-embed -->
            <script src="https://cdn.jsdelivr.net/npm/vega-embed@5"></script>
            <style>
                div#vis {
                    width: 95vmin;
                    height:95vmin;
                    style="position: fixed; left: 0; right: 0; top: 0; bottom: 0"
                }
            </style>
            </head>
            <body>
                <div id="vis"></div>

            <script type="text/javascript">
            const spec = ${spec};
            vegaEmbed('#vis', spec, {
                renderer: "svg", // renderer (canvas or svg)
                container: "#vis", // parent DOM container
                hover: true, // enable hover processing
                actions: {
                  editor : true
                }
            }).then(function(result) {

            })
            </script>
            </body>
            </html>"""
      case ChartLibrary.Echarts => raw"""
          <!DOCTYPE html>            <html>
              <head>
                <meta charset="utf-8" />
                <title>ECharts</title>
                <!-- Include the ECharts file you just downloaded -->
                <script src="https://cdn.jsdelivr.net/npm/echarts@5.6.0/dist/echarts.min.js"></script>
              </head>
              <body>
                <!-- Prepare a DOM with a defined width and height for ECharts -->
                <div id="main" style="width: 100vw;height:100vh;"></div>
                <script type="text/javascript">
                  // Initialize the echarts instance based on the prepared dom
                  var myChart = echarts.init(document.getElementById('main'));

                  // Specify the configuration items and data for the chart
                  var option = $spec;

                  // Display the chart using the configuration items and data just specified.
                  myChart.setOption(option);
                </script>
              </body>
            </html>
        """

  given tempHtmlFile: PlotTarget = new TempFileTarget(Html):
    def show(spec: ujson.Value, lib: ChartLibrary): VizReturn =
      val tmpPath = outPath match
        case Some(path) =>
          os.temp(dir = os.Path(path), suffix = ".html", prefix = "plot-")
        case None =>
          os.temp(suffix = ".html", prefix = "plot-")
      showWithTempFile(spec.toString, tmpPath, lib)
      tmpPath
    end show

    override def showWithTempFile(spec: String, path: os.Path, lib: ChartLibrary): Unit =
      val theHtml = tempFileHtml(spec, lib)
      os.write.over(path, theHtml)
    end showWithTempFile

  given desktopBrowser: PlotTarget = new TempFileTarget(Html):

    def show(spec: ujson.Value, lib: ChartLibrary): VizReturn =
      val tmpPath = outPath match
        case Some(path) =>
          os.temp(dir = os.Path(path), suffix = ".html", prefix = "plot-", deleteOnExit = false)
        case None =>
          os.temp(suffix = ".html", prefix = "plot-", deleteOnExit = false)
      showWithTempFile(spec.toString, tmpPath, lib)
      tmpPath
    end show

    override def showWithTempFile(spec: String, path: os.Path, lib: ChartLibrary): Unit =
      val theHtml = tempFileHtml(spec, lib)
      os.write.over(path, theHtml)
      openBrowserWindow(path.toNIO.toUri())
    end showWithTempFile

  given tempFileSpec: PlotTarget = new TempFileTarget(Txt):
    def show(spec: ujson.Value, lib: ChartLibrary): viz.VizReturn =
      val tmpPath = outPath match
        case Some(path) =>
          os.temp(dir = os.Path(path), suffix = ".txt", prefix = "plot-")
        case None =>
          os.temp(suffix = ".txt", prefix = "plot-")
      showWithTempFile(spec.toString, tmpPath, lib)
      tmpPath
    end show

    override def showWithTempFile(spec: String, path: os.Path, lib: ChartLibrary): Unit =
      os.write.over(path, spec)
  end tempFileSpec
end FileTargets
