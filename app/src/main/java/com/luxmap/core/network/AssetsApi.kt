package com.luxmap.core.network

import com.luxmap.feature.map.data.dto.AssetCabinetPageDto
import com.luxmap.feature.map.data.dto.AssetFeederPageDto
import com.luxmap.feature.map.data.dto.AssetPoleDetailDto
import com.luxmap.feature.map.data.dto.AssetPolePageDto
import com.luxmap.feature.map.data.dto.AssetSegmentPageDto
import com.luxmap.feature.workorder.maintenance.data.MaintenanceRecordPageDto
import com.luxmap.feature.workorder.polegps.data.SegmentDetailDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface AssetsApi {
    @GET("api/v1/assets/segments/{segment_id}")
    suspend fun segment(
        @Path("segment_id") segmentId: String,
    ): SegmentDetailDto

    @GET("api/v1/assets/poles")
    suspend fun poles(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetPolePageDto

    @GET("api/v1/assets/segments")
    suspend fun segments(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetSegmentPageDto

    @GET("api/v1/assets/cabinets")
    suspend fun cabinets(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetCabinetPageDto

    @GET("api/v1/assets/feeders")
    suspend fun feeders(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetFeederPageDto

    @GET("api/v1/assets/maintenance")
    suspend fun maintenanceHistory(
        @Query("asset_kind") assetKind: String,
        @Query("asset_id") assetId: String,
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): MaintenanceRecordPageDto

    @GET("api/v1/assets/poles/{pole_id}")
    suspend fun pole(
        @Path("pole_id") poleId: String,
    ): AssetPoleDetailDto
}
