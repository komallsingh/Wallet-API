package org.example.dto

import kotlinx.serialization.Serializable
import org.example.model.Wallet

@Serializable
data class CreateWalletRequest(
    val ownerId: String,
    val initialBalance: String = "0.00"
)

@Serializable
data class MoneyRequest(
    val amount: String
)

@Serializable
data class WalletResponse(
    val id: String,
    val ownerId: String,
    val balance: String
)

@Serializable
data class ErrorResponse(
    val code: String,
    val message: String
)

fun Wallet.toResponse(): WalletResponse {
    return WalletResponse(
        id = id,
        ownerId = ownerId,
        balance = balance.toPlainString()
    )
}