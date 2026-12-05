package org.example.config

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.sql.Database

object DatabaseFactory {

    private lateinit var dataSource: HikariDataSource

    fun init(): Database {

        val config = HikariConfig().apply {

            jdbcUrl = "jdbc:postgresql://localhost:5433/postgres"
            driverClassName = "org.postgresql.Driver"

            username = "postgres"
            password = "dev"

            maximumPoolSize = 10
            minimumIdle = 2

            validate()
        }
        dataSource = HikariDataSource(config)

        // Apply database migrations
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()

        // Connect Exposed to the same datasource
        return Database.connect(dataSource)
    }

    fun close() {
        if (::dataSource.isInitialized) {
            dataSource.close()
        }
    }
    fun getDataSource(): HikariDataSource {
        check(::dataSource.isInitialized) {
            "Database has not been initialized"
        }

        return dataSource
    }
}