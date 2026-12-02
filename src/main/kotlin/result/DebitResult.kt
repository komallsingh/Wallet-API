package org.example.result

import org.example.model.Wallet

sealed interface DebitResult {

    data class Success(
        val updatedWallet: Wallet
    ) : DebitResult

    data object InsufficientFunds : DebitResult

    data object WalletNotFound : DebitResult
}

// data object represents a single instance of an outcome
