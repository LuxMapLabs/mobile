package com.luxmap.feature.notification.data

import com.luxmap.core.network.NotificationsApi
import com.luxmap.feature.notification.data.dto.NotificationItemDto
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealNotificationRepository
    @Inject
    constructor(
        private val api: NotificationsApi,
    ) : NotificationRepository {
        override suspend fun list(unreadOnly: Boolean): Result<NotificationPage> =
            request {
                val dto = api.list(unreadOnly = if (unreadOnly) true else null)
                NotificationPage(
                    items = dto.items.map { it.toDomain() },
                    total = dto.total,
                    unreadCount = dto.unreadCount,
                )
            }

        override suspend fun badge(includeLatest: Boolean): Result<NotificationBadge> =
            request {
                if (!includeLatest) return@request NotificationBadge(api.unreadCount().unreadCount)

                // BE orders by created_at descending, then descending ID length and text for ties.
                val page = api.list(pageSize = 1)
                NotificationBadge(page.unreadCount, NotificationHead(page.items.firstOrNull()?.notificationId))
            }

        override suspend fun markRead(notificationId: String): Result<Unit> =
            request {
                api.markRead(
                    notificationId,
                )
            }

        override suspend fun markAllRead(): Result<Unit> = request { api.markAllRead() }

        private inline fun <T> request(block: () -> T): Result<T> =
            runCatching(block).onFailure { if (it is CancellationException) throw it }

        private fun NotificationItemDto.toDomain() =
            NotificationItem(notificationId, type, title, body, entityType, entityId, createdAt, readAt)
    }
