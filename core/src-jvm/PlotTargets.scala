package viz

import java.awt.Desktop
import java.net.URLEncoder
import almond.api.JupyterApi
import almond.api.JupyterAPIHolder.value
import viz.websockets.WebsocketVizServer
import viz.websockets.WebsocketGitPodServer

implicit val ec: scala.concurrent.ExecutionContext = scala.concurrent.ExecutionContext.global

object PlotTargets extends SharedTargets with FileTargets:

  lazy val conf = org.ekrich.config.ConfigFactory.load()

  lazy val outPath: Option[String] =
    if conf.hasPath("dedavOutPath") then Some(conf.getString("dedavOutPath"))
    else None

  override def openBrowserWindow(uri: java.net.URI): Unit =
    println(s"opening browser window at $uri")
    if isWsl then openFromWsl(os.Path(java.nio.file.Paths.get(uri)))
    else if Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE) then
      println("using java.awt.Desktop")
      Desktop.getDesktop().browse(uri)
    else
      /* Hail Mary...
        https://stackoverflow.com/questions/5226212/how-to-open-the-default-webbrowser-using-java
        If you are reading this part of the source code, it is likely because you had a crash on your OS.
        It is not easy for me to test all OSs out there!
        Websockets should work. But...
        If you wish, consider cloning
        https://github.com/Quafadas/dedav4s.git
        run:
        sbt console
        Then copy and paste...
        import viz.PlotTargets.desktopBrowser
        import viz.extensions.*
        List(1,4,6,7,4,4).plotBarChart()
        and you should have a reproduces your crash in a dev environment... and maybe fix for your OS?
        PR welcome :-) ...
       */
      val runtime = java.lang.Runtime.getRuntime()

      try
        val _ = runtime.exec(Array[String]("xdg-open", uri.toString))
      catch
        case e: Exception =>
          println(
            s"Failed to open browser window with xdg-open: ${e.getMessage}. A probably cause is that xdg-utils are not installed."
          )
      end try
      println("opened browser window")
      ()
    end if
  end openBrowserWindow

  // The `almond` target lives in the dedav4s_notebook module (viz.notebook.NotebookTargets.almond), with a static
  // SVG fallback from dedav4s_static.

  /** A PlotTarget implementation for rendering Vega-Lite visualizations in Almond Jupyter notebooks.
    *
    * This target creates an HTML div container with a unique ID, applies custom styling for proper embedding, and
    * executes JavaScript to load Vega, Vega-Lite, and Vega-Embed libraries from CDN before rendering the visualization
    * specification.
    *
    * The rendering is performed asynchronously using ES modules imported from jsDelivr CDN. Any errors during the
    * rendering process are caught and displayed as red error messages in the output div.
    *
    * @note
    *   Requires an implicit `JupyterApi` (Almond kernel) to be in scope for publishing HTML and JavaScript content to
    *   the notebook.
    * @note
    *   The visualization is rendered in "vega-lite" mode using vega-embed.
    */
  given almond_js: PlotTarget = new UnitTarget:
    override def show(spec: ujson.Value, lib: ChartLibrary): Unit =
      if lib != ChartLibrary.Vega then throw new Exception("almond_js PlotTarget only supports Vega / Vega-Lite charts")
      end if

      val kernel = summon[JupyterApi]
      val vizId3 = s"viz-${java.util.UUID.randomUUID().toString.replace("-", "")}"

      kernel.publish.html(s"""<div id="$vizId3"></div>""")
      kernel.publish.html(
        s"""<style> #$vizId3.vega-embed {width:100%; display:flex;} #$vizId3.vega-embed details, #$vizId3.vega-embed summary {position: relative;} </style>"""
      )

      kernel.publish.js(s"""
      (async function() {
        var outputDiv = document.getElementById("$vizId3");

        try {
          const vega = await import("https://cdn.jsdelivr.net/npm/vega@5/+esm");
          const vegaLite = await import("https://cdn.jsdelivr.net/npm/vega-lite@5/+esm");
          const vegaEmbed = await import("https://cdn.jsdelivr.net/npm/vega-embed@6/+esm");

          // Detect dark mode - check multiple sources
          function isDarkMode() {
            // 1. Check CSS media query (works in most browsers)
            if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) {
              return true;
            }
            // 2. Check VS Code's body attribute (notebook specific)
            if (document.body.getAttribute('data-vscode-theme-kind')?.includes('dark')) {
              return true;
            }
            // 3. Check for dark class on body
            if (document.body.classList.contains('vscode-dark')) {
              return true;
            }
          return false;
          }
          const theme = isDarkMode() ? 'dark' : 'default';

          await vegaEmbed.default(outputDiv, ${ujson.write(spec)}, {mode: "vega-lite", theme: theme});
        } catch (err) {
          outputDiv.innerHTML = "<b style='color:red'>Error: " + err.message + "</b>";
        }
      })();
      """)
    end show

  given publishToPort(using portI: Int): UnitTarget = new UnitTarget:
    override def show(spec: ujson.Value, lib: ChartLibrary): Unit =
      val chartType = lib match
        case ChartLibrary.Vega    => "vega"
        case ChartLibrary.Echarts => "echarts"
      val descriptionOrHashcode = spec.objOpt
        .flatMap(_.get("description"))
        .flatMap(_.strOpt)
        .getOrElse(spec.hashCode.toString)
      val chartId = URLEncoder.encode(descriptionOrHashcode, "UTF-8")

      requests.post(s"http://localhost:$portI/viz/$chartType/$chartId", data = spec)
      ()
    end show
  end publishToPort

  inline def DEFAULT_WEBSOCKET_SERVER_PORT = 8085
  given websocket: UnitTarget = publishToPort(using DEFAULT_WEBSOCKET_SERVER_PORT)

  // given gitpod: UnitTarget = new UnitTarget:
  //   override def show(spec: String, lib: ChartLibrary): Unit =
  //     if WebsocketGitPodServer.firstTime then
  //       println(s"starting local server on $port")
  //       println(s"Open a browser at https://${WebsocketGitPodServer.port}-${WebsocketGitPodServer.gitpod_address}")
  //       println(
  //         "Your plot request was ignored because it appeared to be the first one and we needed to start a webserver. Try it again..."
  //       )
  //     else requests.post(s"${WebsocketGitPodServer.gitpod_postTo}", data = spec)
  //     end if
  //     ()
  //   end show

  // The `png` and `svg` targets live in the dedav4s_static module (viz.static.StaticTargets), which renders inside the
  // JVM with a JS engine.
end PlotTargets
