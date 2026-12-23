package io.github.iecya.reconciliation.adapters.outbound

import io.github.iecya.reconciliation.domain.ConcurrencyViolationException
import io.github.iecya.reconciliation.domain.FinancialTransactionNotFoundException
import io.github.iecya.reconciliation.domain.FinancialTransactionIdentityConflictException
import io.github.iecya.reconciliation.domain.InvalidSourceRecordException
import io.github.iecya.reconciliation.domain.InvalidTransactionReferenceException
import io.github.iecya.reconciliation.domain.InvalidTransactionVersionException
import io.github.iecya.reconciliation.domain.MissingSourceRecordException
import io.github.iecya.reconciliation.domain.RecordTransactionStatus
import io.github.iecya.reconciliation.domain.Transaction
import io.github.iecya.reconciliation.domain.TransactionNotFoundException
import io.github.iecya.reconciliation.domain.TransactionRepository
import io.github.iecya.reconciliation.domain.TransactionStatus
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.time.LocalDate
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

class PostgresqlRepository(private val dataSource: DataSource): TransactionRepository {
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
        TODO("Not yet implemented")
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
                    connection.commit()
                } catch (e: Exception) {
                    connection.rollback()
                    println(e.message)
                    if (e is FinancialTransactionIdentityConflictException) throw e
                    with(e.message!!) {
                        when {
                            contains("financial_transaction_version_pk") -> throw ConcurrencyViolationException(transaction)
                            contains("financial_transaction_id_fk") -> throw FinancialTransactionNotFoundException(transaction.financialTransactionId)
                            contains("chk_financial_transaction_version") -> throw InvalidTransactionVersionException(transaction)
                            contains("chk_shop_record") -> throw InvalidSourceRecordException("SHOP", transaction)
                            contains("chk_pp_record") -> throw InvalidSourceRecordException("PP", transaction)
                            contains("financial_transactions_transaction_reference_check") -> throw InvalidTransactionReferenceException(transaction)
                            contains("chk_at_least_one_source_record") -> throw MissingSourceRecordException(transaction)
                        }
                    }
                }
            }
        }
    }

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
