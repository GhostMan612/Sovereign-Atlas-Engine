// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.geo.gis

import com.sovereignatlas.atlas.core.LngLat
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import com.sovereignatlas.atlas.geo.render.RenderProperty
import java.io.InputStream
import java.io.Reader
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.util.UUID

object KmlStreamingParser {

    const val MAX_VERTICES = 100_000

    /**
     * Property key carrying a parsed coordinate altitude (KML third coordinate
     * value) into the feature bag. `LngLat` has no altitude field by design, so
     * elevation rides as a [RenderProperty.Number] instead of in the geometry.
     * An explicit ExtendedData property of the same name wins over the parsed
     * altitude.
     */
    private const val ELEVATION_PROPERTY = "elevation_m"

    private const val READ_CHUNK_SIZE = 8192
    private const val MAX_PLACEMARK_CHARS = 2_000_000
    private const val MAX_GEOMETRY_NESTING = 16

    /** Whitespace around a comma inside a coordinate tuple (A18). */
    private val commaWhitespace = Regex("\\s*,\\s*")

    fun parse(
        inputStream: InputStream,
        datasetId: String = UUID.randomUUID().toString(),
        datasetName: String = "KML Layer",
        sourcePathOrUri: String? = null,
        isKmz: Boolean = false,
    ): GisDataset {
        val reader = inputStream.bufferedReader(StandardCharsets.UTF_8)
        return reader.use { parseFromReader(it, datasetId, datasetName, sourcePathOrUri, isKmz) }
    }

    fun parseString(
        kmlText: String,
        datasetId: String = UUID.randomUUID().toString(),
        datasetName: String = "KML Layer",
        sourcePathOrUri: String? = null,
        isKmz: Boolean = false,
    ): GisDataset {
        val reader = StringReader(kmlText)
        return reader.use { parseFromReader(it, datasetId, datasetName, sourcePathOrUri, isKmz) }
    }

