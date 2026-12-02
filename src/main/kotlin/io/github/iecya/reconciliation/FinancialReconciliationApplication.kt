package io.github.iecya.reconciliation

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class FinancialReconciliationApplication

fun main(args: Array<String>) {
	runApplication<FinancialReconciliationApplication>(*args)
}
