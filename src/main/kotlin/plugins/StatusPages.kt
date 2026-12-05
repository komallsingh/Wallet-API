package org.example.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import org.example.dto.ErrorResponse
import org.example.service.InsufficientFundsException
import org.example.service.WalletNotFoundException
import org.example.service.IdempotencyConflictException

fun Application.configureStatusPages() {

    install(StatusPages) {

        exception<WalletNotFoundException> { call, _ ->

            call.respond(
                HttpStatusCode.NotFound,
                ErrorResponse(
                    code = "WALLET_NOT_FOUND",
                    message = "Wallet does not exist"
                )
            )
        }

        exception<InsufficientFundsException> { call, _ ->

            call.respond(
                HttpStatusCode.Conflict,
                ErrorResponse(
                    code = "INSUFFICIENT_FUNDS",
                    message = "Insufficient wallet balance"
                )
            )
        }

        exception<IllegalArgumentException> { call, _ ->

            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    code = "INVALID_REQUEST",
                    message = "Invalid request or amount"
                )
            )
        }

        exception<ContentTransformationException> { call, _ ->

            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    code = "INVALID_BODY",
                    message = "Request body is missing or invalid"
                )
            )
        }

        exception<Throwable> { call, cause ->

            call.application.log.error(
                "Unhandled application error",
                cause
            )

            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(
                    code = "INTERNAL_SERVER_ERROR",
                    message = "An unexpected error occurred"
                )
            )
        }
        exception<IdempotencyConflictException> { call, _ ->
            call.respond(
                HttpStatusCode.Conflict,
                ErrorResponse(
                    code = "IDEMPOTENCY_KEY_REUSED",
                    message = "This idempotency key was already used with a different request"
                )
            )
        }
    }
}