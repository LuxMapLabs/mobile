package com.luxmap.feature.map.data

import com.luxmap.core.network.AssetsApi
import com.luxmap.core.network.MapApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealPoleDetailRepository
    @Inject
    constructor(
        private val mapApi: MapApi,
        private val assetsApi: AssetsApi,
    ) : PoleDetailRepository {
        override fun observePoleDetail(poleId: String): Flow<PoleDetail?> =
            flow {
                val detail =
                    try {
                        mapApi.poleDetail(poleId).toPoleDetail()
                    } catch (e: HttpException) {
                        if (e.code() == 404) null else throw e
                    }
                if (detail == null) {
                    emit(null)
                    return@flow
                }
                val asset =
                    try {
                        assetsApi.pole(poleId).pole
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                emit(
                    if (asset == null) {
                        detail
                    } else {
                        detail.copy(externalRef = asset.externalRef, nearSensitivePoi = asset.nearSensitivePoi)
                    },
                )
            }
    }
