package viz

import viz.vega.Framework
import viz.vega.Framework.*

/** Scala Native has no HTTP client in its standard library, so specs are fetched with the `curl` command, which ships
  * with macOS, Windows 10 and later, and almost every Linux distribution.
  */
private[viz] abstract class PlatformGetSpec(val url: String, val f: Framework):

  lazy val jsonSpec: ujson.Value = f match
    case Vega     => ujson.read(PlatformGetSpec.get(url))
    case VegaLite => ujson.read(PlatformGetSpec.exampleSpec(PlatformGetSpec.get(url)))
end PlatformGetSpec

private[viz] object PlatformGetSpec:

  def get(url: String): String =
    val result = os
      .proc("curl", "--fail", "--silent", "--show-error", "--location", "--max-time", "30", url)
      .call(check = false, stderr = os.Pipe)
    if result.exitCode != 0 then throw new RuntimeException(s"Fetching $url with curl failed: ${result.err.trim()}")
    end if
    result.out.text()
  end get

  private val codeBlock = """(?s)<code[^>]*class="[^"]*language-json[^"]*"[^>]*>(.*?)</code>""".r
  private val tag = """<[^>]+>""".r
  private val numericEntity = """&#(x?)([0-9a-fA-F]+);""".r

  /** The JSON in the first `language-json` code block of a Vega-Lite example page, as text: syntax highlighting tags
    * removed and entities decoded.
    */
  def exampleSpec(html: String): String =
    val block = codeBlock
      .findFirstMatchIn(html)
      .getOrElse(throw new RuntimeException("No language-json code block found in the Vega-Lite example page"))
      .group(1)
    unescape(tag.replaceAllIn(block, ""))
  end exampleSpec

  private def unescape(text: String): String =
    val numeric = numericEntity.replaceAllIn(
      text,
      m =>
        val code = Integer.parseInt(m.group(2), if m.group(1).isEmpty then 10 else 16)
        scala.util.matching.Regex.quoteReplacement(String(Character.toChars(code)))
    )
    numeric
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&apos;", "'")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
  end unescape
end PlatformGetSpec