    private fun parseFromReader(
        reader: Reader,
        datasetId: String,
        datasetName: String,
        sourcePathOrUri: String?,
        isKmz: Boolean,
    ): GisDataset {
        val features = ArrayList<GisFeature>()
        var vertexCount = 0
        // A4: a <NetworkLink>-only file has no Placemarks, so without this it
        // parsed as a successful 0-feature dataset. Record the sighting and
        // fail at the end of the parse when nothing else was produced. The
        // href is deliberately not resolved (out of scope); the error says so.
        var sawNetworkLink = false
        // A5: truncation accounting. skippedVertices / skippedPlacemarks count
        // only what this parser observed being dropped (a geometry that would
        // exceed the remaining budget, a geometry truncated inside its own
        // coordinate list, an oversized placemark). When the cap stops the
        // stream mid-file the unread tail is never counted; `truncated` is
        // set from !endOfInput in that case, so the counts are lower bounds.
        var skippedVertices = 0
        var skippedPlacemarks = 0
        val buffer = StringBuilder()
        val chunk = CharArray(READ_CHUNK_SIZE)
        var endOfInput = false
        var skipTail = ""
        var skipContext: SkipContext? = null
        // P30/A10: Points carrying several coordinates keep only the first; the
        // rest are counted here instead of vanishing silently.
        val pointDrops = DropCounter()
        // P30/A14: overlay/time elements the vector parser cannot carry. Counted
        // per chunk (with a carry tail so a tag straddling a chunk boundary is
        // still seen once) and reported as import notices on the dataset.
        val unsupportedCounts = LinkedHashMap<String, Int>()
        var unsupportedScanTail = ""
        while (!endOfInput && vertexCount < MAX_VERTICES) {
            val read = reader.read(chunk)
            if (read == -1) {
                endOfInput = true
            } else if (read > 0) {
                val chunkText = String(chunk, 0, read)
                unsupportedScanTail = countUnsupportedElements(chunkText, unsupportedScanTail, unsupportedCounts)
                val context = skipContext
                if (context != null) {
                    val scanText = skipTail + chunkText
                    val scan = scanForPlacemarkClose(scanText, context, 0)
                    val closingEnd = scan.first
                    if (closingEnd != -1) {
                        skipContext = null
                        skipTail = ""
                        buffer.setLength(0)
                        buffer.append(scanText.substring(closingEnd))
                    } else {
                        skipTail = scanText.substring(scan.second)
                        buffer.setLength(0)
                        continue
                    }
                } else {
                    buffer.append(chunkText)
                }
            }
            // Scan before the placemark extraction / discard below: a
            // NetworkLink element before the first Placemark would otherwise
            // be dropped from the buffer unseen. findOpeningTag skips
            // comments/CDATA and strips namespace prefixes, so this matches
            // exactly the tags the parser itself would recognise; a tag split
            // across read chunks is kept whole by discardBeforePlacemarkStart
            // and found on the next pass.
            if (!sawNetworkLink && findOpeningTag(buffer.toString(), "NetworkLink", 0) != null) {
                sawNetworkLink = true
            }
            while (vertexCount < MAX_VERTICES) {
                val extraction = extractNextPlacemarkBlock(buffer, endOfInput)
                if (extraction.oversized) {
                    skippedPlacemarks += 1
                    skipContext = extraction.skipContext
                    skipTail = extraction.skipTail
                    buffer.setLength(0)
                    break
                }
                val block = extraction.block ?: break
                if (block.length > MAX_PLACEMARK_CHARS) {
                    skippedPlacemarks += 1
                    continue
                }
                val placemark = parsePlacemarkBlock(block, features.size, MAX_VERTICES - vertexCount, pointDrops)
                val featuresBeforePlacemark = features.size
                var placemarkSkippedVertices = placemark.skippedVertices
                for (parsed in placemark.geometries) {
                    val geometryVertices = parsed.geometry.allCoordinates().size
                    if (geometryVertices == 0) continue
                    if (vertexCount + geometryVertices > MAX_VERTICES) {
                        placemarkSkippedVertices += geometryVertices
                        continue
                    }
                    val properties =
                        if (parsed.elevationM != null && !placemark.properties.containsKey(ELEVATION_PROPERTY)) {
                            placemark.properties + (ELEVATION_PROPERTY to RenderProperty.Number(parsed.elevationM))
                        } else {
                            placemark.properties
                        }
                    features.add(
                        GisFeature(
                            id = "kml-feature-${features.size}",
                            geometry = parsed.geometry,
                            properties = properties,
                        ),
                    )
                    vertexCount += geometryVertices
                }
                if (features.size == featuresBeforePlacemark && placemarkSkippedVertices > 0) {
                    skippedPlacemarks += 1
                }
                skippedVertices += placemarkSkippedVertices
            }
            if (!endOfInput) {
                discardBeforePlacemarkStart(buffer)
            }
        }
        if (features.isEmpty() && sawNetworkLink) {
            // A4: the file carried only a linked feed and no importable
            // geometry. Returning an empty dataset would look like success;
            // fail explicitly instead. A file that also has Placemarks still
            // imports those and ignores the link (same as other unsupported
            // constructs, e.g. styles), so only the empty case throws.
            throw IllegalStateException(
                "KML contains a <NetworkLink> (linked feed), which is not supported: " +
                    "NetworkLink feeds are not resolved. Import the linked KML file directly instead.",
            )
        }
        // Truncated when anything was observed dropped, or when the loop
        // stopped early at the cap with input still unread.
        val truncated = skippedPlacemarks > 0 || skippedVertices > 0 || !endOfInput
        return GisDataset(
            id = datasetId,
            name = datasetName,
            format = if (isKmz) GisFormat.KMZ else GisFormat.KML,
            srid = GisSrid.WGS84,
            featureCount = features.size,
            features = features,
            sourcePathOrUri = sourcePathOrUri,
            truncated = truncated,
            skippedVertices = skippedVertices,
            skippedPlacemarks = skippedPlacemarks,
            droppedPointCoordinates = pointDrops.dropped,
            notices = buildUnsupportedNotices(unsupportedCounts),
        )
    }

    /** Counts dropped multi-coordinate Point values across one parse. */
    private class DropCounter(var dropped: Int = 0)

    private val UNSUPPORTED_ELEMENT_REGEX =
        Regex("""<(?:[A-Za-z][A-Za-z0-9_.-]*:)?(GroundOverlay|PhotoOverlay|TimeSpan|TimeStamp)[\s/>]""")

    private const val UNSUPPORTED_SCAN_TAIL_CHARS = 48

