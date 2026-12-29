package viz

object PlotTargets extends SharedTargets with FileTargets:

  /** sconfig cannot load configuration files on Scala Native, so `dedavOutPath` comes from a system property or an
    * environment variable of that name.
    */
  lazy val outPath: Option[String] =
    sys.props.get("dedavOutPath").orElse(sys.env.get("dedavOutPath")).map(_.trim).filter(_.nonEmpty)

  /** The command that opens `file` in the default browser, for an OS named as `os.name` names it. WSL is handled
    * separately, by [[openFromWsl]].
    */
  private[viz] def openCommand(file: os.Path, osName: String): Seq[String] =
    val name = osName.toLowerCase
    if name.contains("mac") || name.contains("darwin") then Seq("open", file.toString)
    // explorer.exe passes a file to its default handler, as `open` and `xdg-open` do
    else if name.contains("windows") then Seq("explorer.exe", file.toString)
    else Seq("xdg-open", file.toString)
    end if
  end openCommand

  override def openBrowserWindow(uri: java.net.URI): Unit =
    println(s"opening browser window at $uri")
    val file = os.Path(java.nio.file.Paths.get(uri))
    if isWsl then openFromWsl(file)
    else
      val command = openCommand(file, sys.props.getOrElse("os.name", ""))
      try
        // explorer.exe exits with 1 even when it succeeds, so the exit code says nothing
        val _ = os.proc(command).call(check = false)
      catch
        case e: Exception =>
          println(
            s"Failed to open a browser window with ${command.head}: ${e.getMessage}. The plot was written to $file."
          )
      end try
    end if
  end openBrowserWindow

end PlotTargets
