package cl.coders.faketraveler.engine.geo

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.InputStream

/**
 * Strict on coordinates, lenient on metadata. Prefers tracks, then routes, then waypoints.
 * Several segments or tracks in one file join into one route, with a straight line across the gap.
 */
object GpxParser {
    /** Untrusted input: bounds memory and the database on a hostile or absurd file. */
    const val MAX_POINTS = 50_000

    enum class Reason { MALFORMED, BAD_COORDINATE, TOO_FEW_POINTS, TOO_MANY_POINTS }

    sealed interface Result {
        data class Success(val points: List<TrackPoint>) : Result

        /** [line] is null when the problem is the file as a whole. */
        data class Error(val reason: Reason, val line: Int? = null) : Result
    }

    fun parse(input: InputStream): Result = try {
        // Not namespace-aware: real files use prefixes they never declare, and Android's parser
        // answers that with a bare RuntimeException.
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(input, null)
        read(parser)
    } catch (e: XmlPullParserException) {
        Result.Error(Reason.MALFORMED, e.lineNumber.takeIf { it > 0 })
    } catch (_: IOException) {
        Result.Error(Reason.MALFORMED)
    }

    private fun read(parser: XmlPullParser): Result {
        val byTag = linkedMapOf<String, MutableList<TrackPoint>>(
            "trkpt" to mutableListOf(),
            "rtept" to mutableListOf(),
            "wpt" to mutableListOf(),
        )
        var current: MutableList<TrackPoint>? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            val tag = parser.name.substringAfterLast(':')
            val points = byTag[tag]
            if (points != null) {
                val point = GeoPoint.orNull(parser.coordinate("lat"), parser.coordinate("lon"))
                    ?: return Result.Error(Reason.BAD_COORDINATE, parser.lineNumber)
                if (points.size == MAX_POINTS) return Result.Error(Reason.TOO_MANY_POINTS)
                points += TrackPoint(point)
                current = points
            } else if (tag == "ele" && current != null) {
                val ele = parser.nextText().trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                current[current.lastIndex] = current.last().copy(ele = ele)
            }
        }
        // The parser ends a cut-off download quietly; half a route must not import as a whole one.
        if (parser.depth > 0) return Result.Error(Reason.MALFORMED, parser.lineNumber)
        val points = byTag.values.firstOrNull { it.isNotEmpty() }.orEmpty()
        return if (points.size < 2) Result.Error(Reason.TOO_FEW_POINTS) else Result.Success(points)
    }

    private fun XmlPullParser.coordinate(name: String): Double? =
        getAttributeValue(null, name)?.trim()?.toDoubleOrNull()
}