    /**
     * Counts opening tags the vector parser cannot carry ([UNSUPPORTED_ELEMENT_REGEX])
     * in this chunk. [tail] is the end of the previous chunk, kept so a tag
     * straddling the boundary is seen; only matches ending inside this chunk are
     * counted, so a tag wholly inside the tail (counted last chunk) is not
     * double-counted. Returns the new tail for the next chunk.
     */
    private fun countUnsupportedElements(
        chunkText: String,
        tail: String,
        counts: MutableMap<String, Int>,
    ): String {
        val scanText = tail + chunkText
        for (match in UNSUPPORTED_ELEMENT_REGEX.findAll(scanText)) {
            if (match.range.last < tail.length) continue
            val name = match.groupValues[1]
            counts[name] = (counts[name] ?: 0) + 1
        }
        return if (scanText.length <= UNSUPPORTED_SCAN_TAIL_CHARS) {
            scanText
        } else {
            scanText.substring(scanText.length - UNSUPPORTED_SCAN_TAIL_CHARS)
        }
    }

    private fun buildUnsupportedNotices(counts: Map<String, Int>): List<String> {
        val notices = ArrayList<String>()
        val groundOverlays = counts["GroundOverlay"] ?: 0
        if (groundOverlays > 0) {
            notices.add(
                "GroundOverlay not supported as vector overlay " +
                    "($groundOverlays skipped; raster image + LatLonBox dropped)",
            )
        }
        val photoOverlays = counts["PhotoOverlay"] ?: 0
        if (photoOverlays > 0) {
            notices.add(
                "PhotoOverlay not supported as vector overlay ($photoOverlays skipped)",
            )
        }
        val timeSpans = counts["TimeSpan"] ?: 0
        if (timeSpans > 0) {
            notices.add("TimeSpan metadata not supported ($timeSpans dropped)")
        }
        val timeStamps = counts["TimeStamp"] ?: 0
        if (timeStamps > 0) {
            notices.add("TimeStamp metadata not supported ($timeStamps dropped)")
        }
        return notices
    }

    private class BlockExtraction(
        val block: String?,
        val oversized: Boolean,
        val skipContext: SkipContext?,
        val skipTail: String = "",
    )

    private class SkipContext(
        var inCdata: Boolean = false,
        var inComment: Boolean = false,
        var inProcessingInstruction: Boolean = false,
    )

    private fun extractNextPlacemarkBlock(buffer: StringBuilder, endOfInput: Boolean): BlockExtraction {
        val text = buffer.toString()
        val start = findOpeningTag(text, "Placemark", 0)
            ?: return BlockExtraction(null, false, null)
        val closing = findClosingTag(text, "Placemark", start.contentStart)
        if (closing == null) {
            if (text.length - start.start > MAX_PLACEMARK_CHARS) {
                val context = SkipContext()
                val scan = scanForPlacemarkClose(text, context, start.start)
                return BlockExtraction(null, true, context, text.substring(scan.second))
            }
            if (endOfInput) {
                buffer.setLength(0)
            }
            return BlockExtraction(null, false, null)
        }
        val block = text.substring(start.start, closing.end)
        buffer.delete(0, closing.end)
        return BlockExtraction(block, false, null)
    }

    private fun scanForPlacemarkClose(
        text: String,
        context: SkipContext,
        fromIndex: Int,
    ): Pair<Int, Int> {
        var index = fromIndex
        while (index < text.length) {
            if (context.inCdata) {
                val cdataEnd = text.indexOf("]]>", index)
                if (cdataEnd == -1) {
                    return Pair(-1, maxOf(fromIndex, text.length - 2))
                }
                index = cdataEnd + 3
                context.inCdata = false
                continue
            }
            if (context.inComment) {
                val commentEnd = text.indexOf("-->", index)
                if (commentEnd == -1) {
                    return Pair(-1, maxOf(fromIndex, text.length - 2))
                }
                index = commentEnd + 3
                context.inComment = false
                continue
            }
            if (context.inProcessingInstruction) {
                val piEnd = text.indexOf("?>", index)
                if (piEnd == -1) {
                    return Pair(-1, maxOf(fromIndex, text.length - 1))
                }
                index = piEnd + 2
                context.inProcessingInstruction = false
                continue
            }
            val lt = text.indexOf('<', index)
            if (lt == -1) {
                return Pair(-1, text.length)
            }
            if (text.startsWith("<![CDATA[", lt)) {
                context.inCdata = true
                index = lt + 9
                continue
            }
            if (text.startsWith("<!--", lt)) {
                context.inComment = true
                index = lt + 4
                continue
            }
            if (text.startsWith("<?", lt)) {
                context.inProcessingInstruction = true
                index = lt + 2
                continue
            }
            if (text.startsWith("<!", lt)) {
                val gt = indexOfTagEnd(text, lt + 2)
                if (gt == -1) {
                    return Pair(-1, lt)
                }
                index = gt + 1
                continue
            }
            val parsed = parseTagName(text, lt) ?: return Pair(-1, lt)
            val isClosing = lt + 1 < text.length && text[lt + 1] == '/'
            if (isClosing && parsed.first == "Placemark") {
                return Pair(parsed.second, parsed.second)
            }
            index = parsed.second
        }
        return Pair(-1, text.length)
    }

