package com.animeflow.tv.core.companion

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class CompanionQrAndValidationTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `QrCodeGenerator encodes valid BitMatrix for LAN companion URL`() {
        val matrix = QrCodeGenerator.encodeBitMatrix("http://192.168.1.50:8989/rules", sizePx = 200)
        assertThat(matrix.width).isEqualTo(200)
        assertThat(matrix.height).isEqualTo(200)
    }

    @Test
    fun `validateRuleJson accepts valid Level 1-3 rule and rejects incompatible future API level`() {
        val validJson = """
            {"name":"AGE动漫","version":"1.2.0","baseUrl":"https://www.agedm.vip","api":"3"}
        """.trimIndent()
        val parsed = LanCompanionServer.validateRuleJson(validJson, json)
        assertThat(parsed).isNotNull()
        assertThat(parsed!!.name).isEqualTo("AGE动漫")

        val futureJson = """
            {"name":"FutureSource","version":"9.0","baseUrl":"https://future.test","api":"99"}
        """.trimIndent()
        assertThat(LanCompanionServer.validateRuleJson(futureJson, json)).isNull()
    }
}
