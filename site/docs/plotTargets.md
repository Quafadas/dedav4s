# Plot Targets

A plot target decides where a plot goes when you call `.plot`. It is a `given`, so you choose one by importing it. The setup objects bring in everything needed to plot, and most include a target:

| Import | Target | Module |
| --- | --- | --- |
| `io.github.quafadas.plots.SetupVegaBrowser.{*, given}` | `desktopBrowser` | `dedav4s` |
| `io.github.quafadas.plots.SetupVegaServer.{*, given}` | `websocket` | `dedav4s` |
| `io.github.quafadas.plots.SetupVegaNotebook.{*, given}` | `almond` | `dedav4s_notebook` |
| `io.github.quafadas.plots.SetupVega.{*, given}` | none, bring your own | `dedav4s` |

To use any other target, import `SetupVega` and the target:

```scala
import io.github.quafadas.plots.SetupVega.{*, given}
import viz.PlotTargets.tempHtmlFile
```

Import only one target at a time: two in the same scope are ambiguous, and `.plot` won't compile.

These are the available targets:

| Target | What it does |
| --- | --- |
| `viz.PlotTargets.desktopBrowser` | Opens the plot in a [browser window](#desktop-browser) on your desktop. |
| `viz.PlotTargets.websocket` | Sends the plot to a [websocket server](#websocket) on port 8085, which you must have started separately. |
| `viz.PlotTargets.publishToPort` | As `websocket`, on a port of your choice (a `given Int`). |
| `viz.notebook.NotebookTargets.almond` | Shows the plot in a [Jupyter or VS Code notebook](#almond), with a static copy that survives pushing the notebook to e.g. GitHub. Needs `dedav4s_notebook`. |
| `viz.PlotTargets.almond_js` | Shows Vega-Lite plots in a notebook with vega-embed, including tooltips and dark mode. No static copy. |
| `viz.static.StaticTargets.svg`, `.png` | Writes the plot to an [image file](#svg-and-png-files). Needs `dedav4s_static`. |
| `viz.PlotTargets.tempHtmlFile` | Writes the plot to a temporary HTML file, without opening it. |
| `viz.PlotTargets.tempFileSpec` | Writes the JSON spec to a temporary text file. |
| `viz.PlotTargets.printlnTarget` | [Prints](#printlntarget) the JSON spec. |
| `viz.PlotTargets.doNothing` | [Does nothing](#do-nothing). |

You can also [write your own](#your-own-target).

## Desktop Browser
The library writes a (temporary) file, assuming that

    java.io.File.createTempFile()

Is available. That temporary file assumes that you have an internet connection, and can resolve

    <script src="https://cdn.jsdelivr.net/npm/vega-embed@5"></script>
    <script src="https://cdn.jsdelivr.net/npm/vega@5"></script>
    <script src="https://cdn.jsdelivr.net/npm/vega-lite@5"></script>

Finally, we assume the existence of a

    java.awt.Desktop

Which has a browser available...

    java.awt.Desktop.browse()

And we browse to the temporary file created in step one. On some linux distributions, this may not work. Consider using the websocket target instead.

### Scala Native

`desktopBrowser`, `tempHtmlFile` and `tempFileSpec` are also published for Scala Native, as `dedav4s_native0.5_3`. There is no `java.awt.Desktop` there, so the file is opened with `open` on macOS, `explorer.exe` on Windows and WSL, and `xdg-open` elsewhere. The built-in charts (`plotBarChart` and friends) fetch their base spec with the `curl` command, so it must be on the `PATH`. Configuration files are not read on Native: set the output directory with a `dedavOutPath` system property or environment variable. The notebook, websocket, SVG and PNG targets are JVM only.

## Websocket

Start the server, in a seperate terminal. You can do this using coursier in one line.

```shell
cs launch io.github.quafadas:dedav4s_3:@VERSION@ -M viz.websockets.serve -- 8085
```

This should start a server on port 8085. Check by visiting http://localhost:8085 in your browser. It should say "connected and waiting".

You can then use the `publishToPort` plot or `websocket` target, which will send the spec, to the server listening on that port.

### Multiple plots
I often want to see multiple plots. Navigate to
`http://localhost:8085/view/hi`, and you'll see "connected and waiting" again.
`http://localhost:8085/view/bob`, and you'll see "connected and waiting" again.

Now, you'll need to update the desription of the chart, to match the trailing path of the url. e.g.

```scal
given port: Int = 8085
List(("A",0),("B",-8),("C",20)).plotBarChart(List(spec => spec("description") = "hi"))
List(("A",5),("B",8),("C",-1)).plotBarChart(List(spec => spec("description") = "bob"))
```

And both browser tabs will now update with their respective plots.

## [Almond](https://www.almond.sh)

<img src="almond.gif" width=90% height=90% />

The almond target lives in its own module, because it brings a JavaScript engine with it:

```scala
//> using dep io.github.quafadas::dedav4s_notebook:@VERSION@

import io.github.quafadas.plots.SetupVegaNotebook.{*, given}
```

Then call `.plot` as anywhere else. There is an [example notebook](https://github.com/Quafadas/dedav4s/blob/main/notebook/examples/almond.ipynb) in the repository.

Each plot is published as one notebook output with several representations, and each viewer shows the best one it can:

- Vega and Vega-Lite specs as their own mimetypes, which JupyterLab and VS Code render interactively.
- A static SVG. Static viewers, such as GitHub or nbviewer, don't run code and don't know the Vega mimetypes, so they show this instead. Without it, a pushed notebook loses its plots.
- Plain text, as a last resort.

Vega and Vega-Lite plots are followed by a link that opens the spec in the [online Vega editor](https://vega.github.io/editor/).

The SVG is rendered in the JVM, by the same renderer as the [SVG and PNG targets](#svg-and-png-files). Nothing extra needs installing, but there is a cost: the module adds about 64MB of dependencies, and the first plot of a session takes a second or so while the engine starts. Plots after that render in tens of milliseconds.

- **ECharts** has no notebook mimetype, so ECharts plots are shown as the static SVG everywhere.
- **Sizing**: a notebook output has no size of its own, so specs sized to their container (`"width": "container"`, or `Utils.fillDiv`) and ECharts plots are rendered at 640 x 400. For Vega-Lite this applies to the interactive plot too, so it matches the static copy; no per-plot fixed size is needed. See [Notebook options](#notebook-options) to change the size.
- **Data from URLs** is fetched over http(s) for the static render, as a browser would. Relative URLs can't be resolved; those plots get no static image, and a one line note on stderr says why. The interactive plot is unaffected.
- **JDK 24+** prints a one-time JVM warning about GraalJS's use of native access and `sun.misc.Unsafe`. It goes to the kernel's log, not the notebook. `--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow` in the kernel's JVM options silence it.

### Notebook options

To change the defaults, define the target yourself with `almondWith`. Import `SetupVega` rather than `SetupVegaNotebook`, which already includes the default target:

```scala
import io.github.quafadas.plots.SetupVega.{*, given}
import viz.notebook.{NotebookOptions, NotebookTargets}

given viz.PlotTarget = NotebookTargets.almondWith(NotebookOptions(width = 800, height = 500))
```

| Option | Default | Effect |
| --- | --- | --- |
| `width`, `height` | 640, 400 | Size of ECharts plots, and of specs sized to their container. Specs with their own size keep it. |
| `staticSvg` | `true` | Publish the static SVG. Without it, static viewers show only text, and so does every viewer for ECharts plots. |
| `editorLink` | `true` | Publish the link to the online Vega editor. Links over 32,000 characters (big inline datasets) are always left out. |

### almond_js

For Vega-Lite plots with tooltips and dark mode, `PlotTargets.almond_js` renders with vega-embed instead. It is in core, so it doesn't need the notebook module. Its output is JavaScript, which static viewers drop, and it doesn't support ECharts.

```scala
import io.github.quafadas.plots.SetupVega.{*, given}
import viz.PlotTargets.almond_js
```

## VSCode
Open a `.ipynb` with an almond kernel, and use the [almond](#almond) target as above.

## Gitpod

Gitpod support is kind of brittle and needs a little config. Not testewd recently. By default, dedav will attempt to contact port 48485 of a webserver it starts in the pod. It will detect the pod address through the gitpod [environment variables](https://www.gitpod.io/docs/environment-variables).

You may change the port number, by setting the environment variable ```DEDAV_POD_PORT```. If it is not set, it's default port is 48485.

The port number, you will need to set in the configuration of your gitpod project. In your .gitpod.yml

```
ports:
  - port: 48485
    onOpen: open-browser
    visibility: public
```
48485 is if you do not require a custom port. In your repl, try...

```scala
import viz.PlotTargets.gitpod
import viz.vegaFlavour
import viz.extensions.RawIterables.*

List(("A",5),("B",8),("C",-1)).plotBarChart(List())
List(("A",5),("B",8),("C",-1)).plotBarChart(List())
```

The duplicates command is deliberate. The first request will be ignored - it starts the webserver behind the scenes. Unfortunately, I can't find a way to wait for that process to finish, and then send the request - gitpod appears to wait to open up the ports, until the command has finished executing. I am outsmarted...


## Do Nothing
```scala
import viz.PlotTargets.doNothing
import viz.extensions.RawIterables.*

List(("A",5),("B",8),("C",-1)).plotBarChart(List())
```
To no ones surprise, does nothing! The implementation simply executes unit ```()```. I regret the CPU cycles :-).

Importantly, this is default behaviour - important when we reach scala JS.

## printlnTarget

Formats and prints the final JSON spec to the console.

```scala mdoc:reset
import viz.PlotTargets.printlnTarget
import viz.vegaFlavour
import viz.extensions.*

List(("A",5),("B",8),("C",-1)).plotBarChart(List())
```

## SVG and PNG files

The `svg` and `png` targets write the plot to an image file and return its path. They live in their own module, because they bring a JavaScript engine with them:

```scala
//> using dep io.github.quafadas::dedav4s_static:@VERSION@

import viz.static.StaticTargets.png
val pathToPNG = (1 to 10).plotBarChart()
```
![as png](assets/plot-10805531892109353827.png)

```scala
import viz.static.StaticTargets.svg
val pathToSVG = (1 to 10).plotBarChart()
```

Both work for Vega, Vega-Lite and ECharts plots. Nothing extra needs installing: the SVG is rendered in the JVM by running the vega, vega-lite and echarts browser bundles in [GraalJS](https://www.graalvm.org/javascript/), and the PNG is that SVG rasterised by [JSVG](https://github.com/weisJ/jsvg). The module adds about 65MB of dependencies, and the first plot of a session takes a second or so while the engine starts.

- **Sizing**: specs sized to their container (`"width": "container"`, or `Utils.fillDiv`) and ECharts plots are rendered at 640 x 400. PNGs are rasterised at 2 pixels per SVG unit, to stay sharp on high density screens. To change either, use `StaticTargets.svgWith(StaticOptions(...))` or `StaticTargets.pngWith(StaticOptions(...))`.
- **Data from URLs** is fetched over http(s), as a browser would. Relative URLs can't be resolved, and the plot fails with an exception saying why.
- **In code**, without a plot target: `viz.static.StaticRenderer.svg` and `.png` return the image, or the reason it failed.
- **PDF**: there is no PDF target.

## Your own target

A target is an implementation of `viz.PlotTarget`, or of `viz.UnitTarget` if it returns nothing. It receives the finished spec and the charting library it is for. It can also wrap an existing target:

```scala
import io.github.quafadas.plots.SetupVega.{*, given}

given logged: viz.UnitTarget with
  def show(spec: ujson.Value, library: viz.ChartLibrary): Unit =
    println(s"plotting a $library chart")
    viz.PlotTargets.desktopBrowser.show(spec, library)
```
