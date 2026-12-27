package com.example.billkeeper.domain.report

import com.example.billkeeper.data.local.dao.PreviousTotals
import com.example.billkeeper.data.local.entity.*
import com.example.billkeeper.data.repository.*
import com.example.billkeeper.viewmodel.shouldOfferMonth
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneId

class MonthlyReportTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val month = YearMonth.of(2024, 2)
    private val start = month.startMillis(zone)
    private val end = month.plusMonths(1).startMillis(zone)
    private val expenses = listOf(
        BillItem(1, "餐饮", 4999, start, "低于门槛"),
        BillItem(2, "娱乐", 5000, end - 1, "台球"),
        BillItem(3, "餐饮", 1, end - 2, "零头"),
        BillItem(4, "不属于本月", 9000, start - 1),
        BillItem(5, "不属于本月", 9000, end)
    )
    private val incomes = listOf(IncomeItem(1, "工资", 10_000, start + 1, "工资备注"))
    private fun build(
        bills: List<BillItem> = expenses, income: List<IncomeItem> = incomes,
        options: MonthlyOptions = MonthlyOptions(), style: String? = "幽默"
    ) = buildMonthlyReport(month, zone, bills, income, listOf(MonthlyBudget(2024, 2, "餐饮", 3500)),
        PreviousTotals(12000, 7000), options, style, end)

    @Test fun fullMonthIncludesBothEdgesAndZeroBalance() {
        val row = requireNotNull(build())
        val facts = row.facts()
        assertEquals(10000L, row.expenseCents)
        assertEquals(10000L, row.incomeCents)
        assertEquals(29, facts.dailySpending.size)
        assertEquals(5001L, facts.dailySpending.last())
        assertEquals(2, facts.daysRecorded)
        assertEquals(345L, facts.average)
        assertEquals(3, facts.expenseCount)
        assertEquals(1, facts.incomeCount)
        assertEquals(5000L, facts.budgets.single().spent)
        assertEquals("娱乐", facts.topExpenses.first().label)
        assertEquals("工资", facts.topIncome!!.label)
        assertEquals(12000L, facts.previousIncome)
        assertEquals("—", percentage(-100, 0))
    }

    @Test fun thresholdIsInclusiveForBothDirectionsNeverChangesTotals() {
        val basic = requireNotNull(build())
        val input = basic.pendingInput!!
        assertTrue(input.contains("2024-02-29 支出 「娱乐」 50元"))
        assertTrue(input.contains("2024-02-01 收入 「工资」 100元"))
        assertFalse(input.contains("49.99元"))
        assertFalse(input.contains("工资备注"))
        assertFalse(input.contains("台球"))
        assertTrue(input.contains("支出分类「餐饮」 50元"))
        val shared = build(options = MonthlyOptions(5000, true))!!
        assertEquals(basic.snapshot, shared.snapshot)
        assertTrue(shared.pendingInput!!.contains("台球"))
        assertTrue(shared.pendingInput!!.contains("工资备注"))
        assertFalse(shared.pendingInput!!.contains("低于门槛"))
        assertFalse(shared.snapshot.contains("工资备注"))
        val all = build(options = MonthlyOptions(0, true))!!
        assertTrue(all.pendingInput!!.contains("低于门槛"))
        assertTrue(all.pendingInput!!.contains("零头"))
        val aggregate = build(options = MonthlyOptions(10001, true))!!
        assertFalse(aggregate.pendingInput!!.contains("2024-02-"))
        assertTrue(aggregate.pendingInput!!.contains("支出100元"))
    }

    @Test fun allEligibleDetailsPreservedWithoutTruncation() {
        val rows = (1..30).map { BillItem(it, "其他", 5000, start + it, "项目$it\n" + "字".repeat(305)) }
        val data = build(rows, emptyList(), MonthlyOptions(5000, true))!!.pendingInput!!
        assertEquals(30, data.lines().count { it.startsWith("2024-02-") })
        assertTrue(data.contains("项目30 " + "字".repeat(305)))
    }

    @Test fun singleDirectionLocalAndEmptyMonths() {
        assertEquals(0L, build(bills = emptyList())!!.expenseCents)
        assertEquals(0L, build(income = emptyList())!!.incomeCents)
        assertNull(build(emptyList(), emptyList()))
        assertNull(build(listOf(BillItem(1, "空", 0, start)), emptyList()))
        assertNull(build(style = null)!!.pendingInput)
        assertNull(build(style = null)!!.aiStyle)
    }

    @Test fun offerIsPerPreviousCalendarMonthIncludingJanuaryAndClockRollback() {
        val jan = YearMonth.of(2027, 1)
        assertTrue(shouldOfferMonth(jan, null))
        assertTrue(shouldOfferMonth(jan, "2026-11"))
        assertFalse(shouldOfferMonth(jan, "2026-12"))
        assertFalse(shouldOfferMonth(jan, "2027-01"))
        assertTrue(shouldOfferMonth(jan.plusMonths(1), "2026-12"))
    }

    @Test fun monthlyClientUsesDedicatedPromptAndKeepsThirdParagraph() {
        val config = AiConfig(true, "https://example.org", "test", "幽默", false)
        val req = Json.parseToJsonElement(chatRequest(config, "明细", monthly = true)).jsonObject
        val prompt = req["messages"]!!.jsonArray.first().jsonObject["content"]!!.jsonPrimitive.content
        assertEquals(monthlySystemPrompt("幽默"), prompt)
        assertNotEquals(monthlySystemPrompt("专业客观"), prompt)
        val output = "收支。第一段。\n\n消费。\n\n建议。"
        val response = """{"choices":[{"finish_reason":"stop","message":{"content":${JsonPrimitive(output)}}}]}"""
        assertEquals(output, parseAiText(response, monthly = true))
        assertEquals(prompt, aiTrace("月度报告", config, 22, true, "test-key", "输入", output, output, true).prompt)
    }
}