    private fun discardBeforePlacemarkStart(buffer: StringBuilder) {
        val text = buffer.toString()
        val start = findOpeningTag(text, "Placemark", 0)
        if (start != null) {
            if (start.start > 0) {
                buffer.delete(0, start.start)
            }
            return
        }
        val lastLt = text.lastIndexOf('<')
        if (lastLt == -1) {
            buffer.setLength(0)
            return
        }
        // A `>` inside a quoted attribute value does not end the tag (A16),
        // so a raw indexOf('>') must not decide whether the tag is complete.
        if (indexOfTagEnd(text, lastLt + 1) == -1) {
            // Unterminated partial tag. A9: it may be far longer than one
            // read chunk — an id alone can exceed 16 KB — so the retention
            // bound is the placemark cap, not the chunk size. A tag longer
            // than that cannot belong to a placemark within the cap anyway.
            if (text.length - lastLt <= MAX_PLACEMARK_CHARS) {
                if (lastLt > 0) {
                    buffer.delete(0, lastLt)
                }
            } else {
                buffer.setLength(0)
            }
            return
        }
        buffer.setLength(0)
    }

    private class ElementRange(
        val start: Int,
        val contentStart: Int,
        val closingStart: Int,
        val end: Int,
        val selfClosing: Boolean,
    )

    private class TagOccurrence(
        val start: Int,
        val end: Int,
        val localName: String,
        val isClosing: Boolean,
        val selfClosing: Boolean,
    )

    private fun nextTag(text: String, fromIndex: Int): TagOccurrence? {
        var index = fromIndex
        while (index < text.length) {
            val lt = text.indexOf('<', index)
            if (lt == -1) return null
            if (text.startsWith("<!--", lt)) {
                val commentEnd = text.indexOf("-->", lt + 4)
                index = if (commentEnd == -1) text.length else commentEnd + 3
                continue
            }
            if (text.startsWith("<![CDATA[", lt)) {
                val cdataEnd = text.indexOf("]]>", lt + 9)
                index = if (cdataEnd == -1) text.length else cdataEnd + 3
                continue
            }
            if (text.startsWith("<?", lt)) {
                val piEnd = text.indexOf("?>", lt + 2)
                index = if (piEnd == -1) text.length else piEnd + 2
                continue
            }
            if (text.startsWith("<!", lt)) {
                val gt = indexOfTagEnd(text, lt + 2)
                index = if (gt == -1) text.length else gt + 1
                continue
            }
            val parsed = parseTagName(text, lt) ?: return null
            val isClosing = lt + 1 < text.length && text[lt + 1] == '/'
            return TagOccurrence(lt, parsed.second, parsed.first, isClosing, parsed.third)
        }
        return null
    }

    private fun findOpeningTag(
        text: String,
        localName: String,
        fromIndex: Int,
    ): ElementRange? {
        var index = fromIndex
        while (true) {
            val tag = nextTag(text, index) ?: return null
            if (!tag.isClosing && tag.localName == localName) {
                return ElementRange(tag.start, tag.end, -1, tag.end, tag.selfClosing)
            }
            index = tag.end
        }
    }

    private fun findClosingTag(
        text: String,
        localName: String,
        fromIndex: Int,
    ): ElementRange? {
        var index = fromIndex
        while (true) {
            val tag = nextTag(text, index) ?: return null
            if (tag.isClosing && tag.localName == localName) {
                return ElementRange(tag.start, -1, tag.start, tag.end, false)
            }
            index = tag.end
        }
    }

    private fun parseTagName(text: String, ltIndex: Int): Triple<String, Int, Boolean>? {
        var index = ltIndex + 1
        if (index < text.length && text[index] == '/') index += 1
        val nameStart = index
        while (index < text.length) {
            val ch = text[index]
            if (ch.isLetterOrDigit() || ch == '_' || ch == '.' || ch == '-' || ch == ':') {
                index += 1
            } else {
                break
            }
        }
        val gt = indexOfTagEnd(text, index)
        if (gt == -1) return null
        val selfClosing = gt > index && text[gt - 1] == '/'
        if (index == nameStart) {
            return Triple("", gt + 1, selfClosing)
        }
        val qualifiedName = text.substring(nameStart, index)
        val localName = qualifiedName.substringAfter(':')
        return Triple(localName, gt + 1, selfClosing)
    }

