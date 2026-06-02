package com.example.notiontasks.ui

import java.util.UUID

data class UiMessage(
    val id: Long = UUID.randomUUID().mostSignificantBits,
    val message: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null
)
