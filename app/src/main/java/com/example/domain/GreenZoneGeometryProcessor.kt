package com.example.domain

import com.example.data.model.GreenZonePolygon
import com.example.data.model.GreenZoneType
import com.example.data.model.GreenZoneUrbanFactors
import com.example.data.model.LatLonPoint
import com.squareup.moshi.JsonClass
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class RawOsmGreenCandidate(
    val osmId: String,
    val name: String?,
    val type: GreenZoneType,
    val polygons: List<GreenZonePolygon>,
    val osmTagsSummary: String
)

data class RawOsmRoad(
    val osmId: String,
    val highway: String,
    val name: String?,
    val points: List<LatLonPoint>
) {
    val isMajorSplittingRoad: Boolean
        get() = highway in MAJOR_ROADS

    val isVehicularRoad: Boolean
        get() = highway in VEHICULAR_ROADS

    val halfWidthMeters: Double
        get() = when (highway) {
            "motorway", "motorway_link", "trunk", "trunk_link" -> 14.0
            "primary", "primary_link" -> 10.5
            "secondary", "secondary_link" -> 8.5
            "tertiary", "tertiary_link" -> 6.5
            else -> 5.0
        }

    companion object {
        private val MAJOR_ROADS = setOf(
            "motorway", "motorway_link",
            "trunk", "trunk_link",
            "primary", "primary_link",
            "secondary", "secondary_link",
            "tertiary", "tertiary_link",
            "residential", "unclassified"
        )
        private val VEHICULAR_ROADS = MAJOR_ROADS + setOf("living_street", "service")
    }
}

data class OsmUrbanEnvironmentData(
    val greenCandidates: List<RawOsmGreenCandidate>,
    val roads: List<RawOsmRoad>,
    val footways: List<List<LatLonPoint>>,
    val waterPolygons: List<GreenZonePolygon>,
    val waterLines: List<List<LatLonPoint>>,
    val industrialPolygons: List<GreenZonePolygon>,
    val urbanLandusePolygons: List<GreenZonePolygon>,
    val urbanBuildingPoints: List<LatLonPoint>
)

@JsonClass(generateAdapter = true)
data class ProcessedUrbanGreenZone(
    val id: String,
    val name: String,
    val type: GreenZoneType,
    val polygons: List<GreenZonePolygon>,
    val center: LatLonPoint,
    val osmTagsSummary: String,
    val isInsideUrbanEnvironment: Boolean,
    val isExcludedIndustrial: Boolean,
    val urbanFactors: GreenZoneUrbanFactors
)

internal data class MeterPoint(val x: Double, val y: Double)

object GreenZoneGeometryProcessor {

    private const val METERS_PER_DEG_LAT = 111_320.0
    private const val MIN_VALID_POLYGON_AREA_SQ_M = 400.0 // 0.04 ha minimum meaningful territory
    private const val MAX_URBAN_SINGLE_FOREST_HA = 450.0  // Giant wild forests outside built-up cores excluded if unurbanized
    private const val SIMPLIFY_VERTEX_THRESHOLD = 24
    private const val SIMPLIFY_TOLERANCE_METERS = 2.5

    private data class BBox(
        val minLat: Double,
        val maxLat: Double,
        val minLon: Double,
        val maxLon: Double
    ) {
        fun intersects(other: BBox, padDeg: Double = 0.0): Boolean =
            !(other.maxLat + padDeg < minLat ||
                other.minLat - padDeg > maxLat ||
                other.maxLon + padDeg < minLon ||
                other.minLon - padDeg > maxLon)

        fun contains(lat: Double, lon: Double, padDeg: Double = 0.0): Boolean =
            lat >= minLat - padDeg &&
                lat <= maxLat + padDeg &&
                lon >= minLon - padDeg &&
                lon <= maxLon + padDeg

        fun minLowerBoundMetersTo(other: BBox): Double {
            val dLat = maxOf(0.0, maxOf(minLat - other.maxLat, other.minLat - maxLat))
            val dLon = maxOf(0.0, maxOf(minLon - other.maxLon, other.minLon - maxLon))
            val latScale = METERS_PER_DEG_LAT
            val midLat = ((minLat + maxLat + other.minLat + other.maxLat) * 0.25)
            val lonScale = METERS_PER_DEG_LAT * cos(Math.toRadians(midLat)).coerceAtLeast(0.15)
            return hypot(dLat * latScale, dLon * lonScale)
        }
    }

