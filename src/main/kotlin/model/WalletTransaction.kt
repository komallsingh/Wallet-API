package org.example.model

import java.math.BigDecimal

data class WalletTransaction(
    val id: String,
    val walletId: String,
    val amount: BigDecimal,
    val type: TransactionType
)

enum class TransactionType {
    CREDIT,
    DEBIT
}