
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

    post("/wallets") {
        val request = call.receive<CreateWalletRequest>()

        val wallet = walletService.createWallet(
            ownerId = request.ownerId,
            initialBalance = request.initialBalance.toBigDecimal()
        )

        call.respond(HttpStatusCode.Created, wallet.toResponse())
    }

    get("/wallets/{id}") {
        val id = call.parameters["id"]
            ?: throw IllegalArgumentException("Wallet ID is required")

        call.respond(HttpStatusCode.OK, walletService.getWallet(id).toResponse())
    }

    post("/wallets/{id}/credit") {
        val id = call.parameters["id"]
            ?: throw IllegalArgumentException("Wallet ID is required")

        val key = call.request.headers["Idempotency-Key"]
            ?: throw IllegalArgumentException("Idempotency-Key header is required")

        val request = call.receive<MoneyRequest>()

        val wallet = walletService.credit(
            id = id,
            amount = request.amount.toBigDecimal(),
            idempotencyKey = key
        )

        call.respond(HttpStatusCode.OK, wallet.toResponse())
    }

    post("/wallets/{id}/debit") {
        val id = call.parameters["id"]
            ?: throw IllegalArgumentException("Wallet ID is required")

        val key = call.request.headers["Idempotency-Key"]
            ?: throw IllegalArgumentException("Idempotency-Key header is required")

        val request = call.receive<MoneyRequest>()

        val wallet = walletService.debit(
            id = id,
            amount = request.amount.toBigDecimal(),
            idempotencyKey = key
        )

        call.respond(HttpStatusCode.OK, wallet.toResponse())
    }
}
