package org.example.repository

import org.example.model.Wallet
import java.math.BigDecimal

interface WalletRepository {

    fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet

    fun getWallet(id: String): Wallet

    fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet

    fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet
    // New outbox-aware methods.
    // Defaults preserve compatibility with existing test fakes.

    fun creditWithOutbox(
        id: String,
        amount: BigDecimal,
        eventId: String,
        occurredAt: String
    ): Wallet = credit(id, amount)

    fun debitWithOutbox(
        id: String,
        amount: BigDecimal,
        eventId: String,
        occurredAt: String
    ): Wallet = debit(id, amount)
}