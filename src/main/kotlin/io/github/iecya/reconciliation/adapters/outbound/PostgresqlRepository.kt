package io.github.iecya.reconciliation.adapters.outbound

import io.github.iecya.reconciliation.domain.ConcurrencyViolationException
import io.github.iecya.reconciliation.domain.FinancialTransactionNotFoundException
import io.github.iecya.reconciliation.domain.FinancialTransactionIdentityConflictException
import io.github.iecya.reconciliation.domain.InvalidSourceRecordException
import io.github.iecya.reconciliation.domain.InvalidTransactionReferenceException
import io.github.iecya.reconciliation.domain.InvalidTransactionVersionException
import io.github.iecya.reconciliation.domain.MissingSourceRecordException
import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.ReportTransaction
import io.github.iecya.reconciliation.domain.ReportTransactionRepository
import io.github.iecya.reconciliation.domain.Transaction
import io.github.iecya.reconciliation.domain.TransactionNotFoundException
import io.github.iecya.reconciliation.domain.TransactionRepository
import io.github.iecya.reconciliation.domain.TransactionStatus
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

private val INSERT_FINANCIAL_TRANSACTION_SQL = """
    INSERT INTO financial_transactions (financial_transaction_id, transaction_reference)
    VALUES (?, ?)
    ON CONFLICT DO NOTHING
""".trimIndent()

private val FINANCIAL_TRANSACTION_PAIR_EXISTS_SQL = """
    SELECT EXISTS (
        SELECT 1
        FROM financial_transactions
        WHERE financial_transaction_id = ? AND transaction_reference = ?
    )
""".trimIndent()

private val INSERT_FINANCIAL_TRANSACTION_VERSION_SQL = """
    INSERT INTO financial_transaction_versions (
        financial_transaction_id, 
        version,
        transaction_status,
        shop_record_status,
        shop_record_amount,
        shop_record_transaction_date,
        pp_record_status,
        pp_record_amount,
        pp_record_transaction_date
    )
    VALUES (?, ?, CAST(? AS financial_transaction_status), CAST(? AS record_transaction_status), ?, ?, CAST(? AS record_transaction_status), ?, ?)   
""".trimIndent()

private val SELECT_LATEST_FINANCIAL_TRANSACTION_SQL = """
    SELECT ft.transaction_reference, ftv.*
    FROM financial_transaction_versions ftv
    JOIN financial_transactions ft ON ft.financial_transaction_id = ftv.financial_transaction_id
    WHERE ft.transaction_reference = ?
    ORDER BY ftv.version DESC
    LIMIT 1
""".trimIndent()

private val SELECT_FINANCIAL_TRANSACTION_VERSION_SQL = """
    SELECT ft.transaction_reference, ftv.* 
    FROM financial_transaction_versions ftv
    JOIN financial_transactions ft ON ft.financial_transaction_id = ftv.financial_transaction_id
    WHERE ft.transaction_reference = ?
    AND ftv.version = ?
""".trimIndent()

private val SELECT_REPORT_TRANSACTIONS_SQL = """
    WITH latest_versions AS (
        SELECT DISTINCT ON (ftv.financial_transaction_id)
            ft.transaction_reference,
            COALESCE(
                ftv.shop_record_transaction_date,
                ftv.pp_record_transaction_date
            ) AS transaction_date,
            ftv.created_at,
            ftv.transaction_status,
            ftv.shop_record_status,
            ftv.shop_record_amount,
            ftv.pp_record_status,
            ftv.pp_record_amount,
            ftv.created_at
        FROM financial_transaction_versions ftv
        JOIN financial_transactions ft
            ON ft.financial_transaction_id = ftv.financial_transaction_id
        ORDER BY ftv.financial_transaction_id, ftv.version DESC
    )
    SELECT *
    FROM latest_versions
    WHERE transaction_date BETWEEN ? AND ?;
""".trimIndent()

class PostgresqlRepository(private val dataSource: DataSource): TransactionRepository, ReportTransactionRepository {
    override fun loadTransaction(transactionReference: String): Transaction {
        dataSource.connection.use { connection ->
            connection.prepareStatement(SELECT_LATEST_FINANCIAL_TRANSACTION_SQL).use { statement ->
                statement.setString(1, transactionReference)
                statement.executeQuery().use { resultSet ->
                    if (!resultSet.next()) throw TransactionNotFoundException(transactionReference)
                    return this.resultSetToTransaction(resultSet)
                }
            }

        }
    }

    override fun loadTransactionVersion(transactionReference: String, version: Int): Transaction {
        dataSource.connection.use { connection ->
            connection.prepareStatement(SELECT_FINANCIAL_TRANSACTION_VERSION_SQL).use { statement ->
                statement.setString(1, transactionReference)
                statement.setInt(2, version)
                statement.executeQuery().use { resultSet ->
                    if (!resultSet.next()) throw TransactionNotFoundException(transactionReference)
                    return this.resultSetToTransaction(resultSet)
                }
            }
        }
    }

