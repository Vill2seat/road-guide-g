package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.model.RouteSegment
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

object SharedMoshi {
    val instance: Moshi = Moshi.Builder().build()
}

class RouteConverters {
    private val pointListType = Types.newParameterizedType(List::class.java, RoutePoint::class.java)
    private val pointAdapter = SharedMoshi.instance.adapter<List<RoutePoint>>(pointListType)

    private val segmentListType = Types.newParameterizedType(List::class.java, RouteSegment::class.java)
    private val segmentAdapter = SharedMoshi.instance.adapter<List<RouteSegment>>(segmentListType)

    private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
    private val stringListAdapter = SharedMoshi.instance.adapter<List<String>>(stringListType)

    @TypeConverter
    fun fromPointList(points: List<RoutePoint>?): String {
        return points?.let { pointAdapter.toJson(it) } ?: "[]"
    }

    @TypeConverter
    fun toPointList(json: String?): List<RoutePoint> {
        return if (json.isNullOrBlank()) emptyList() else pointAdapter.fromJson(json) ?: emptyList()
    }

    @TypeConverter
    fun fromSegmentList(segments: List<RouteSegment>?): String {
        return segments?.let { segmentAdapter.toJson(it) } ?: "[]"
    }

    @TypeConverter
    fun toSegmentList(json: String?): List<RouteSegment> {
        return if (json.isNullOrBlank()) emptyList() else segmentAdapter.fromJson(json) ?: emptyList()
    }

    @TypeConverter
    fun fromStringList(list: List<String>?): String {
        return list?.let { stringListAdapter.toJson(it) } ?: "[]"
    }

    @TypeConverter
    fun toStringList(json: String?): List<String> {
        return if (json.isNullOrBlank()) emptyList() else stringListAdapter.fromJson(json) ?: emptyList()
    }

    @TypeConverter
    fun fromActivityType(type: ActivityType): String = type.name

    @TypeConverter
    fun toActivityType(name: String): ActivityType = try {
        ActivityType.valueOf(name)
    } catch (e: Exception) {
        ActivityType.WALK
    }

    @TypeConverter
    fun fromExposureCategory(category: ExposureCategory): String = category.name

    @TypeConverter
    fun toExposureCategory(name: String): ExposureCategory = try {
        ExposureCategory.valueOf(name)
    } catch (e: Exception) {
        ExposureCategory.MODERATE
    }
}
