package viz

/** The browser side of Mermaid, shared by the HTML file targets and the websocket server. */
private[viz] object MermaidJs:

  val scriptUrl = "https://cdn.jsdelivr.net/npm/mermaid@13.0.0/dist/mermaid.min.js"

  /** Pixels at which flowchart labels wrap. Mermaid's default is narrower, and splits formulas awkwardly. */
  val wrappingWidth = 600

  /** JS that draws a diagram, or shows Mermaid's error message if the text doesn't parse.
    *
    * @param text
    *   JS expression for the diagram's text
    * @param element
    *   JS expression for the element to draw in
    */
  def render(text: String, element: String): String =
    s"""(function(text, element) {
       |  mermaid.initialize({
       |    startOnLoad: false,
       |    suppressErrorRendering: true,
       |    flowchart: { wrappingWidth: $wrappingWidth }
       |  });
       |  mermaid.render('mermaid-diagram', text).then(
       |    function(result) { element.innerHTML = result.svg; },
       |    function(error) {
       |      const message = document.createElement('pre');
       |      message.className = 'error';
       |      message.textContent = error.message;
       |      element.replaceChildren(message);
       |    }
       |  );
       |})($text, $element);""".stripMargin

  /** A JSON value as a JS expression that is safe inside a `<script>` element, whatever text it contains. */
  def literal(json: String): String = json.replace("<", "\\u003c")
end MermaidJs
