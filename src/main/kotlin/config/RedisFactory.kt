package org.example.config

import io.lettuce.core.RedisClient
import io.lettuce.core.RedisURI
import io.lettuce.core.ClientOptions
import io.lettuce.core.api.StatefulRedisConnection
import io.lettuce.core.api.sync.RedisCommands
import java.time.Duration

object RedisFactory {

    private lateinit var client: RedisClient
    private lateinit var connection: StatefulRedisConnection<String, String>
    private lateinit var commands: RedisCommands<String, String>

    fun init() {

        val redisUri = RedisURI.Builder
            .redis("localhost", 6379)
            .withTimeout(Duration.ofSeconds(2))
            .build()

        client = RedisClient.create(redisUri)

        client.setOptions(
            ClientOptions.builder()
                .disconnectedBehavior(
                    ClientOptions.DisconnectedBehavior.REJECT_COMMANDS
                )
                .build()
        )

        connection = client.connect()
        commands = connection.sync()

        println("Redis connected: ${commands.ping()}")
    }

    fun get(key: String): String? {
        return commands.get(key)
    }

    fun set(key: String, value: String, ttlSeconds: Long) {
        commands.setex(key, ttlSeconds, value)
    }

    fun delete(key: String) {
        commands.del(key)
    }

    fun close() {
        if (::connection.isInitialized) {
            connection.close()
        }

        if (::client.isInitialized) {
            client.shutdown()
        }
    }
}