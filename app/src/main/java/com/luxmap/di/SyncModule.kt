package com.luxmap.di

import com.luxmap.core.sync.SessionSyncOwner
import com.luxmap.core.sync.SyncOpHandler
import com.luxmap.core.sync.SyncOwner
import com.luxmap.core.sync.SyncTrigger
import com.luxmap.core.sync.WorkManagerSyncTrigger
import com.luxmap.feature.survey.data.sync.SubmitPolePhotoReviewSyncHandler
import com.luxmap.feature.survey.data.sync.UploadLuxReadingSyncHandler
import com.luxmap.feature.survey.data.sync.UploadPolePhotoSyncHandler
import com.luxmap.feature.survey.data.sync.UploadPoleVideoSyncHandler
import com.luxmap.feature.workorder.data.sync.CompleteWorkOrderSyncHandler
import com.luxmap.feature.workorder.data.sync.StartWorkOrderSyncHandler
import com.luxmap.feature.workorder.data.sync.UploadWorkOrderEvidenceSyncHandler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @Binds
    abstract fun bindSyncTrigger(impl: WorkManagerSyncTrigger): SyncTrigger

    @Binds
    abstract fun bindSyncOwner(impl: SessionSyncOwner): SyncOwner

    @Multibinds
    abstract fun bindSyncOpHandlers(): Set<SyncOpHandler>

    @Binds
    @IntoSet
    abstract fun bindUploadWorkOrderEvidenceSyncHandler(impl: UploadWorkOrderEvidenceSyncHandler): SyncOpHandler

    @Binds
    @IntoSet
    abstract fun bindCompleteWorkOrderSyncHandler(impl: CompleteWorkOrderSyncHandler): SyncOpHandler

    @Binds
    @IntoSet
    abstract fun bindUploadPolePhotoSyncHandler(impl: UploadPolePhotoSyncHandler): SyncOpHandler

    @Binds
    @IntoSet
    abstract fun bindSubmitPolePhotoReviewSyncHandler(impl: SubmitPolePhotoReviewSyncHandler): SyncOpHandler

    @Binds
    @IntoSet
    abstract fun bindUploadPoleVideoSyncHandler(impl: UploadPoleVideoSyncHandler): SyncOpHandler

    @Binds
    @IntoSet
    abstract fun bindUploadLuxReadingSyncHandler(impl: UploadLuxReadingSyncHandler): SyncOpHandler

    @Binds
    @IntoSet
    abstract fun bindStartWorkOrderSyncHandler(impl: StartWorkOrderSyncHandler): SyncOpHandler
}
