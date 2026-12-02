package org.example.model

import java.math.BigDecimal

data class Wallet(
    val id: String,
    val ownerId: String,
    val balance: BigDecimal
)