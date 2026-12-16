package com.luxmap.navigation

sealed interface Routes {
    val route: String

    data object Login : Routes {
        override val route = "auth/login"
    }

    data object ForgotPassword : Routes {
        override val route = "auth/forgot-password"
    }

    data object Home : Routes {
        override val route = "home"
    }

    data object History : Routes {
        override val route = "history"
    }

    data object PolePhotoList : Routes {
        override val route = "survey/pole-photos/{workOrderId}"

        fun createRoute(workOrderId: String) = "survey/pole-photos/$workOrderId"
    }

    data object PolePhotoResult : Routes {
        override val route = "survey/pole-photos/{workOrderId}/result/{photoId}"

        fun createRoute(
            workOrderId: String,
            photoId: String,
        ) = "survey/pole-photos/$workOrderId/result/$photoId"
    }

    data object PolePhotoCapture : Routes {
        override val route =
            "survey/pole-photos/{workOrderId}/capture/{poleId}?source={source}&afterAi={afterAi}"

        fun createRoute(
            workOrderId: String,
            poleId: String,
            source: String = "camera",
            afterAi: Boolean = false,
        ) = "survey/pole-photos/$workOrderId/capture/$poleId?source=$source&afterAi=$afterAi"
    }

    // End-of-route check before "Hoàn tất": poles where the AI disagrees with the engineer.
    data object PolePhotoSummary : Routes {
        override val route = "survey/pole-photos/{workOrderId}/summary"

        fun createRoute(workOrderId: String) = "survey/pole-photos/$workOrderId/summary"
    }

    data object PoleVideoCapture : Routes {
        override val route =
            "survey/pole-videos/{workOrderId}/capture/{poleId}?source={source}&afterAi={afterAi}"

        fun createRoute(
            workOrderId: String,
            poleId: String,
            source: String = "camera",
            afterAi: Boolean = false,
        ) = "survey/pole-videos/$workOrderId/capture/$poleId?source=$source&afterAi=$afterAi"
    }

    data object Map : Routes {
        override val route =
            "map?focusPoleId={focusPoleId}&focusLat={focusLat}&focusLng={focusLng}&isProposed={isProposed}"

        fun createRoute(
            focusPoleId: String? = null,
            focusLat: Double? = null,
            focusLng: Double? = null,
            isProposed: Boolean = false,
        ): String {
            val params = mutableListOf<String>()
            if (!focusPoleId.isNullOrBlank()) params.add("focusPoleId=$focusPoleId")
            if (focusLat != null) params.add("focusLat=$focusLat")
            if (focusLng != null) params.add("focusLng=$focusLng")
            if (isProposed) params.add("isProposed=true")
            return if (params.isEmpty()) "map" else "map?" + params.joinToString("&")
        }
    }

    data object PoleDetail : Routes {
        override val route = "map/pole/{poleId}"

        fun createRoute(poleId: String) = "map/pole/$poleId"
    }

    data object MaintenanceAssetDetail : Routes {
        override val route = "work-order/{workOrderId}/asset/{assetKind}/{assetId}"

        fun createRoute(
            workOrderId: String,
            assetKind: String,
            assetId: String,
        ) = "work-order/$workOrderId/asset/$assetKind/$assetId"
    }

    data object WorkOrderDetail : Routes {
        override val route = "work-order/{workOrderId}?taskKind={taskKind}"

        fun createRoute(
            workOrderId: String,
            taskKind: String? = null,
        ) = if (taskKind == null) "work-order/$workOrderId" else "work-order/$workOrderId?taskKind=$taskKind"
    }

    data object PoleGpsMeasure : Routes {
        override val route = "work-order/{workOrderId}/pole-gps/{poleId}?source={source}"

        fun createRoute(
            workOrderId: String,
            poleId: String,
            source: String? = null,
        ) = "work-order/$workOrderId/pole-gps/$poleId" + (source?.let { "?source=$it" } ?: "")
    }

    data object PoleGpsPdfViewer : Routes {
        override val route = "work-order/{workOrderId}/pole-gps/pdf/{attachmentId}"

        fun createRoute(
            workOrderId: String,
            attachmentId: String,
        ) = "work-order/$workOrderId/pole-gps/pdf/$attachmentId"
    }

    data object Notification : Routes {
        override val route = "notification"
    }

    data object Profile : Routes {
        override val route = "profile"
    }
}
