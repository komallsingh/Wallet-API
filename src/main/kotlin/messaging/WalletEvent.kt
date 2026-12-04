package org.example.messaging

import kotlinx.serialization.Serializable

@Serializable
data class WalletEvent(
    val eventId: String,
    val eventType: String,
    val walletId: String,
    val amount: String,
    val balanceAfter: String,
    val occurredAt: String
)