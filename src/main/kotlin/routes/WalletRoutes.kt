package org.example.routes

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.example.dto.CreateWalletRequest
import org.example.dto.MoneyRequest
import org.example.dto.toResponse
import org.example.service.WalletService
import java.math.BigDecimal

fun Route.walletRoutes(walletService: WalletService) {

    // CREATE WALLET
    post("/wallets") {

        val request = call.receive<CreateWalletRequest>()

        val wallet = walletService.createWallet(
            ownerId = request.ownerId,
            initialBalance = request.initialBalance.toBigDecimal()
        )

        call.respond(
            HttpStatusCode.Created,
            wallet.toResponse()
        )
    }

    // GET WALLET
    get("/wallets/{id}") {

        val id = call.parameters["id"]
            ?: throw IllegalArgumentException("Wallet ID is required")

        val wallet = walletService.getWallet(id)

        call.respond(
            HttpStatusCode.OK,
            wallet.toResponse()
        )
    }

    // CREDIT WALLET
    post("/wallets/{id}/credit") {

        val id = call.parameters["id"]
            ?: throw IllegalArgumentException("Wallet ID is required")

        val request = call.receive<MoneyRequest>()

        val wallet = walletService.credit(
            id = id,
            amount = request.amount.toBigDecimal()
        )

        call.respond(
            HttpStatusCode.OK,
            wallet.toResponse()
        )
    }

    // DEBIT WALLET
    post("/wallets/{id}/debit") {

        val id = call.parameters["id"]
            ?: throw IllegalArgumentException("Wallet ID is required")

        val request = call.receive<MoneyRequest>()

        val wallet = walletService.debit(
            id = id,
            amount = request.amount.toBigDecimal()
        )

        call.respond(
            HttpStatusCode.OK,
            wallet.toResponse()
        )
    }
}