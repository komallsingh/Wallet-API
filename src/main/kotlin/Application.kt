package org.example

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.routing.*
import org.example.config.DatabaseFactory
import org.example.config.RedisFactory
import org.example.plugins.configureSerialization
import org.example.plugins.configureStatusPages
import org.example.routes.walletRoutes
import org.example.service.WalletService
import org.example.repository.ExposedWalletRepository
import io.ktor.server.application.ApplicationStopped
import org.example.cache.RedisWalletCache
import org.example.messaging.KafkaWalletEventConsumer
import org.example.messaging.KafkaWalletEventPublisher
import org.example.messaging.OutboxPublisher
import org.example.repository.OutboxRepository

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
    // Redis is optional for application availability
    try {
        RedisFactory.init()
    } catch (exception: Exception) {
        println("Redis initialization failed: ${exception.message}")
    }
    val database = DatabaseFactory.init()
    val dataSource = DatabaseFactory.getDataSource()
    val repository = ExposedWalletRepository(dataSource)
    val walletCache = RedisWalletCache()
    val kafkaPublisher = KafkaWalletEventPublisher()
    val kafkaConsumer = KafkaWalletEventConsumer(dataSource)
    val outboxRepository = OutboxRepository(
        DatabaseFactory.getDataSource()
    )

    val outboxPublisher = OutboxPublisher(
        repository = outboxRepository,
        kafkaPublisher = kafkaPublisher
    )
    val walletService = WalletService(
        repository = repository,
        cache = walletCache
    )
    kafkaConsumer.start()
    outboxPublisher.start()
    routing {
        walletRoutes(walletService)
    }
    environment.monitor.subscribe(ApplicationStopped) {
        outboxPublisher.close()

        kafkaConsumer.close()

        kafkaPublisher.close()

        try {
            RedisFactory.close()
        } catch (exception: Exception) {
            println("Redis shutdown failed: ${exception.message}")
        }

        DatabaseFactory.close()
    }
}