    /**
     * Index of the `>` that ends the tag whose name (or `<`) ends at
     * [fromIndex], skipping `>`s inside single- or double-quoted attribute
     * values (A16). A `>` inside quotes is data, not a terminator:
     * `<Placemark id="a>b">` ends at the second `>`, not the first.
     * Returns -1 when the tag has no terminator yet (split across read
     * chunks, or truncated input).
     */
    private fun indexOfTagEnd(text: String, fromIndex: Int): Int {
        var index = fromIndex
        var quote = '\u0000'
        while (index < text.length) {
            val ch = text[index]
            if (quote != '\u0000') {
                if (ch == quote) quote = '\u0000'
            } else if (ch == '"' || ch == '\'') {
                quote = ch
            } else if (ch == '>') {
                return index
            }
            index += 1
        }
        return -1
    }

    private fun extractElement(
        text: String,
        localName: String,
        fromIndex: Int,
    ): ElementRange? {
        val opening = findOpeningTag(text, localName, fromIndex) ?: return null
        if (opening.selfClosing) {
            return ElementRange(opening.start, opening.contentStart, opening.contentStart, opening.end, true)
        }
        var depth = 1
        var searchFrom = opening.contentStart
        while (depth > 0) {
            val tag = nextTag(text, searchFrom) ?: return null
            if (tag.localName == localName) {
                if (tag.isClosing) {
                    depth -= 1
                    if (depth == 0) {
                        return ElementRange(opening.start, opening.contentStart, tag.start, tag.end, false)
                    }
                } else if (!tag.selfClosing) {
                    depth += 1
                }
            }
            searchFrom = tag.end
        }
        return null
    }

    private fun elementText(text: String, localName: String, fromIndex: Int = 0): String? {
        val element = extractElement(text, localName, fromIndex) ?: return null
        if (element.selfClosing) return ""
        val raw = text.substring(element.contentStart, element.closingStart)
        return decodeTextContent(raw).trim()
    }

    private fun decodeTextContent(raw: String): String {
        if (!raw.contains('<') && !raw.contains('&')) return raw
        val out = StringBuilder()
        var index = 0
        while (index < raw.length) {
            val cdataStart = raw.indexOf("<![CDATA[", index)
            if (cdataStart == -1) {
                out.append(decodeXmlEntities(raw.substring(index)))
                break
            }
            out.append(decodeXmlEntities(raw.substring(index, cdataStart)))
            val cdataEnd = raw.indexOf("]]>", cdataStart + 9)
            if (cdataEnd == -1) {
                out.append(raw.substring(cdataStart + 9))
                break
            }
            out.append(raw.substring(cdataStart + 9, cdataEnd))
            index = cdataEnd + 3
        }
        return out.toString()
    }

