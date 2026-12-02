package org.example.service

import org.example.model.Wallet
import org.example.repository.WalletRepository
import java.math.BigDecimal

class WalletService(
    private val repository: WalletRepository
) {

    fun createWallet(
        ownerId: String,
        initialBalance: BigDecimal
    ): Wallet {

        return repository.createWallet(
            ownerId,
            initialBalance
        )
    }

    fun getWallet(id: String): Wallet {

        return repository.getWallet(id)
    }

    fun credit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        return repository.credit(id, amount)
    }

    fun debit(
        id: String,
        amount: BigDecimal
    ): Wallet {

        return repository.debit(id, amount)
    }
}