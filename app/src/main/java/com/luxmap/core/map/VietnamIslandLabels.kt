package com.luxmap.core.map

import android.graphics.Color
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

data class MapPlaceLabel(
    val text: String,
    val lng: Double,
    val lat: Double,
)

data class MapLabelBox(
    val minLng: Double,
    val minLat: Double,
    val maxLng: Double,
    val maxLat: Double,
)

val VN_ARCHIPELAGO_LABELS =
    listOf(
        MapPlaceLabel("QUẦN ĐẢO HOÀNG SA\n(TP. Đà Nẵng - Việt Nam)", 112.03, 16.41),
        MapPlaceLabel("QUẦN ĐẢO TRƯỜNG SA\n(Tỉnh Khánh Hòa - Việt Nam)", 113.16, 9.67),
    )

val VN_SPECIAL_ZONE_LABELS =
    listOf(
        MapPlaceLabel("ĐẶC KHU VÂN ĐỒN\n(Tỉnh Quảng Ninh)", 107.4953, 21.1567),
        MapPlaceLabel("ĐẶC KHU CÔ TÔ\n(Tỉnh Quảng Ninh)", 107.7588, 20.9834),
        MapPlaceLabel("ĐẶC KHU CÁT HẢI\n(TP. Hải Phòng)", 107.0091, 20.7952),
        MapPlaceLabel("ĐẶC KHU BẠCH LONG VĨ\n(TP. Hải Phòng)", 107.7285, 20.1351),
        MapPlaceLabel("ĐẶC KHU CỒN CỎ\n(Tỉnh Quảng Trị)", 107.3398, 17.1584),
        MapPlaceLabel("ĐẶC KHU LÝ SƠN\n(Tỉnh Quảng Ngãi)", 109.1188, 15.3806),
        MapPlaceLabel("ĐẶC KHU PHÚ QUÝ\n(Tỉnh Lâm Đồng)", 108.9452, 10.5259),
        MapPlaceLabel("ĐẶC KHU CÔN ĐẢO\n(TP. Hồ Chí Minh)", 106.615, 8.7004),
        MapPlaceLabel("ĐẶC KHU KIÊN HẢI\n(Tỉnh An Giang)", 104.8427, 9.9633),
        MapPlaceLabel("ĐẶC KHU PHÚ QUỐC\n(Tỉnh An Giang)", 103.9574, 10.2288),
        MapPlaceLabel("ĐẶC KHU THỔ CHÂU\n(Tỉnh An Giang)", 103.4847, 9.3035),
    )

val VN_ARCHIPELAGO_MASK =
    listOf(
        MapLabelBox(110.8, 15.4, 113.2, 17.6),
        MapLabelBox(111.2, 6.8, 116.5, 12.1),
    )

private val BASEMAP_PLACE_LABEL_LAYERS =
    listOf(
        "label_other",
        "label_village",
        "label_town",
        "label_state",
        "label_city",
        "label_city_capital",
        "label_country_1",
        "label_country_2",
        "label_country_3",
        "water_name_point_label",
        "poi_r1",
        "poi_r7",
        "poi_r20",
        "airport",
    )

private const val ARCHIPELAGO_SOURCE_ID = "vn-archipelago-labels"
private const val ARCHIPELAGO_LAYER_ID = "vn-archipelago-labels"
private const val SPECIAL_ZONE_SOURCE_ID = "vn-special-zone-labels"
private const val SPECIAL_ZONE_LAYER_ID = "vn-special-zone-labels"
private const val LABEL_PROPERTY = "label"
private const val LABEL_MAX_WIDTH_EMS = 20f
private const val LABEL_TEXT_COLOR = 0xFF1F3864.toInt()
private val LABEL_HALO_COLOR = Color.WHITE

private val BASEMAP_NAME_LAYERS =
    BASEMAP_PLACE_LABEL_LAYERS +
        listOf(
            "water_name_line_label",
            "waterway_line_label",
            "poi_transit",
            "highway-name-path",
            "highway-name-minor",
            "highway-name-major",
        )

fun addVietnamIslandLabels(style: Style) {
    showVietnameseNames(style)
    hideBasemapLabelsInside(style, VN_ARCHIPELAGO_MASK)
    style.addSource(GeoJsonSource(ARCHIPELAGO_SOURCE_ID, labelCollection(VN_ARCHIPELAGO_LABELS)))
    style.addSource(GeoJsonSource(SPECIAL_ZONE_SOURCE_ID, labelCollection(VN_SPECIAL_ZONE_LABELS)))
    style.addLayer(
        labelLayer(ARCHIPELAGO_LAYER_ID, ARCHIPELAGO_SOURCE_ID, "Noto Sans Bold")
            .withProperties(
                PropertyFactory.textSize(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(3, 11f),
                        Expression.stop(7, 15f),
                    ),
                ),
            ),
    )
    style.addLayer(
        labelLayer(SPECIAL_ZONE_LAYER_ID, SPECIAL_ZONE_SOURCE_ID, "Noto Sans Regular")
            .withProperties(PropertyFactory.textSize(11f))
            .apply { minZoom = 6f },
    )
}

private fun showVietnameseNames(style: Style) {
    val vietnameseFirst =
        Expression.coalesce(
            Expression.get("name:vi"),
            Expression.get("name"),
            Expression.get("name:en"),
        )
    BASEMAP_NAME_LAYERS.forEach { layerId ->
        style.getLayerAs<SymbolLayer>(layerId)?.setProperties(PropertyFactory.textField(vietnameseFirst))
    }
}

private fun labelLayer(
    layerId: String,
    sourceId: String,
    font: String,
): SymbolLayer =
    SymbolLayer(layerId, sourceId).withProperties(
        PropertyFactory.textField(Expression.get(LABEL_PROPERTY)),
        PropertyFactory.textFont(arrayOf(font)),
        PropertyFactory.textColor(LABEL_TEXT_COLOR),
        PropertyFactory.textHaloColor(LABEL_HALO_COLOR),
        PropertyFactory.textHaloWidth(1.5f),
        PropertyFactory.textMaxWidth(LABEL_MAX_WIDTH_EMS),
        PropertyFactory.textAllowOverlap(true),
        PropertyFactory.textIgnorePlacement(true),
        PropertyFactory.textJustify("center"),
        PropertyFactory.textAnchor("center"),
    )

private fun labelCollection(labels: List<MapPlaceLabel>): FeatureCollection =
    FeatureCollection.fromFeatures(
        labels.map { label ->
            Feature.fromGeometry(Point.fromLngLat(label.lng, label.lat)).apply {
                addStringProperty(LABEL_PROPERTY, label.text)
            }
        },
    )

private fun hideBasemapLabelsInside(
    style: Style,
    boxes: List<MapLabelBox>,
) {
    val mask = Expression.any(*boxes.map { Expression.within(it.toPolygon()) }.toTypedArray())
    BASEMAP_PLACE_LABEL_LAYERS.forEach { layerId ->
        val layer = style.getLayerAs<SymbolLayer>(layerId) ?: return@forEach
        val outside = Expression.not(mask)
        layer.setFilter(layer.filter?.let { Expression.all(it, outside) } ?: outside)
    }
}

private fun MapLabelBox.toPolygon(): Polygon =
    Polygon.fromLngLats(
        listOf(
            listOf(
                Point.fromLngLat(minLng, minLat),
                Point.fromLngLat(maxLng, minLat),
                Point.fromLngLat(maxLng, maxLat),
                Point.fromLngLat(minLng, maxLat),
                Point.fromLngLat(minLng, minLat),
            ),
        ),
    )
