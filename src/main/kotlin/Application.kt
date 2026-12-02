package org.example

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import org.example.plugins.configureSerialization
import org.example.plugins.configureStatusPages
import org.example.routes.walletRoutes
import org.example.service.WalletService
import io.ktor.server.routing.*

fun main() {
    embeddedServer(
        Netty,
        port = 8080,
        host = "0.0.0.0",
        module = Application::module
    ).start(wait = true)
}

fun Application.module() {

    install(CallLogging)

    configureSerialization()
    configureStatusPages()

    val walletService = WalletService()

    routing {
        walletRoutes(walletService)
    }
}