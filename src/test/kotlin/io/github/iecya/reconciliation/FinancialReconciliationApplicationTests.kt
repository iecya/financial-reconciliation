package io.github.iecya.reconciliation

import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import kotlin.test.assertEquals

@SpringBootTest
@EnableAutoConfiguration(exclude = [DataSourceAutoConfiguration::class])
class FinancialReconciliationApplicationTests {

	@Test
	fun contextLoads() {
	}

	@Test
	fun `A nice failing test`() {
		assertEquals(1, 2)
	}

}
