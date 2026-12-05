package org.example.repository

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestampWithTimeZone

object OutboxEvents : Table("outbox_events") {
    val id = varchar("id", 36)
    val eventType = varchar("event_type", 50)
    val walletId = varchar("wallet_id", 36)
    val payload = text("payload")

    val status = varchar("status", 20)
    val attempts = integer("attempts")

    val nextAttemptAt = timestampWithTimeZone("next_attempt_at")
    val lockedUntil = timestampWithTimeZone("locked_until").nullable()
    val publishedAt = timestampWithTimeZone("published_at").nullable()

    val lastError = text("last_error").nullable()

    val createdAt = timestampWithTimeZone("created_at")

    override val primaryKey = PrimaryKey(id)
}