    private fun bboxOf(points: List<LatLonPoint>): BBox {
        if (points.isEmpty()) return BBox(0.0, 0.0, 0.0, 0.0)
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (p in points) {
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLon) minLon = p.longitude
            if (p.longitude > maxLon) maxLon = p.longitude
        }
        return BBox(minLat, maxLat, minLon, maxLon)
    }

    private fun bboxOfPolygons(polygons: List<GreenZonePolygon>): BBox {
        if (polygons.isEmpty()) return BBox(0.0, 0.0, 0.0, 0.0)
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (poly in polygons) {
            for (p in poly.outerRing) {
                if (p.latitude < minLat) minLat = p.latitude
                if (p.latitude > maxLat) maxLat = p.latitude
                if (p.longitude < minLon) minLon = p.longitude
                if (p.longitude > maxLon) maxLon = p.longitude
            }
        }
        return if (minLat.isFinite()) BBox(minLat, maxLat, minLon, maxLon) else BBox(0.0, 0.0, 0.0, 0.0)
    }

    internal fun simplifyRingMeters(
        ring: List<LatLonPoint>,
        toleranceMeters: Double = SIMPLIFY_TOLERANCE_METERS
    ): List<LatLonPoint> {
        if (ring.size <= SIMPLIFY_VERTEX_THRESHOLD) return ring
        val open = if (ring.first() == ring.last()) ring.dropLast(1) else ring
        if (open.size <= SIMPLIFY_VERTEX_THRESHOLD) return ring
        val refLat = open.first().latitude
        val refLon = open.first().longitude
        val meterPts = open.map { toMeters(it.latitude, it.longitude, refLat, refLon) }
        val keep = BooleanArray(meterPts.size)
        keep[0] = true
        keep[meterPts.lastIndex] = true
        douglasPeucker(meterPts, 0, meterPts.lastIndex, toleranceMeters, keep)
        val simplified = buildList {
            for (i in open.indices) {
                if (keep[i]) add(open[i])
            }
        }
        val closed = ensureClosedRing(simplified)
        return if (closed.size >= 4 && polygonAreaSquareMeters(closed) >= MIN_VALID_POLYGON_AREA_SQ_M) {
            closed
        } else {
            ring
        }
    }

    private fun douglasPeucker(
        pts: List<MeterPoint>,
        start: Int,
        end: Int,
        tolerance: Double,
        keep: BooleanArray
    ) {
        if (end <= start + 1) return
        val a = pts[start]
        val b = pts[end]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        var maxDist = 0.0
        var maxIdx = -1
        for (i in (start + 1) until end) {
            val p = pts[i]
            val dist = if (len < 1e-6) {
                hypot(p.x - a.x, p.y - a.y)
            } else {
                abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / len
            }
            if (dist > maxDist) {
                maxDist = dist
                maxIdx = i
            }
        }
        if (maxIdx >= 0 && maxDist > tolerance) {
            keep[maxIdx] = true
            douglasPeucker(pts, start, maxIdx, tolerance, keep)
            douglasPeucker(pts, maxIdx, end, tolerance, keep)
        }
    }

    internal fun toMeters(lat: Double, lon: Double, refLat: Double, refLon: Double): MeterPoint {
        val scaleLon = METERS_PER_DEG_LAT * cos(Math.toRadians(refLat)).coerceAtLeast(0.15)
        return MeterPoint((lon - refLon) * scaleLon, (lat - refLat) * METERS_PER_DEG_LAT)
    }

    internal fun toLatLon(pt: MeterPoint, refLat: Double, refLon: Double): LatLonPoint {
        val scaleLon = METERS_PER_DEG_LAT * cos(Math.toRadians(refLat)).coerceAtLeast(0.15)
        return LatLonPoint(
            latitude = refLat + pt.y / METERS_PER_DEG_LAT,
            longitude = refLon + pt.x / scaleLon
        )
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2.0 * r * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    }

    fun ensureClosedRing(points: List<LatLonPoint>): List<LatLonPoint> {
        if (points.size < 3) return emptyList()
        val deduped = ArrayList<LatLonPoint>(points.size)
        for (p in points) {
            val prev = deduped.lastOrNull()
            if (prev == null || haversineMeters(prev.latitude, prev.longitude, p.latitude, p.longitude) > 0.4) {
                deduped.add(p)
            }
        }
        if (deduped.size < 3) return emptyList()
        val first = deduped.first()
        val last = deduped.last()
        if (haversineMeters(first.latitude, first.longitude, last.latitude, last.longitude) > 0.4) {
            deduped.add(first)
        } else {
            deduped[deduped.lastIndex] = first
        }
        return if (deduped.size >= 4) deduped else emptyList()
    }

    /**
     * Stitches open OSM multipolygon member ways (sharing endpoints within 4m) into closed rings.
     */
    fun stitchWaySegments(segments: List<List<LatLonPoint>>): List<List<LatLonPoint>> {
        if (segments.isEmpty()) return emptyList()
        val remaining = segments.mapNotNull { seg -> if (seg.size >= 2) seg.toMutableList() else null }.toMutableList()
        val closedRings = mutableListOf<List<LatLonPoint>>()

        while (remaining.isNotEmpty()) {
            val current = remaining.removeAt(0)
            var progressed = true
            while (progressed) {
                progressed = false
                val start = current.first()
                val end = current.last()
                if (current.size >= 4 && haversineMeters(start.latitude, start.longitude, end.latitude, end.longitude) < 4.0) {
                    break
                }
                var matchIndex = -1
                var reverseMatch = false
                var appendToTail = true

                for (i in remaining.indices) {
                    val candidate = remaining[i]
                    val cFirst = candidate.first()
                    val cLast = candidate.last()
                    when {
                        haversineMeters(end.latitude, end.longitude, cFirst.latitude, cFirst.longitude) < 4.0 -> {
                            matchIndex = i; reverseMatch = false; appendToTail = true; break
                        }
                        haversineMeters(end.latitude, end.longitude, cLast.latitude, cLast.longitude) < 4.0 -> {
                            matchIndex = i; reverseMatch = true; appendToTail = true; break
                        }
                        haversineMeters(start.latitude, start.longitude, cLast.latitude, cLast.longitude) < 4.0 -> {
                            matchIndex = i; reverseMatch = false; appendToTail = false; break
                        }
                        haversineMeters(start.latitude, start.longitude, cFirst.latitude, cFirst.longitude) < 4.0 -> {
                            matchIndex = i; reverseMatch = true; appendToTail = false; break
                        }
                    }
                }
                if (matchIndex >= 0) {
                    val nextSeg = remaining.removeAt(matchIndex)
                    val ordered = if (reverseMatch) nextSeg.asReversed() else nextSeg
                    if (appendToTail) {
                        current.addAll(ordered.drop(1))
                    } else {
                        current.addAll(0, ordered.dropLast(1))
                    }
                    progressed = true
                }
            }
            val closed = ensureClosedRing(current)
            if (closed.isNotEmpty()) {
                closedRings.add(closed)
            }
        }
        return closedRings
    }

    fun polygonAreaSquareMeters(ring: List<LatLonPoint>): Double {
        if (ring.size < 4) return 0.0
        val refLat = ring.first().latitude
        val refLon = ring.first().longitude
        val pts = ring.map { toMeters(it.latitude, it.longitude, refLat, refLon) }
        var sum = 0.0
        for (i in 0 until pts.lastIndex) {
            sum += pts[i].x * pts[i + 1].y - pts[i + 1].x * pts[i].y
        }
        return abs(sum) * 0.5
    }

    fun polygonCentroid(ring: List<LatLonPoint>): LatLonPoint {
        if (ring.isEmpty()) return LatLonPoint(0.0, 0.0)
        val count = if (ring.size > 1 && ring.first() == ring.last()) ring.size - 1 else ring.size
        if (count <= 0) return ring.first()
        var latSum = 0.0
        var lonSum = 0.0
        for (i in 0 until count) {
            latSum += ring[i].latitude
            lonSum += ring[i].longitude
        }
        return LatLonPoint(latSum / count, lonSum / count)
    }

    fun pointInRing(lat: Double, lon: Double, ring: List<LatLonPoint>): Boolean {
        if (ring.size < 4) return false
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val yi = ring[i].latitude
            val xi = ring[i].longitude
            val yj = ring[j].latitude
            val xj = ring[j].longitude
            val intersect = ((yi > lat) != (yj > lat)) &&
                (lon < (xj - xi) * (lat - yi) / ((yj - yi).takeIf { abs(it) > 1e-12 } ?: 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun pointInPolygon(lat: Double, lon: Double, polygon: GreenZonePolygon): Boolean {
        if (!pointInRing(lat, lon, polygon.outerRing)) return false
        for (hole in polygon.innerRings) {
            if (pointInRing(lat, lon, hole)) return false
        }
        return true
    }

    fun nearestBoundaryPoint(
        fromLat: Double,
        fromLon: Double,
        polygons: List<GreenZonePolygon>
    ): LatLonPoint {
        var bestPoint: LatLonPoint? = null
        var bestDist = Double.MAX_VALUE
        for (poly in polygons) {
            val ring = poly.outerRing
            for (i in 0 until ring.lastIndex) {
                val a = ring[i]
                val b = ring[i + 1]
                val proj = projectPointOntoSegmentLatLon(fromLat, fromLon, a, b)
                val d = haversineMeters(fromLat, fromLon, proj.latitude, proj.longitude)
                if (d < bestDist) {
                    bestDist = d
                    bestPoint = proj
                }
            }
        }
        return bestPoint ?: polygons.firstOrNull()?.outerRing?.firstOrNull() ?: LatLonPoint(fromLat, fromLon)
    }

    private fun projectPointOntoSegmentLatLon(
        pLat: Double,
        pLon: Double,
        a: LatLonPoint,
        b: LatLonPoint
    ): LatLonPoint {
        val ax = a.longitude
        val ay = a.latitude
        val bx = b.longitude
        val by = b.latitude
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-14) return a
        val t = (((pLon - ax) * dx + (pLat - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
        return LatLonPoint(ay + t * dy, ax + t * dx)
    }

    /**
     * Splits a polygon cleanly whenever an intersecting road polyline enters and exits the polygon interior.
     * Leaves the outer perimeter OSM vertices intact while offsetting the split edge by +/- halfWidthMeters
     * along the real road alignment so separated green zones have visible road gaps between them.
     */
    internal fun splitPolygonByRoad(
        polygon: GreenZonePolygon,
        road: RawOsmRoad
    ): List<GreenZonePolygon> {
        if (road.points.size < 2 || polygon.outerRing.size < 4) return listOf(polygon)
        val refLat = polygon.outerRing.first().latitude
        val refLon = polygon.outerRing.first().longitude

        val polyPts = polygon.outerRing.dropLast(1).map { toMeters(it.latitude, it.longitude, refLat, refLon) }
        val roadPts = road.points.map { toMeters(it.latitude, it.longitude, refLat, refLon) }

        // Fast bounding-box check in meters
        val pMinX = polyPts.minOf { it.x }
        val pMaxX = polyPts.maxOf { it.x }
        val pMinY = polyPts.minOf { it.y }
        val pMaxY = polyPts.maxOf { it.y }
        val rMinX = roadPts.minOf { it.x }
        val rMaxX = roadPts.maxOf { it.x }
        val rMinY = roadPts.minOf { it.y }
        val rMaxY = roadPts.maxOf { it.y }
        if (rMaxX < pMinX || rMinX > pMaxX || rMaxY < pMinY || rMinY > pMaxY) {
            return listOf(polygon)
        }

        // Find all crossings between road segments and polygon edges
        data class Crossing(
            val roadSegIdx: Int,
            val roadT: Double,
            val polyEdgeIdx: Int,
            val polyT: Double,
            val point: MeterPoint
        )

        val crossings = mutableListOf<Crossing>()
        for (ri in 0 until roadPts.lastIndex) {
            val r1 = roadPts[ri]
            val r2 = roadPts[ri + 1]
            for (ei in polyPts.indices) {
                val p1 = polyPts[ei]
                val p2 = polyPts[(ei + 1) % polyPts.size]
                val inter = segmentIntersection(r1, r2, p1, p2)
                if (inter != null) {
                    crossings.add(Crossing(ri, inter.first, ei, inter.second, inter.third))
                }
            }
        }

        if (crossings.size < 2) return listOf(polygon)

        val sorted = crossings.sortedWith(compareBy<Crossing> { it.roadSegIdx }.thenBy { it.roadT })
        // Find first chord pair (c1 -> c2) whose midpoint lies strictly inside the polygon (>= 4m from edges)
        var splitPair: Pair<Crossing, Crossing>? = null
        var interiorChain: List<MeterPoint> = emptyList()

        for (i in 0 until sorted.lastIndex) {
            val c1 = sorted[i]
            val c2 = sorted[i + 1]
            if (hypot(c2.point.x - c1.point.x, c2.point.y - c1.point.y) < 12.0) continue
            if (c1.polyEdgeIdx == c2.polyEdgeIdx) continue

            val chain = mutableListOf(c1.point)
            for (k in (c1.roadSegIdx + 1)..c2.roadSegIdx) {
                chain.add(roadPts[k])
            }
            chain.add(c2.point)

            val midPt = chain[chain.size / 2]
            val testMid = if (chain.size == 2) {
                MeterPoint((c1.point.x + c2.point.x) * 0.5, (c1.point.y + c2.point.y) * 0.5)
            } else {
                midPt
            }
            val testMidLatLon = toLatLon(testMid, refLat, refLon)
            if (pointInRing(testMidLatLon.latitude, testMidLatLon.longitude, polygon.outerRing)) {
                splitPair = c1 to c2
                interiorChain = chain
                break
            }
        }

        val (enter, exit) = splitPair ?: return listOf(polygon)
        if (interiorChain.size < 2) return listOf(polygon)

        val hw = road.halfWidthMeters
        val leftOffsetChain = offsetPolyline(interiorChain, +hw)
        val rightOffsetChain = offsetPolyline(interiorChain, -hw)

        // Walk outer ring edges from exit -> enter for Arc 1, and enter -> exit for Arc 2
        val n = polyPts.size
        val arcExitToEnter = walkPolygonArc(polyPts, exit.polyEdgeIdx, enter.polyEdgeIdx, n)
        val arcEnterToExit = walkPolygonArc(polyPts, enter.polyEdgeIdx, exit.polyEdgeIdx, n)

        val roadDx = exit.point.x - enter.point.x
        val roadDy = exit.point.y - enter.point.y
        val arc1Probe = arcExitToEnter.getOrNull(arcExitToEnter.size / 2)
        val arc1OnLeftSide = if (arc1Probe != null) {
            roadDx * (arc1Probe.y - enter.point.y) - roadDy * (arc1Probe.x - enter.point.x) >= 0.0
        } else {
            true
        }

        val chainForExitToEnter = if (arc1OnLeftSide) leftOffsetChain else rightOffsetChain
        val chainForEnterToExit = if (arc1OnLeftSide) rightOffsetChain else leftOffsetChain

        val halfARingM = chainForExitToEnter + arcExitToEnter
        val halfBRingM = chainForEnterToExit.asReversed() + arcEnterToExit

        val halfALatLon = ensureClosedRing(halfARingM.map { toLatLon(it, refLat, refLon) })
        val halfBLatLon = ensureClosedRing(halfBRingM.map { toLatLon(it, refLat, refLon) })

        val results = mutableListOf<GreenZonePolygon>()
        for (candidateRing in listOf(halfALatLon, halfBLatLon)) {
            if (candidateRing.size >= 4 && polygonAreaSquareMeters(candidateRing) >= MIN_VALID_POLYGON_AREA_SQ_M) {
                val matchingHoles = polygon.innerRings.filter { hole ->
                    val hc = polygonCentroid(hole)
                    pointInRing(hc.latitude, hc.longitude, candidateRing)
                }
                results.add(GreenZonePolygon(candidateRing, matchingHoles))
            }
        }
        return if (results.isNotEmpty()) results else listOf(polygon)
    }

    private fun walkPolygonArc(
        polyPts: List<MeterPoint>,
        startEdgeIdx: Int,
        endEdgeIdx: Int,
        n: Int
    ): List<MeterPoint> {
        val result = mutableListOf<MeterPoint>()
        var idx = (startEdgeIdx + 1) % n
        var steps = 0
        while (steps <= n) {
            result.add(polyPts[idx])
            if (idx == endEdgeIdx) break
            idx = (idx + 1) % n
            steps++
        }
        return result
    }

    private fun offsetPolyline(chain: List<MeterPoint>, offsetMeters: Double): List<MeterPoint> {
        return chain.indices.map { i ->
            val pPrev = chain[(i - 1).coerceAtLeast(0)]
            val pNext = chain[(i + 1).coerceAtMost(chain.lastIndex)]
            val dx = pNext.x - pPrev.x
            val dy = pNext.y - pPrev.y
            val len = hypot(dx, dy).coerceAtLeast(1e-6)
            val nx = -dy / len
            val ny = dx / len
            MeterPoint(chain[i].x + nx * offsetMeters, chain[i].y + ny * offsetMeters)
        }
    }

    private fun segmentIntersection(
        a: MeterPoint,
        b: MeterPoint,
        c: MeterPoint,
        d: MeterPoint
    ): Triple<Double, Double, MeterPoint>? {
        val rX = b.x - a.x
        val rY = b.y - a.y
        val sX = d.x - c.x
        val sY = d.y - c.y
        val denom = rX * sY - rY * sX
        if (abs(denom) < 1e-9) return null
        val qmpX = c.x - a.x
        val qmpY = c.y - a.y
        val t = (qmpX * sY - qmpY * sX) / denom
        val u = (qmpX * rY - qmpY * rX) / denom
        if (t in 0.0..1.0 && u in 0.0..1.0) {
            return Triple(t, u, MeterPoint(a.x + t * rX, a.y + t * rY))
        }
        return null
    }

    /**
     * Incorporates overlapping water bodies as inner polygon holes (for ponds inside parks)
     * or pushes boundary vertices out of rivers/lakes so green zones follow true shorelines.
     */
    internal fun applyWaterBoundaries(
        polygon: GreenZonePolygon,
        waterPolygons: List<GreenZonePolygon>
    ): GreenZonePolygon? {
        if (polygon.outerRing.size < 4) return null
        val holes = polygon.innerRings.toMutableList()
        var outer = polygon.outerRing
        var outerBox = bboxOf(outer)

        for (water in waterPolygons) {
            if (water.outerRing.size < 4) continue
            val waterBox = bboxOf(water.outerRing)
            if (!outerBox.intersects(waterBox)) continue
            val waterCentroid = polygonCentroid(water.outerRing)
            val waterVerticesInside = water.outerRing.dropLast(1).count {
                pointInRing(it.latitude, it.longitude, outer)
            }
            val waterInsideRatio = waterVerticesInside.toDouble() / (water.outerRing.size - 1).coerceAtLeast(1)

            if (pointInRing(waterCentroid.latitude, waterCentroid.longitude, outer) && waterInsideRatio >= 0.7) {
                // Interior pond/lake inside park -> add as polygon hole
                if (holes.none { haversineMeters(polygonCentroid(it).latitude, polygonCentroid(it).longitude, waterCentroid.latitude, waterCentroid.longitude) < 5.0 }) {
                    holes.add(water.outerRing)
                }
            } else {
                // Check if any outer park vertices accidentally step inside shoreline water polygon -> clamp to shoreline edge
                val hasVertexInWater = outer.any {
                    waterBox.contains(it.latitude, it.longitude) && pointInRing(it.latitude, it.longitude, water.outerRing)
                }
                if (hasVertexInWater) {
                    val adjusted = outer.dropLast(1).map { pt ->
                        if (waterBox.contains(pt.latitude, pt.longitude) && pointInRing(pt.latitude, pt.longitude, water.outerRing)) {
                            nearestBoundaryPoint(pt.latitude, pt.longitude, listOf(water))
                        } else {
                            pt
                        }
                    }
                    val closed = ensureClosedRing(adjusted)
                    if (closed.size >= 4) {
                        outer = closed
                        outerBox = bboxOf(outer)
                    }
                }
            }
        }

        return if (polygonAreaSquareMeters(outer) >= MIN_VALID_POLYGON_AREA_SQ_M) {
            GreenZonePolygon(outer, holes)
        } else {
            null
        }
    }

    /**
     * Evaluates all OSM raw candidates inside the urban environment:
     * 1. Clips/splits polygons by splitting roads & water shorelines.
     * 2. Groups physically contiguous same-block patches not separated by roads into composite territories.
     * 3. Computes urban built-up density (roads, buildings, residential blocks across 4 quadrants),
     *    excluding rural out-of-city forests and industrial zones.
     */
    fun processOsmEnvironment(env: OsmUrbanEnvironmentData): List<ProcessedUrbanGreenZone> {
        if (env.greenCandidates.isEmpty()) return emptyList()

        // Step 1: Normalize, split by crossing roads, subtract water overlaps, and simplify oversized rings
        val splittingRoadBoxes = env.roads
            .filter { it.isMajorSplittingRoad && it.points.size >= 2 }
            .map { it to bboxOf(it.points) }
        val refinedFragments = mutableListOf<RawOsmGreenCandidate>()
        for (candidate in env.greenCandidates) {
            var pieces = candidate.polygons.mapNotNull { poly ->
                val outer = ensureClosedRing(poly.outerRing)
                if (outer.isEmpty() || polygonAreaSquareMeters(outer) < MIN_VALID_POLYGON_AREA_SQ_M) {
                    null
                } else {
                    GreenZonePolygon(
                        outerRing = outer,
                        innerRings = poly.innerRings.mapNotNull { ensureClosedRing(it).takeIf { r -> r.isNotEmpty() } }
                    )
                }
            }

            // Split fragments only against roads whose bbox intersects the fragment bbox
            for ((road, roadBox) in splittingRoadBoxes) {
                pieces = pieces.flatMap { poly ->
                    if (bboxOf(poly.outerRing).intersects(roadBox)) {
                        splitPolygonByRoad(poly, road)
                    } else {
                        listOf(poly)
                    }
                }
            }

            // Apply shoreline & pond hole clipping, then simplify large dense OSM rings
            pieces = pieces.mapNotNull { poly ->
                applyWaterBoundaries(poly, env.waterPolygons)?.let { cleaned ->
                    GreenZonePolygon(
                        outerRing = simplifyRingMeters(cleaned.outerRing),
                        innerRings = cleaned.innerRings.map { hole -> simplifyRingMeters(hole) }
                    )
                }
            }

            pieces.forEachIndexed { idx, poly ->
                refinedFragments.add(
                    RawOsmGreenCandidate(
                        osmId = if (pieces.size == 1) candidate.osmId else "${candidate.osmId}_p$idx",
                        name = candidate.name,
                        type = candidate.type,
                        polygons = listOf(poly),
                        osmTagsSummary = candidate.osmTagsSummary
                    )
                )
            }
        }

        if (refinedFragments.isEmpty()) return emptyList()

        // Step 2: Group adjacent connected fragments belonging to the same territory that are NOT separated by roads
        val grouped = groupConnectedFragments(refinedFragments, env.roads)

        // Step 3: Evaluate urban context & environmental geometry metrics per territory
        return grouped.mapNotNull { territory ->
            val primaryPoly = territory.polygons.maxByOrNull { polygonAreaSquareMeters(it.outerRing) }
                ?: return@mapNotNull null
            val centroid = polygonCentroid(primaryPoly.outerRing)
            val totalAreaSqM = territory.polygons.sumOf { poly ->
                val outerA = polygonAreaSquareMeters(poly.outerRing)
                val holesA = poly.innerRings.sumOf { polygonAreaSquareMeters(it) }
                (outerA - holesA).coerceAtLeast(0.0)
            }
            if (totalAreaSqM < MIN_VALID_POLYGON_AREA_SQ_M) return@mapNotNull null
            val areaHa = totalAreaSqM / 10_000.0

            val distToInd = minDistanceToPolygonsMeters(centroid, territory.polygons, env.industrialPolygons)
            val isIndExcluded = isExcludedAsIndustrial(centroid, territory.polygons, env.industrialPolygons, distToInd)

            val distToMajorRoad = minDistanceToMajorRoadsMeters(centroid, territory.polygons, env.roads)
            val distToWater = minDistanceToWaterMeters(centroid, territory.polygons, env.waterPolygons, env.waterLines)
            val hasPedestrian = hasNearbyFootway(centroid, territory.polygons, env.footways) ||
                territory.type == GreenZoneType.PARK ||
                territory.type == GreenZoneType.SQUARE_GARDEN ||
                territory.type == GreenZoneType.WATERFRONT_EMBANKMENT

            val (urbanScore, quadrants) = computeUrbanBuiltUpScore(
                centroid = centroid,
                polygons = territory.polygons,
                areaHa = areaHa,
                roads = env.roads,
                urbanLanduse = env.urbanLandusePolygons,
                buildings = env.urbanBuildingPoints
            )

            // Reject non-urban countryside/rural areas or giant wild forests outside built-up city structure
            val insideUrban = urbanScore >= 0.40f &&
                quadrants >= 2 &&
                !(areaHa > MAX_URBAN_SINGLE_FOREST_HA && quadrants < 3) &&
                !isIndExcluded

            val effectiveType = when {
                territory.type == GreenZoneType.WATERFRONT_EMBANKMENT -> GreenZoneType.WATERFRONT_EMBANKMENT
                distToWater != null && distToWater <= 65.0 && areaHa >= 0.3 &&
                    (territory.name?.contains("набереж", ignoreCase = true) == true ||
                        territory.name?.contains("embankment", ignoreCase = true) == true ||
                        territory.name?.contains("кабан", ignoreCase = true) == true ||
                        territory.name?.contains("казанк", ignoreCase = true) == true) -> GreenZoneType.WATERFRONT_EMBANKMENT
                else -> territory.type
            }

            val resolvedName = territory.name?.takeIf { it.isNotBlank() }
                ?: defaultTerritoryName(effectiveType, areaHa)

            val explanation = buildString {
                append("Урб. плотность ${(urbanScore * 100).toInt()}% ($quadrants/4 сектора застройки)")
                append(", до магистрали ${distToMajorRoad.toInt()} м")
                distToWater?.let { append(", до воды ${it.toInt()} м") }
                if (distToInd != null && distToInd < 1500.0) {
                    append(", до промзоны ${distToInd.toInt()} м")
                }
            }

            ProcessedUrbanGreenZone(
                id = territory.osmId,
                name = resolvedName,
                type = effectiveType,
                polygons = territory.polygons,
                center = centroid,
                osmTagsSummary = territory.osmTagsSummary,
                isInsideUrbanEnvironment = insideUrban,
                isExcludedIndustrial = isIndExcluded,
                urbanFactors = GreenZoneUrbanFactors(
                    urbanContextScore = urbanScore,
                    adjacentBuiltUpQuadrants = quadrants,
                    minDistanceToMajorRoadMeters = distToMajorRoad,
                    minDistanceToWaterMeters = distToWater,
                    minDistanceToIndustrialMeters = distToInd,
                    hasPedestrianAccess = hasPedestrian,
                    isWaterfront = distToWater != null && distToWater <= 150.0,
                    areaHectares = (areaHa * 100.0).toInt() / 100.0,
                    explanationSummary = explanation
                )
            )
        }
    }

    private fun groupConnectedFragments(
        fragments: List<RawOsmGreenCandidate>,
        roads: List<RawOsmRoad>
    ): List<RawOsmGreenCandidate> {
        val vehicularRoadBoxes = roads
            .filter { it.isVehicularRoad && it.points.size >= 2 }
            .map { it to bboxOf(it.points) }
        val fragmentBoxes = fragments.map { bboxOf(it.polygons.first().outerRing) }
        val visited = BooleanArray(fragments.size)
        val merged = mutableListOf<RawOsmGreenCandidate>()

        for (i in fragments.indices) {
            if (visited[i]) continue
            visited[i] = true
            val groupPolys = mutableListOf<GreenZonePolygon>()
            groupPolys.addAll(fragments[i].polygons)
            var groupName = fragments[i].name
            val groupType = fragments[i].type
            val groupTags = fragments[i].osmTagsSummary
            val seedCentroid = polygonCentroid(fragments[i].polygons.first().outerRing)
            val seedBox = fragmentBoxes[i]

            // Merge only closely adjacent patches (< 18m boundary distance or sharing exact same name within 55m)
            // AND strictly NOT separated by any vehicular road segment crossing the connector line.
            for (j in (i + 1) until fragments.size) {
                if (visited[j]) continue
                if (!seedBox.intersects(fragmentBoxes[j], padDeg = 0.0012)) continue
                val cand = fragments[j]
                val candCentroid = polygonCentroid(cand.polygons.first().outerRing)
                val maxLinkRadius = if (!groupName.isNullOrBlank() && groupName.equals(cand.name, ignoreCase = true)) {
                    55.0
                } else {
                    18.0
                }
                val edgeDist = minBoundaryDistanceBetweenPolygons(fragments[i].polygons.first(), cand.polygons.first())
                if (edgeDist <= maxLinkRadius && !isRoadCrossingBetween(seedCentroid, candCentroid, vehicularRoadBoxes)) {
                    visited[j] = true
                    groupPolys.addAll(cand.polygons)
                    if (groupName.isNullOrBlank() && !cand.name.isNullOrBlank()) {
                        groupName = cand.name
                    }
                }
            }

            merged.add(
                RawOsmGreenCandidate(
                    osmId = fragments[i].osmId,
                    name = groupName,
                    type = groupType,
                    polygons = groupPolys,
                    osmTagsSummary = groupTags
                )
            )
        }
        return merged
    }

    private fun isRoadCrossingBetween(
        a: LatLonPoint,
        b: LatLonPoint,
        roadBoxes: List<Pair<RawOsmRoad, BBox>>
    ): Boolean {
        val segBox = BBox(
            minLat = min(a.latitude, b.latitude),
            maxLat = max(a.latitude, b.latitude),
            minLon = min(a.longitude, b.longitude),
            maxLon = max(a.longitude, b.longitude)
        )
        val mA = toMeters(a.latitude, a.longitude, a.latitude, a.longitude)
        val mB = toMeters(b.latitude, b.longitude, a.latitude, a.longitude)
        for ((road, roadBox) in roadBoxes) {
            if (!segBox.intersects(roadBox)) continue
            for (k in 0 until road.points.lastIndex) {
                val r1 = toMeters(road.points[k].latitude, road.points[k].longitude, a.latitude, a.longitude)
                val r2 = toMeters(road.points[k + 1].latitude, road.points[k + 1].longitude, a.latitude, a.longitude)
                if (segmentIntersection(mA, mB, r1, r2) != null) return true
            }
        }
        return false
    }

    private fun minBoundaryDistanceBetweenPolygons(a: GreenZonePolygon, b: GreenZonePolygon): Double {
        var best = Double.MAX_VALUE
        val stepA = max(1, a.outerRing.size / 16)
        val stepB = max(1, b.outerRing.size / 16)
        for (i in 0 until a.outerRing.size step stepA) {
            val pa = a.outerRing[i]
            for (j in 0 until b.outerRing.size step stepB) {
                val pb = b.outerRing[j]
                val d = haversineMeters(pa.latitude, pa.longitude, pb.latitude, pb.longitude)
                if (d < best) best = d
            }
        }
        return best
    }

    private fun isExcludedAsIndustrial(
        centroid: LatLonPoint,
        polygons: List<GreenZonePolygon>,
        industrialPolygons: List<GreenZonePolygon>,
        minIndDist: Double?
    ): Boolean {
        if (industrialPolygons.isEmpty()) return false
        val zoneBox = bboxOfPolygons(polygons)
        for (ind in industrialPolygons) {
            val indBox = bboxOf(ind.outerRing)
            if (indBox.contains(centroid.latitude, centroid.longitude) &&
                pointInPolygon(centroid.latitude, centroid.longitude, ind)
            ) {
                return true
            }
            if (!zoneBox.intersects(indBox)) continue
            val verticesInside = polygons.firstOrNull()?.outerRing?.count {
                indBox.contains(it.latitude, it.longitude) && pointInPolygon(it.latitude, it.longitude, ind)
            } ?: 0
            val totalVertices = polygons.firstOrNull()?.outerRing?.size?.coerceAtLeast(1) ?: 1
            if (verticesInside.toFloat() / totalVertices >= 0.25f) return true
        }
        return (minIndDist != null && minIndDist < 120.0)
    }

    private fun minDistanceToPolygonsMeters(
        centroid: LatLonPoint,
        zonePolygons: List<GreenZonePolygon>,
        targets: List<GreenZonePolygon>
    ): Double? {
        if (targets.isEmpty()) return null
        var best = Double.MAX_VALUE
        val zoneBox = bboxOfPolygons(zonePolygons)
        val samplePts = listOf(centroid) + zonePolygons.flatMap { poly ->
            val step = max(1, poly.outerRing.size / 10)
            poly.outerRing.filterIndexed { idx, _ -> idx % step == 0 }
        }
        for (target in targets) {
            val targetBox = bboxOf(target.outerRing)
            if (best < Double.MAX_VALUE && zoneBox.minLowerBoundMetersTo(targetBox) >= best) continue
            if (targetBox.contains(centroid.latitude, centroid.longitude) &&
                pointInPolygon(centroid.latitude, centroid.longitude, target)
            ) {
                return 0.0
            }
            for (sp in samplePts) {
                val nearest = nearestBoundaryPoint(sp.latitude, sp.longitude, listOf(target))
                val d = haversineMeters(sp.latitude, sp.longitude, nearest.latitude, nearest.longitude)
                if (d < best) best = d
            }
        }
        return if (best < Double.MAX_VALUE) best else null
    }

    private fun minDistanceToMajorRoadsMeters(
        centroid: LatLonPoint,
        zonePolygons: List<GreenZonePolygon>,
        roads: List<RawOsmRoad>
    ): Double {
        val arterialRoads = roads.filter {
            it.highway in setOf("motorway", "trunk", "primary", "secondary", "tertiary", "motorway_link", "trunk_link", "primary_link")
        }.ifEmpty { roads.filter { it.isVehicularRoad } }

        if (arterialRoads.isEmpty()) return 400.0
        var bestCentroidDist = Double.MAX_VALUE
        val centroidBox = BBox(centroid.latitude, centroid.latitude, centroid.longitude, centroid.longitude)
        for (road in arterialRoads) {
            if (bestCentroidDist < Double.MAX_VALUE &&
                centroidBox.minLowerBoundMetersTo(bboxOf(road.points)) >= bestCentroidDist
            ) {
                continue
            }
            for (i in 0 until road.points.lastIndex) {
                val a = road.points[i]
                val b = road.points[i + 1]
                val closest = projectPointOntoSegmentLatLon(centroid.latitude, centroid.longitude, a, b)
                val d = haversineMeters(centroid.latitude, centroid.longitude, closest.latitude, closest.longitude)
                if (d < bestCentroidDist) bestCentroidDist = d
            }
        }
        return if (bestCentroidDist < Double.MAX_VALUE) bestCentroidDist else 400.0
    }

    private fun minDistanceToWaterMeters(
        centroid: LatLonPoint,
        zonePolygons: List<GreenZonePolygon>,
        waterPolygons: List<GreenZonePolygon>,
        waterLines: List<List<LatLonPoint>>
    ): Double? {
        var best = minDistanceToPolygonsMeters(centroid, zonePolygons, waterPolygons) ?: Double.MAX_VALUE
        val zoneBox = bboxOfPolygons(zonePolygons)
        val probePoints = listOf(centroid) + zonePolygons.firstOrNull()?.outerRing?.let { ring ->
            val step = max(1, ring.size / 8)
            ring.filterIndexed { idx, _ -> idx % step == 0 }
        }.orEmpty()

        for (line in waterLines) {
            if (best < Double.MAX_VALUE && zoneBox.minLowerBoundMetersTo(bboxOf(line)) >= best) continue
            for (i in 0 until line.lastIndex) {
                val a = line[i]
                val b = line[i + 1]
                for (probe in probePoints) {
                    val closest = projectPointOntoSegmentLatLon(probe.latitude, probe.longitude, a, b)
                    val d = haversineMeters(probe.latitude, probe.longitude, closest.latitude, closest.longitude)
                    if (d < best) best = d
                }
            }
        }
        return if (best < Double.MAX_VALUE) best else null
    }

    private fun hasNearbyFootway(
        centroid: LatLonPoint,
        zonePolygons: List<GreenZonePolygon>,
        footways: List<List<LatLonPoint>>
    ): Boolean {
        val ring = zonePolygons.firstOrNull()?.outerRing ?: return false
        val zoneBox = bboxOf(ring)
        for (fw in footways) {
            val fwBox = bboxOf(fw)
            if (!zoneBox.intersects(fwBox, padDeg = 0.004) &&
                haversineMeters(centroid.latitude, centroid.longitude, (fwBox.minLat + fwBox.maxLat) * 0.5, (fwBox.minLon + fwBox.maxLon) * 0.5) > 600.0
            ) {
                continue
            }
            for (pt in fw) {
                if (zoneBox.contains(pt.latitude, pt.longitude) && pointInRing(pt.latitude, pt.longitude, ring)) return true
                if (haversineMeters(centroid.latitude, centroid.longitude, pt.latitude, pt.longitude) <= 220.0) return true
            }
        }
        return false
    }

    /**
     * Evaluates whether a green candidate sits inside an urban built-up fabric (city size invariant)
     * rather than rural countryside or wild outer forests.
     */
    private fun computeUrbanBuiltUpScore(
        centroid: LatLonPoint,
        polygons: List<GreenZonePolygon>,
        areaHa: Double,
        roads: List<RawOsmRoad>,
        urbanLanduse: List<GreenZonePolygon>,
        buildings: List<LatLonPoint>
    ): Pair<Float, Int> {
        val sampleOrigin = centroid
        val checkRadiusMeters = max(750.0, sqrt(areaHa * 10_000.0) * 1.4).coerceAtMost(1800.0)

        var urbanRoadCount = 0
        val sectorMask = IntArray(4) // 0=NE, 1=NW, 2=SE, 3=SW

        fun markQuadrant(lat: Double, lon: Double) {
            val idx = (if (lat >= sampleOrigin.latitude) 0 else 2) + (if (lon >= sampleOrigin.longitude) 0 else 1)
            sectorMask[idx]++
        }

        for (road in roads) {
            if (!road.isVehicularRoad && road.highway != "pedestrian") continue
            val rep = road.points[road.points.size / 2]
            val dist = haversineMeters(sampleOrigin.latitude, sampleOrigin.longitude, rep.latitude, rep.longitude)
            if (dist <= checkRadiusMeters) {
                urbanRoadCount++
                markQuadrant(rep.latitude, rep.longitude)
            }
        }

        var nearbyBuildings = 0
        for (b in buildings) {
            val dist = haversineMeters(sampleOrigin.latitude, sampleOrigin.longitude, b.latitude, b.longitude)
            if (dist <= checkRadiusMeters) {
                nearbyBuildings++
                markQuadrant(b.latitude, b.longitude)
            }
        }

        var nearbyUrbanLanduse = 0
        for (lu in urbanLanduse) {
            val lc = polygonCentroid(lu.outerRing)
            val dist = haversineMeters(sampleOrigin.latitude, sampleOrigin.longitude, lc.latitude, lc.longitude)
            if (dist <= checkRadiusMeters + 350.0) {
                nearbyUrbanLanduse++
                markQuadrant(lc.latitude, lc.longitude)
            }
        }

        val activeQuadrants = sectorMask.count { it > 0 }
        val roadFactor = (urbanRoadCount / 6f).coerceIn(0f, 1f)
        val buildingFactor = (nearbyBuildings / 8f).coerceIn(0f, 1f)
        val landuseFactor = (nearbyUrbanLanduse / 1f).coerceIn(0f, 1f)
        val quadrantFactor = activeQuadrants / 4f

        val weighted = (roadFactor * 0.30f + buildingFactor * 0.35f + landuseFactor * 0.15f + quadrantFactor * 0.20f)
        val surroundingContextFloor = if (activeQuadrants >= 3 && (nearbyBuildings >= 4 || nearbyUrbanLanduse >= 1)) 0.48f else 0f
        val urbanScore = max(weighted, surroundingContextFloor).coerceIn(0f, 1f)
        return urbanScore to activeQuadrants
    }

    private fun defaultTerritoryName(type: GreenZoneType, areaHa: Double): String {
        val sizeSuffix = if (areaHa >= 1.5) " (${String.format(java.util.Locale.US, "%.1f", areaHa)} га)" else ""
        return when (type) {
            GreenZoneType.PARK -> "Городской парк$sizeSuffix"
            GreenZoneType.SQUARE_GARDEN -> "Сквер$sizeSuffix"
            GreenZoneType.URBAN_FOREST -> "Городской лесопарк$sizeSuffix"
            GreenZoneType.WATERFRONT_EMBANKMENT -> "Прибрежная зелёная зона$sizeSuffix"
            GreenZoneType.MIXED_GREEN_AREA -> "Зелёная территория$sizeSuffix"
        }
    }
}
