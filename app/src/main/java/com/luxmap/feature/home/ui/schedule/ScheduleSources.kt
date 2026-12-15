package com.luxmap.feature.home.ui.schedule

import com.luxmap.feature.history.data.HistoryItem
import com.luxmap.feature.home.data.WorkOrderSummaryItem

fun WorkOrderSummaryItem.toScheduleItem() =
    ScheduleItem(
        workOrderId = workOrderId,
        title = title,
        taskKind = taskKind,
        woStatus = woStatus,
        communeId = communeId,
        communeName = communeName,
        scheduledDate = scheduledDate,
        dueDate = dueDate,
        faultCount = faultCount,
    )

fun HistoryItem.toScheduleItem() =
    ScheduleItem(
        workOrderId = workOrderId,
        title = title,
        taskKind = taskKind,
        woStatus = woStatus,
        communeId = communeId,
        communeName = communeName,
        scheduledDate = scheduledDate,
        completedAt = completedAt,
        closedAt = closedAt,
    )
