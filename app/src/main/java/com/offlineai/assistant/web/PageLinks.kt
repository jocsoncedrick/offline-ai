package com.offlineai.assistant.web

import java.net.URI

/**
 * Web links pasted into a message ("Summarise this https://…"), and the readable text of the
 * pages they lead to, so the AI answers from the page itself rather than a search about it.
 */
object PageLinks {
  /** At most this many links in one message are read. */
  const val MAX_LINKS = 2

  /** Below this much text, a page is treated as unreadable (for example one built by scripts). */
  const val MIN_TEXT = 200

  private val LINK = Regex("""https?://[^\s<>"'`\])}]+""", RegexOption.IGNORE_CASE)

  /** The http and https links in [text], without trailing full stops or commas, public sites only. */
  fun find(text: String): List<String> =
    LINK.findAll(text)
      .map { it.value.trimEnd('.', ',', ';', ':', '!', '?', '،', '؛') }
      .filter { isPublic(it) }
      .distinct()
      .take(MAX_LINKS)
      .toList()

  /** False for the phone itself and home or office networks, which a pasted link should never reach. */
  fun isPublic(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull()?.lowercase()?.trimEnd('.') ?: return false
    if (host.isEmpty() || host == "localhost" || host.endsWith(".local") || host.endsWith(".localhost")) return false
    if (host.endsWith(".internal") || host.endsWith(".lan") || host.endsWith(".home")) return false
    if (host.startsWith("[")) return false
    val parts = host.split('.')
    if (parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }) {
      val (a, b) = parts[0].toInt() to parts[1].toInt()
      return !(a == 10 || a == 127 || a == 0 || (a == 169 && b == 254) || (a == 172 && b in 16..31) ||
        (a == 192 && b == 168) || (a == 100 && b in 64..127))
    }
    return '.' in host
  }

  /**
   * False when [host] leads to the phone itself or a home or office network, after looking up its
   * address. A public-sounding name can still point to a private address.
   */
  fun reachesPublicAddress(host: String): Boolean {
    val addresses = runCatching { java.net.InetAddress.getAllByName(host) }.getOrNull() ?: return false
    return addresses.isNotEmpty() && addresses.none { isPrivate(it) }
  }

  fun isPrivate(address: java.net.InetAddress): Boolean {
    if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
      address.isAnyLocalAddress || address.isMulticastAddress) return true
    val bytes = address.address
    if (bytes.size == 4) {
      val a = bytes[0].toInt() and 0xff
      val b = bytes[1].toInt() and 0xff
      return a == 0 || (a == 100 && b in 64..127)
    }
    // IPv6 unique local addresses (fc00::/7).
    return (bytes[0].toInt() and 0xfe) == 0xfc
  }

  private val CHARSET = Regex("""charset\s*=\s*["']?([A-Za-z0-9_.:-]+)""", RegexOption.IGNORE_CASE)
  private val XML_ENCODING = Regex("""^<\?xml[^>]*encoding\s*=\s*["']([A-Za-z0-9_.:-]+)""")

  /**
   * A downloaded page or feed as text, read in the alphabet it says it uses: the server's
   * [contentType] first, then the page's own tag. Many older Arabic sites use windows-1256, which
   * came out as unreadable marks when everything was read as UTF-8.
   */
  fun decode(bytes: ByteArray, contentType: String?): String {
    val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
    val name =
      contentType?.let { CHARSET.find(it) }?.groupValues?.get(1)
        ?: XML_ENCODING.find(head)?.groupValues?.get(1)
        ?: CHARSET.find(head)?.groupValues?.get(1)
    val charset = name?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
    return String(bytes, charset)
  }

  /** The page's title, from its og:title or title tag. */
  fun title(html: String): String {
    val og =
      Regex("""<meta[^>]+property=["']og:title["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        .find(html)?.groupValues?.get(1)
    val tag = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
      .find(html)?.groupValues?.get(1)
    return WebParse.plainText(og ?: tag ?: "").take(160)
  }

  /**
   * The readable text of a page: the article or main part when there is one, without menus,
   * scripts, headers and footers, with paragraphs on their own lines.
   */
  fun readable(html: String): String {
    var body = html
    for (tag in DROPPED) {
      body = body.replace(Regex("<$tag\\b[^>]*>.*?</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
    }
    body = body.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
    val main =
      listOf("article", "main").firstNotNullOfOrNull { tag ->
        Regex("<$tag\\b[^>]*>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
          .findAll(body).map { it.groupValues[1] }.maxByOrNull { it.length }
          ?.takeIf { WebParse.plainText(it).length >= MIN_TEXT }
      }
    val part = main ?: body
    val lined = part.replace(BREAKS, "\n")
    return lined
      .split('\n')
      .map { WebParse.plainText(it) }
      .filter { it.isNotEmpty() }
      .joinToString("\n")
      .replace(Regex("\n{3,}"), "\n\n")
      .trim()
  }

  private val DROPPED = listOf("script", "style", "noscript", "svg", "nav", "header", "footer", "aside", "form", "template", "iframe")
  private val BREAKS = Regex("</?(p|div|br|h[1-6]|li|tr|section|blockquote|pre|dd|dt)\\b[^>]*>", RegexOption.IGNORE_CASE)
}
