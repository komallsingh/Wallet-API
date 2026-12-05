package org.example.repository

import org.example.messaging.OutboxRecord
import java.sql.Connection
import javax.sql.DataSource

class OutboxRepository(
    private val dataSource: DataSource
) {

    fun claimBatch(limit: Int = 20): List<OutboxRecord> {

        val sql = """
            WITH candidates AS (
                SELECT id
                FROM outbox_events
                WHERE
                    (
                        status = 'PENDING'
                        AND next_attempt_at <= now()
                    )
                    OR
                    (
                        status = 'PROCESSING'
                        AND locked_until < now()
                    )
                ORDER BY created_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
            )
            UPDATE outbox_events AS event
            SET
                status = 'PROCESSING',
                attempts = event.attempts + 1,
                locked_until = now() + INTERVAL '30 seconds'
            FROM candidates
            WHERE event.id = candidates.id
            RETURNING event.id, event.payload
        """.trimIndent()

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {
                val records = connection.prepareStatement(sql).use {
                        statement ->

                    statement.setInt(1, limit)

                    statement.executeQuery().use { result ->

                        val output = mutableListOf<OutboxRecord>()

                        while (result.next()) {
                            output.add(
                                OutboxRecord(
                                    id = result.getString("id"),
                                    payload = result.getString("payload")
                                )
                            )
                        }

                        output
                    }
                }

                connection.commit()

                return records

            } catch (exception: Exception) {
                connection.rollback()
                throw exception
            }
        }
    }

    fun markPublished(id: String) {

        val sql = """
            UPDATE outbox_events
            SET
                status = 'PUBLISHED',
                published_at = now(),
                locked_until = NULL,
                last_error = NULL
            WHERE id = ?
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use {
                    statement ->

                statement.setString(1, id)
                statement.executeUpdate()
            }
        }
    }

    fun markFailed(
        id: String,
        error: String
    ) {

        val sql = """
            UPDATE outbox_events
            SET
                status = 'PENDING',
                next_attempt_at = now() + INTERVAL '5 seconds',
                locked_until = NULL,
                last_error = ?
            WHERE id = ?
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use {
                    statement ->

                statement.setString(1, error.take(2000))
                statement.setString(2, id)

                statement.executeUpdate()
            }
        }
    }
}