    private fun decodeXmlEntities(raw: String): String {
        if (!raw.contains('&')) return raw
        val out = StringBuilder()
        var index = 0
        while (index < raw.length) {
            val amp = raw.indexOf('&', index)
            if (amp == -1) {
                out.append(raw, index, raw.length)
                break
            }
            out.append(raw, index, amp)
            val semi = raw.indexOf(';', amp)
            if (semi == -1 || semi - amp > 10) {
                out.append('&')
                index = amp + 1
                continue
            }
            val entity = raw.substring(amp + 1, semi)
            val named = when (entity) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> null
            }
            if (named != null) {
                out.append(named)
                index = semi + 1
                continue
            }
            val codePoint = when {
                entity.startsWith("#x") || entity.startsWith("#X") -> entity.substring(2).toIntOrNull(16)
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()
                else -> null
            }
            if (codePoint != null && codePoint in 0..0x10FFFF) {
                out.append(String(Character.toChars(codePoint)))
                index = semi + 1
            } else {
                out.append(raw, amp, semi + 1)
                index = semi + 1
            }
        }
        return out.toString()
    }

    private class ParsedPlacemark(
        val properties: Map<String, RenderProperty>,
        val geometries: List<ParsedGeometry>,
        // Vertices observed dropped inside this placemark because the
        // remaining vertex budget could not hold the geometry whole (A5).
        val skippedVertices: Int = 0,
    )

    // Geometries kept from a placemark plus the vertices observed dropped
    // inside it because the remaining budget could not hold them (A5).
    private class ParsedGeometries(
        val geometries: List<ParsedGeometry>,
        val skippedVertices: Int = 0,
    )

    private fun parsePlacemarkBlock(block: String, baseFeatureCount: Int, vertexBudget: Int, pointDrops: DropCounter): ParsedPlacemark {
        val name = elementText(block, "name") ?: "Feature ${baseFeatureCount + 1}"
        val description = elementText(block, "description")
        val properties = HashMap<String, RenderProperty>()
        properties["name"] = RenderProperty.Text(name)
        if (description != null) {
            properties["description"] = RenderProperty.Text(description)
        }
        var searchFrom = 0
        // <SchemaData><SimpleData name="…">value</SimpleData></SchemaData> is the
        // form machine-generated KML (ogr2ogr, Google Earth exports with <Schema>)
        // uses for attributes. Extract it alongside <Data> below. Runs first so a
        // <Data> entry with the same name keeps the pre-existing behaviour.
        while (true) {
            val simpleDataElement = extractElement(block, "SimpleData", searchFrom) ?: break
            val attrName = attributeValue(block, simpleDataElement.start, "name")
            val value = if (simpleDataElement.selfClosing) {
                null
            } else {
                decodeTextContent(
                    block.substring(simpleDataElement.contentStart, simpleDataElement.closingStart),
                ).trim()
            }
            if (attrName != null && !value.isNullOrEmpty()) {
                properties[attrName] = RenderProperty.Text(value)
            }
            searchFrom = simpleDataElement.end
            if (searchFrom >= block.length) break
        }
        searchFrom = 0
        while (true) {
            val dataElement = extractElement(block, "Data", searchFrom) ?: break
            val attrName = attributeValue(block, dataElement.start, "name")
            val dataText = block.substring(dataElement.start, dataElement.end)
            val value = elementText(dataText, "value")
            if (attrName != null && value != null) {
                properties[attrName] = RenderProperty.Text(value)
            }
            searchFrom = dataElement.end
            if (searchFrom >= block.length) break
        }
        val parsedGeometries = parseGeometries(block, vertexBudget, 0, pointDrops)
        return ParsedPlacemark(properties, parsedGeometries.geometries, parsedGeometries.skippedVertices)
    }

    private fun attributeValue(text: String, elementStart: Int, attributeName: String): String? {
        val gt = indexOfTagEnd(text, elementStart)
        if (gt == -1) return null
        val openingTag = text.substring(elementStart, gt)
        var searchFrom = 0
        while (true) {
            val attrIndex = openingTag.indexOf(attributeName, searchFrom)
            if (attrIndex == -1) return null
            if (attrIndex > 0) {
                val before = openingTag[attrIndex - 1]
                if (before.isLetterOrDigit() || before == '_' || before == '-' || before == '.' || before == ':') {
                    searchFrom = attrIndex + attributeName.length
                    continue
                }
            }
            val afterName = attrIndex + attributeName.length
            if (afterName < openingTag.length && (openingTag[afterName].isLetterOrDigit() || openingTag[afterName] == '_' || openingTag[afterName] == '-')) {
                searchFrom = afterName
                continue
            }
            var index = afterName
            while (index < openingTag.length && openingTag[index].isWhitespace()) index += 1
            if (index >= openingTag.length || openingTag[index] != '=') {
                searchFrom = afterName
                continue
            }
            index += 1
            while (index < openingTag.length && openingTag[index].isWhitespace()) index += 1
            if (index >= openingTag.length) return null
            val quote = openingTag[index]
            if (quote != '"' && quote != '\'') return null
            val valueEnd = openingTag.indexOf(quote, index + 1)
            if (valueEnd == -1) return null
            return decodeXmlEntities(openingTag.substring(index + 1, valueEnd))
        }
    }

    /**
     * A parsed geometry plus the elevation of its representative coordinate, if
     * any. Only a [RenderGeometry.Point] carries one: a LineString or Polygon
     * has one altitude per vertex, which no single property can represent, so
     * those keep `elevationM` null and the per-vertex altitudes are dropped
     * with the geometry as before. A single-position LineString degrades to a
     * Point and keeps that position's altitude.
     */
    private class ParsedGeometry(
        val geometry: RenderGeometry,
        val elevationM: Double?,
    )

    private fun parseGeometries(block: String, budget: Int, depth: Int, pointDrops: DropCounter): ParsedGeometries {
        if (depth > MAX_GEOMETRY_NESTING || budget <= 0) return ParsedGeometries(emptyList())
        val geometries = ArrayList<ParsedGeometry>()
        var used = 0
        var skippedVertices = 0
        var index = 0
        while (index < block.length && used < budget) {
            val next = findNextGeometry(block, index) ?: break
            val element = extractElement(block, next.third, next.first)
            if (element == null) {
                // A17: a malformed geometry element drops only itself, not
                // the placemark's remaining geometries. Advance past its
                // opening tag so the next geometry is still found.
                index = next.second
                if (index <= next.first) break
                continue
            }
            when (next.third) {
                "MultiGeometry" -> {
                    val innerText = if (element.selfClosing) "" else block.substring(element.contentStart, element.closingStart)
                    val inner = parseGeometries(innerText, budget - used, depth + 1, pointDrops)
                    if (inner.geometries.size > 1 && inner.geometries.all { it.geometry is RenderGeometry.Polygon }) {
                        geometries.add(
                            ParsedGeometry(
                                RenderGeometry.MultiPolygon(
                                    inner.geometries.map { (it.geometry as RenderGeometry.Polygon).coordinates },
                                ),
                                null,
                            ),
                        )
                    } else {
                        geometries.addAll(inner.geometries)
                    }
                    used += inner.geometries.sumOf { it.geometry.allCoordinates().size }
                    skippedVertices += inner.skippedVertices
                }
                "Polygon" -> {
                    val parsed = parsePolygon(block.substring(element.start, element.end), budget - used)
                    if (parsed.polygon != null) {
                        geometries.add(ParsedGeometry(parsed.polygon, null))
                        used += parsed.polygon.allCoordinates().size
                    }
                    // A17+P15: a surviving polygon can still carry dropped
                    // inner-ring vertices (skippedVertices on success).
                    skippedVertices += parsed.skippedVertices
                }
                "LineString" -> {
                    val result = extractCoordinates(block.substring(element.start, element.end), budget - used)
                    if (!result.truncated) {
                        if (result.points.size >= 2) {
                            geometries.add(ParsedGeometry(RenderGeometry.LineString(result.points), null))
                            used += result.points.size
                        } else if (result.points.size == 1) {
                            geometries.add(
                                ParsedGeometry(
                                    RenderGeometry.Point(result.points.first()),
                                    result.altitudes.firstOrNull(),
                                ),
                            )
                            used += 1
                        }
                    } else {
                        skippedVertices += result.points.size + result.droppedVertices
                    }
                }
                "Point" -> {
                    val result = extractCoordinates(block.substring(element.start, element.end), budget - used)
                    if (!result.truncated && result.points.isNotEmpty()) {
                        // Keep-first-only, by design (see RenderGeometry.kt:38 for
                        // the deliberate 1-point LineString twin) — but the
                        // dropped coordinates are counted on the dataset (A10)
                        // instead of vanishing silently.
                        if (result.points.size > 1) {
                            pointDrops.dropped += result.points.size - 1
                        }
                        geometries.add(
                            ParsedGeometry(
                                RenderGeometry.Point(result.points.first()),
                                result.altitudes.firstOrNull(),
                            ),
                        )
                        used += 1
                    } else if (result.truncated) {
                        skippedVertices += result.points.size + result.droppedVertices
                    }
                }
            }
            index = element.end
            if (index <= next.first) break
        }
        return ParsedGeometries(geometries, skippedVertices)
    }

    /**
     * The next geometry opening tag at or after [fromIndex].
     *
     * @return (tag start, tag end, local name), or null when there is none.
     * The tag end is returned so a malformed element can be skipped past
     * its opening tag (A17) instead of aborting the placemark.
     */
    private fun findNextGeometry(block: String, fromIndex: Int): Triple<Int, Int, String>? {
        var index = fromIndex
        while (true) {
            val tag = nextTag(block, index) ?: return null
            if (!tag.isClosing && (tag.localName == "Point" || tag.localName == "LineString" || tag.localName == "Polygon" || tag.localName == "MultiGeometry")) {
                return Triple(tag.start, tag.end, tag.localName)
            }
            index = tag.end
        }
    }

    // A polygon dropped whole when its exterior ring is truncated or
    // degenerate (A5/A8), with the vertices it observed counted as skipped.
    // On failure skippedVertices counts every vertex the polygon observed.
    // On success it counts vertices dropped from degenerate or truncated
    // inner rings (A17 leniency + P15 signal); 0 when every ring survived.
    private class ParsedPolygon(
        val polygon: RenderGeometry.Polygon?,
        val skippedVertices: Int = 0,
    )

    private fun parsePolygon(elementText: String, budget: Int): ParsedPolygon {
        if (budget <= 0) return ParsedPolygon(null)
        val outerElement = extractElement(elementText, "outerBoundaryIs", 0)
        if (outerElement != null) {
            val outerResult = extractCoordinates(elementText.substring(outerElement.start, outerElement.end), budget)
            if (outerResult.truncated || outerResult.points.isEmpty()) {
                return ParsedPolygon(null, outerResult.points.size + outerResult.droppedVertices)
            }
            // A8: an exterior ring that encloses no area is not a polygon.
            val outerRing = PolygonRingRules.normalizeRing(outerResult.points, exterior = true)
                ?: return ParsedPolygon(null, outerResult.points.size + outerResult.droppedVertices)
            val rings = ArrayList<List<LngLat>>()
            rings.add(outerRing)
            var used = outerResult.points.size
            // Vertices observed in inner rings that were dropped (truncated
            // or degenerate, A17); reported on the success return so P15's
            // truncation signal still fires for a surviving polygon.
            var skipped = 0
            var searchFrom = outerElement.end
            while (true) {
                val innerElement = extractElement(elementText, "innerBoundaryIs", searchFrom) ?: break
                val innerResult = extractCoordinates(elementText.substring(innerElement.start, innerElement.end), budget - used)
                if (!innerResult.truncated) {
                    // A17: a truncated or degenerate inner ring drops only
                    // that ring, not the valid outer ring around it.
                    // Dropped vertices are counted in `skipped` so P15's
                    // truncation signal still fires (see the success return).
                    val innerRing = PolygonRingRules.normalizeRing(innerResult.points, exterior = false)
                    if (innerRing != null) {
                        rings.add(innerRing)
                        used += innerResult.points.size
                    } else {
                        skipped += innerResult.points.size
                    }
                } else {
                    skipped += innerResult.points.size + innerResult.droppedVertices
                }
                searchFrom = innerElement.end
                if (searchFrom >= elementText.length) break
            }
            return ParsedPolygon(RenderGeometry.Polygon(rings), skipped)
        }
        val result = extractCoordinates(elementText, budget)
        if (result.truncated || result.points.isEmpty()) {
            return ParsedPolygon(null, result.points.size + result.droppedVertices)
        }
        val ring = PolygonRingRules.normalizeRing(result.points, exterior = true)
            ?: return ParsedPolygon(null, result.points.size + result.droppedVertices)
        return ParsedPolygon(RenderGeometry.Polygon(listOf(ring)))
    }

    private class CoordinatesResult(
        val points: List<LngLat>,
        /** Altitude per point, in the same order; null where no third value was present or it did not parse. */
        val altitudes: List<Double?>,
        val truncated: Boolean,
        // Valid coordinates observed past maxPoints (A5: the dropped count).
        val droppedVertices: Int = 0,
    )

    private fun extractCoordinates(text: String, maxPoints: Int): CoordinatesResult {
        val raw = elementText(text, "coordinates") ?: return CoordinatesResult(emptyList(), emptyList(), false)
        if (raw.isEmpty() || maxPoints <= 0) return CoordinatesResult(emptyList(), emptyList(), false)
        // A18: a space after a comma is legal leniency, not a tuple break —
        // collapse whitespace around commas first, so "-105.2500, 40.1250,
        // 1850" is one tuple instead of three fragments that each fail to
        // parse. Well-formed input (no spaces around commas) is unchanged.
        val normalized = commaWhitespace.replace(raw, ",")
        val tokens = normalized.split("\\s+".toRegex())
        val points = ArrayList<LngLat>(minOf(tokens.size, maxPoints))
        val altitudes = ArrayList<Double?>(minOf(tokens.size, maxPoints))
        var truncated = false
        var droppedVertices = 0
        for (token in tokens) {
            val parts = token.split(",")
            if (parts.size >= 2) {
                val lon = parts[0].trim().toDoubleOrNull()
                val lat = parts[1].trim().toDoubleOrNull()
                if (lon != null && lat != null && lon.isFinite() && lat.isFinite()) {
                    if (lon in -180.0..180.0 && lat in -90.0..90.0) {
                        if (points.size < maxPoints) {
                            points.add(LngLat(lon, lat))
                            val altitude = if (parts.size >= 3) {
                                parts[2].trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                            } else {
                                null
                            }
                            altitudes.add(altitude)
                        } else {
                            truncated = true
                            droppedVertices += 1
                        }
                    }
                }
            }
        }
        return CoordinatesResult(points, altitudes, truncated, droppedVertices)
    }
}
