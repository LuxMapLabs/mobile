package com.luxmap.core.sync

import retrofit2.HttpException
import java.io.FileNotFoundException
import java.io.IOException

private val UNAVAILABLE_CODES = setOf(401, 408, 429, 502, 503, 504)

fun HttpException.toSyncResult(): SyncOpResult =
    if (code() in UNAVAILABLE_CODES) SyncOpResult.Unavailable else SyncOpResult.RetryLater

fun IOException.toSyncResult(): SyncOpResult =
    if (this is FileNotFoundException) SyncOpResult.RetryLater else SyncOpResult.Unavailable
