package org.example.messaging

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import java.util.Properties
import java.util.concurrent.TimeUnit

class KafkaWalletEventPublisher : WalletEventPublisher {

    private val producer: KafkaProducer<String, String>

    companion object {
        private const val TOPIC = "wallet-events"
    }

    init {
        val properties = Properties()

        properties["bootstrap.servers"] = "localhost:29092"

        properties["key.serializer"] =
            "org.apache.kafka.common.serialization.StringSerializer"

        properties["value.serializer"] =
            "org.apache.kafka.common.serialization.StringSerializer"

        properties["acks"] = "all"
        properties["enable.idempotence"] = "true"
        properties["retries"] = "10"
        properties["max.block.ms"] = "3000"
        properties["request.timeout.ms"] = "3000"
        properties["delivery.timeout.ms"] = "8000"

        producer = KafkaProducer(properties)
    }

    override fun publish(event: WalletEvent) {

        val message = Json.encodeToString(event)

        val record = ProducerRecord(
            TOPIC,
            event.walletId,
            message
        )

        producer.send(record).get(10, TimeUnit.SECONDS)

        println("Kafka event published: ${event.eventType}")
    }

    fun close() {
        producer.close()
    }
}