    override fun saveTransactions(transactions: List<Transaction>) {
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            transactions.forEach { transaction ->
                try {
                    connection.prepareStatement(INSERT_FINANCIAL_TRANSACTION_SQL).use { statement ->
                        statement.setObject(1, transaction.financialTransactionId)
                        statement.setString(2, transaction.transactionReference)
                        statement.executeUpdate()
                    }
                    val pairExists = connection.prepareStatement(FINANCIAL_TRANSACTION_PAIR_EXISTS_SQL).use { statement ->
                        statement.setObject(1, transaction.financialTransactionId)
                        statement.setString(2, transaction.transactionReference)
                        statement.executeQuery().use { resultSet ->
                            resultSet.next() && resultSet.getBoolean(1)
                        }
                    }
                    if (!pairExists) {
                        throw FinancialTransactionIdentityConflictException(
                            transaction.financialTransactionId,
                            transaction.transactionReference
                        )
                    }
                    connection.prepareStatement(INSERT_FINANCIAL_TRANSACTION_VERSION_SQL).use { statement ->
                        this.transactionToVersionSQL(transaction, statement)
                        statement.executeUpdate()
                    }
                } catch (e: Exception) {
                    connection.rollback()
                    if (e is FinancialTransactionIdentityConflictException) throw e
                    e.message?.let { message ->
                        when {
                            message.contains("financial_transaction_version_pk") -> throw ConcurrencyViolationException(transaction)
                            message.contains("financial_transaction_id_fk") -> throw FinancialTransactionNotFoundException(transaction.financialTransactionId)
                            message.contains("chk_financial_transaction_version") -> throw InvalidTransactionVersionException(transaction)
                            message.contains("chk_shop_record") -> throw InvalidSourceRecordException("SHOP", transaction)
                            message.contains("chk_pp_record") -> throw InvalidSourceRecordException("PP", transaction)
                            message.contains("financial_transactions_transaction_reference_check") -> throw InvalidTransactionReferenceException(transaction)
                            message.contains("chk_at_least_one_source_record") -> throw MissingSourceRecordException(transaction)
                            else -> throw e
                        }
                    } ?: throw e
                }
            }
            connection.commit()
        }
    }

    override fun loadReportTransactions(startDate: LocalDate, endDate: LocalDate): List<ReportTransaction> {
        val reportTransactions = mutableListOf<ReportTransaction>()
        dataSource.connection.use { connection ->
            connection.prepareStatement(SELECT_REPORT_TRANSACTIONS_SQL).use { statement ->
                statement.setObject(1, startDate)
                statement.setObject(2, endDate)
                statement.executeQuery().use { resultSet ->
                    while (resultSet.next()) {
                        reportTransactions.add(resultSetToReportTransaction(resultSet))
                    }
                }
            }
        }
        return reportTransactions.toList()
    }

    private fun resultSetToReportTransaction(resultSet: ResultSet): ReportTransaction = ReportTransaction(
        transactionReference = resultSet.getString("transaction_reference"),
        transactionDate = resultSet.getObject("transaction_date", LocalDate::class.java),
        lastReconciledAt = resultSet.getObject("created_at", OffsetDateTime::class.java).toInstant(),
        transactionStatus = TransactionStatus.valueOf(resultSet.getString("transaction_status")),
        shopRecordStatus = resultSet.getString("shop_record_status")?.let { RecordTransactionStatus.valueOf(it) },
        shopRecordAmount = resultSet.getObject("shop_record_amount", Long::class.javaObjectType),
        ppRecordStatus = resultSet.getString("pp_record_status")?.let { RecordTransactionStatus.valueOf(it) },
        ppRecordAmount = resultSet.getObject("pp_record_amount", Long::class.javaObjectType),
    )

    private fun resultSetToTransaction(resultSet: ResultSet): Transaction = Transaction(
        financialTransactionId = UUID.fromString(resultSet.getString("financial_transaction_id")),
        transactionReference = resultSet.getString("transaction_reference"),
        transactionStatus = TransactionStatus.valueOf(resultSet.getString("transaction_status")),
        shopRecordStatus = resultSet.getString("shop_record_status")?.let { RecordTransactionStatus.valueOf(it) },
        shopRecordAmount = resultSet.getObject("shop_record_amount", Long::class.javaObjectType),
        shopRecordTransactionDate = resultSet.getObject("shop_record_transaction_date", LocalDate::class.java),
        ppRecordStatus = resultSet.getString("pp_record_status")?.let { RecordTransactionStatus.valueOf(it) },
        ppRecordAmount = resultSet.getObject("pp_record_amount", Long::class.javaObjectType),
        ppRecordTransactionDate = resultSet.getObject("pp_record_transaction_date", LocalDate::class.java),
        version = resultSet.getInt("version")
    )

    private fun setLongOrNull(value: Long?, index: Int, statement: PreparedStatement) {
        value?.let { statement.setLong(index, it) } ?: statement.setNull(index, Types.BIGINT)
    }

    private fun transactionToVersionSQL(transaction: Transaction, statement: PreparedStatement) {
        statement.setObject(1, transaction.financialTransactionId)
        statement.setInt(2, transaction.version)
        statement.setString(3, transaction.transactionStatus.name)
        statement.setString(4, transaction.shopRecordStatus?.name)
        setLongOrNull(transaction.shopRecordAmount, 5, statement)
        statement.setObject(6, transaction.shopRecordTransactionDate)
        statement.setString(7, transaction.ppRecordStatus?.name)
        setLongOrNull(transaction.ppRecordAmount, 8, statement)
        statement.setObject(9, transaction.ppRecordTransactionDate)
    }
}
