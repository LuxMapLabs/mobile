package com.luxmap.feature.workorder.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.ui.polephoto.SurveyProgress
import com.luxmap.feature.survey.ui.polephoto.surveyProgressOf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SurveyProgressViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        poleListRepository: PoleListRepository,
        polePhotoRepository: PolePhotoRepository,
    ) : ViewModel() {
        private val workOrderId: String =
            checkNotNull(savedStateHandle[WorkOrderDetailViewModel.WORK_ORDER_ID_ARG])

        private val photosWithStatuses =
            polePhotoRepository.observePhotos(workOrderId).flatMapLatest { photos ->
                val latestIds = photos.groupBy { it.poleId }.map { it.value.first().photoId }
                polePhotoRepository.observeUploadStatuses(latestIds).map { statuses -> photos to statuses }
            }

        val progress: StateFlow<SurveyProgress?> =
            combine(
                poleListRepository.observeCachedPoleIds(workOrderId),
                photosWithStatuses,
                polePhotoRepository.observeSkips(workOrderId),
            ) { poleIds, (photos, statuses), skips ->
                if (poleIds.isEmpty()) null else surveyProgressOf(poleIds, photos, skips, statuses)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }
