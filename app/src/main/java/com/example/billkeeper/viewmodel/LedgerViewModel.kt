package com.example.billkeeper.viewmodel

import android.content.SharedPreferences
import com.example.billkeeper.diagnostics.HomeReadiness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.CurrentFunds
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.model.CategorySummary
import com.example.billkeeper.data.repository.LedgerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import com.example.billkeeper.data.local.entity.MonthlyBudget

// SQLite LIMIT -1 is the explicit "全部显示" option.
internal const val SHOW_ALL = -1
internal val entryPageSizes = listOf(10, 20, 30, 50, SHOW_ALL)
private const val PAGE_SIZE_KEY = "entries_per_page"

internal data class PageChoice(val size: Int = 20, val number: Int = 1) {
    fun pageCount(total: Int) = if (size == SHOW_ALL || total == 0) 1 else (total - 1) / size + 1
    fun bounded(total: Int) = copy(number = number.coerceIn(1, pageCount(total)))
    val offset: Int get() = if (size == SHOW_ALL) 0 else (number - 1) * size
}

internal data class LedgerPage<T>(
    val monthStart: Long,
    val choice: PageChoice,
    val total: Int,
    val entries: List<T>
)

data class MonthlyUiState(
    val monthLabel: String,
    val billCount: Int,
    val incomeCount: Int,
    val categorySummary: List<CategorySummary>,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val prevMonthExpenseCents: Long
)

data class BudgetProgressUi(
    val category: String,
    val limitCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val progress: Float,
    val isOverBudget: Boolean
)

data class CategoryExpensesUiState(val bills: List<BillItem>) {
    val totalExpenseCents: Long = bills.sumOf { it.amountCents }
    val entryCount: Int get() = bills.size
}

sealed interface DeletedLedgerEntry {
    data class Bill(val item: BillItem) : DeletedLedgerEntry
    data class Income(val item: IncomeItem) : DeletedLedgerEntry
}

data class LedgerSnackbarEvent(
    val message: String,
    val deletedEntry: DeletedLedgerEntry? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val repo: LedgerRepository,
    private val display: SharedPreferences? = null
) : ViewModel() {
    private val homeReadiness = HomeReadiness()
    val allBills: StateFlow<List<BillItem>> = repo.allBills
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allIncomes: StateFlow<List<IncomeItem>> = repo.allIncomes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val categorySummary: Flow<List<CategorySummary>> = repo.categorySummary
    val totalExpense: Flow<Long> = repo.totalExpense
    val totalIncome: Flow<Long> = repo.totalIncome

    private val currentFundsState: StateFlow<CurrentFunds?> = repo.currentFunds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentFunds: StateFlow<Long> = currentFundsState
        .map { it?.amountCents ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val remainingFundsCents: StateFlow<Long> = combine(
        currentFundsState,
        totalIncome,
        totalExpense
    ) { funds, incomeCents, expenseCents ->
        calculateRemainingFunds(funds, incomeCents, expenseCents)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val calendar = Calendar.getInstance()
    private val _selectedYear = MutableStateFlow(calendar.get(Calendar.YEAR))
    private val _selectedMonth = MutableStateFlow(calendar.get(Calendar.MONTH))
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()
    val selectedMonth: StateFlow<Int> = _selectedMonth.asStateFlow()

    val monthLabel: StateFlow<String> = combine(_selectedYear, _selectedMonth) { year, month ->
        "${year}年${month + 1}月"
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "${_selectedYear.value}年${_selectedMonth.value + 1}月"
    )

    private val monthRange: Flow<Pair<Long, Long>> = combine(_selectedYear, _selectedMonth) { year, month ->
        monthRangeMillis(year, month)
    }

    private val selectedBudgetMonth: Flow<Pair<Int, Int>> =
        combine(_selectedYear, _selectedMonth) { year, zeroBasedMonth ->
            year to (zeroBasedMonth + 1)
        }

    val monthlyBudgets: StateFlow<List<MonthlyBudget>> =
        selectedBudgetMonth
            .flatMapLatest { (year, month) ->
                repo.observeBudgetsByMonth(year, month)
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    private val prevMonthRange: Flow<Pair<Long, Long>> = combine(_selectedYear, _selectedMonth) { year, month ->
        val current = YearMonth.of(year, month + 1).minusMonths(1)
        monthRangeMillis(current.year, current.monthValue - 1)
    }

    private val initialPage = PageChoice(
        display?.getInt(PAGE_SIZE_KEY, 20)?.takeIf { it in entryPageSizes } ?: 20
    )
    private val billChoice = MutableStateFlow(initialPage)
    private val incomeChoice = MutableStateFlow(initialPage)

    internal fun setEntryPageSize(size: Int) {
        if (size !in entryPageSizes || size == billChoice.value.size) return
        display?.edit()?.putInt(PAGE_SIZE_KEY, size)?.apply()
        billChoice.value = PageChoice(size)
        incomeChoice.value = PageChoice(size)
    }

    internal fun selectBillPage(number: Int) {
        billChoice.value = billChoice.value.copy(number = number).bounded(monthlyBills.value.total)
    }

    internal fun selectIncomePage(number: Int) {
        incomeChoice.value = incomeChoice.value.copy(number = number).bounded(monthlyIncomes.value.total)
    }

    private fun <T> monthlyPage(
        label: String,
        choice: MutableStateFlow<PageChoice>,
        count: (Long, Long) -> Flow<Int>,
        query: (Long, Long, Int, Int) -> Flow<List<T>>
    ): StateFlow<LedgerPage<T>> = monthRange.flatMapLatest { (start, end) ->
        combine(count(start, end).distinctUntilChanged(), choice) { total, requested ->
            val valid = requested.bounded(total)
            // A deletion may remove the last page. Do not jump back to it on undo.
            if (valid != requested) choice.compareAndSet(requested, valid)
            total to valid
        }.distinctUntilChanged().flatMapLatest { (total, page) ->
            homeReadiness.observe(label, query(start, end, page.size, page.offset))
                .map { LedgerPage(start, page, total, it) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000),
        LedgerPage(0L, initialPage, 0, emptyList()))

    internal val monthlyBills = monthlyPage("支出", billChoice, repo::countBills, repo::billPage)
    internal val monthlyIncomes = monthlyPage("收入", incomeChoice, repo::countIncomes, repo::incomePage)

    fun observeCategoryExpenses(
        category: String,
        year: Int,
        month: Int
    ): Flow<CategoryExpensesUiState> {
        val (start, endExclusive) = monthRangeMillis(year, month - 1)
        return repo.getBillsByCategoryAndMonth(category, start, endExclusive)
            .map(::CategoryExpensesUiState)
            .flowOn(Dispatchers.Default)
    }

    val monthlyCategorySummary: StateFlow<List<CategorySummary>> = monthRange.flatMapLatest { (start, endExclusive) ->
        homeReadiness.observe("分类汇总", repo.getCategorySummaryByMonth(start, endExclusive))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthlyBudgetProgress: StateFlow<List<BudgetProgressUi>> =
        combine(monthlyBudgets, monthlyCategorySummary) { budgets, categorySummary ->
            val spentByCategory = categorySummary.associate {
                it.category to it.totalCents
            }

            budgets.map { budget ->
                val spentCents = spentByCategory[budget.category] ?: 0L
                val remainingCents = budget.limitCents - spentCents
                val progress = if (budget.limitCents > 0L) {
                    spentCents.toFloat() / budget.limitCents
                } else {
                    0f
                }

                BudgetProgressUi(
                    category = budget.category,
                    limitCents = budget.limitCents,
                    spentCents = spentCents,
                    remainingCents = remainingCents,
                    progress = progress,
                    isOverBudget = spentCents > budget.limitCents
                )
            }.sortedByDescending { it.progress }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )


    val monthlyTotalExpense: StateFlow<Long> = monthlyCategorySummary.map { summary ->
        summary.sumOf { it.totalCents }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val monthlyIncomeSummary: StateFlow<List<CategorySummary>> = monthRange.flatMapLatest { (start, endExclusive) ->
        homeReadiness.observe("来源汇总", repo.getIncomeSummaryByMonth(start, endExclusive))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthlyTotalIncome: StateFlow<Long> = monthlyIncomeSummary.map { summary ->
        summary.sumOf { it.totalCents }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val prevMonthTotalExpense: StateFlow<Long> = prevMonthRange.flatMapLatest { (start, endExclusive) ->
        homeReadiness.observe("上月支出", repo.getTotalExpenseByMonth(start, endExclusive))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val monthlyAmounts = combine(
        monthlyTotalExpense,
        monthlyTotalIncome,
        prevMonthTotalExpense
    ) { expense, income, prevExpense ->
        Triple(expense, income, prevExpense)
    }

    val monthlyUiState: StateFlow<MonthlyUiState> = combine(
        monthLabel,
        monthlyBills.map { it.total }.distinctUntilChanged(),
        monthlyCategorySummary,
        monthlyIncomes.map { it.total }.distinctUntilChanged(),
        monthlyAmounts
    ) { label, bills, categorySummary, incomes, amounts ->
        MonthlyUiState(
            monthLabel = label,
            billCount = bills,
            incomeCount = incomes,
            categorySummary = categorySummary,
            totalExpenseCents = amounts.first,
            totalIncomeCents = amounts.second,
            prevMonthExpenseCents = amounts.third
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        MonthlyUiState(
            monthLabel = monthLabel.value,
            billCount = 0,
            incomeCount = 0,
            categorySummary = emptyList(),
            totalExpenseCents = 0L,
            totalIncomeCents = 0L,
            prevMonthExpenseCents = 0L
        )
    )

    private fun selectMonth(month: YearMonth) {
        if (_selectedYear.value == month.year && _selectedMonth.value == month.monthValue - 1) return
        billChoice.value = PageChoice(billChoice.value.size)
        incomeChoice.value = PageChoice(incomeChoice.value.size)
        _selectedYear.value = month.year
        _selectedMonth.value = month.monthValue - 1
    }

    fun goToPreviousMonth() =
        selectMonth(YearMonth.of(_selectedYear.value, _selectedMonth.value + 1).minusMonths(1))

    fun goToNextMonth() =
        selectMonth(YearMonth.of(_selectedYear.value, _selectedMonth.value + 1).plusMonths(1))

    fun jumpToCurrentMonth() = selectMonth(YearMonth.now())

    private val _snackbarEvents = MutableSharedFlow<LedgerSnackbarEvent>()
    val snackbarEvents: SharedFlow<LedgerSnackbarEvent> = _snackbarEvents.asSharedFlow()

    fun updateCurrentFunds(amountCents: Long) {
        viewModelScope.launch {
            try {
                repo.saveCurrentFunds(amountCents)
                _snackbarEvents.emit(LedgerSnackbarEvent("现有资金已更新"))
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("更新失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    fun setBudget(
        category: String,
        limitCents: Long
    ) {
        val year = _selectedYear.value
        val month = _selectedMonth.value + 1

        viewModelScope.launch {
            if (category.isBlank()) {
                _snackbarEvents.emit(
                    LedgerSnackbarEvent("请选择预算分类")
                )
                return@launch
            }

            if (limitCents <= 0L) {
                _snackbarEvents.emit(
                    LedgerSnackbarEvent("预算金额必须大于 0")
                )
                return@launch
            }

            try {
                repo.upsertBudget(
                    MonthlyBudget(
                        year = year,
                        month = month,
                        category = category,
                        limitCents = limitCents
                    )
                )
                _snackbarEvents.emit(
                    LedgerSnackbarEvent("预算已保存")
                )
            } catch (e: Exception) {
                _snackbarEvents.emit(
                    LedgerSnackbarEvent(
                        "预算保存失败：${e.localizedMessage ?: "未知错误"}"
                    )
                )
            }
        }
    }

    fun carryOverBudgets() {
        val target = YearMonth.of(_selectedYear.value, _selectedMonth.value + 1)
        viewModelScope.launch {
            val message = try {
                when (val added = repo.carryOverBudgets(target)) {
                    null -> "上月未设置分类预算"
                    0 -> "本月已设置上月的全部预算分类，金额保持不变"
                    else -> "已沿用上月的 $added 项预算"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "沿用预算失败：${e.localizedMessage ?: "未知错误"}"
            }
            _snackbarEvents.emit(LedgerSnackbarEvent(message))
        }
    }

    fun deleteBudget(category: String) {
        val year = _selectedYear.value
        val month = _selectedMonth.value + 1

        viewModelScope.launch {
            try {
                repo.deleteBudget(
                    year = year,
                    month = month,
                    category = category
                )
                _snackbarEvents.emit(
                    LedgerSnackbarEvent("预算已删除")
                )
            } catch (e: Exception) {
                _snackbarEvents.emit(
                    LedgerSnackbarEvent(
                        "预算删除失败：${e.localizedMessage ?: "未知错误"}"
                    )
                )
            }
        }
    }

    fun addBill(category: String, amountCents: Long, note: String, date: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            try {
                repo.insertBill(BillItem(category = category, amountCents = amountCents, date = date, note = note))
                selectMonth(yearMonthForMillis(date))
                billChoice.value = PageChoice(billChoice.value.size)
                _snackbarEvents.emit(LedgerSnackbarEvent("支出已记录"))
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("添加失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    fun updateBill(bill: BillItem) {
        viewModelScope.launch {
            try {
                repo.updateBill(bill)
                _snackbarEvents.emit(LedgerSnackbarEvent("已更新"))
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("更新失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    fun deleteBill(bill: BillItem) {
        viewModelScope.launch {
            try {
                repo.deleteBill(bill)
                _snackbarEvents.emit(
                    LedgerSnackbarEvent(
                        message = "支出已删除",
                        deletedEntry = DeletedLedgerEntry.Bill(bill)
                    )
                )
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("删除失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    suspend fun getBillById(id: Int) = repo.getBillById(id)

    fun addIncome(source: String, amountCents: Long, note: String, date: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            try {
                repo.insertIncome(IncomeItem(source = source, amountCents = amountCents, date = date, note = note))
                selectMonth(yearMonthForMillis(date))
                incomeChoice.value = PageChoice(incomeChoice.value.size)
                _snackbarEvents.emit(LedgerSnackbarEvent("收入已记录"))
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("添加失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    fun updateIncome(income: IncomeItem) {
        viewModelScope.launch {
            try {
                repo.updateIncome(income)
                _snackbarEvents.emit(LedgerSnackbarEvent("已更新"))
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("更新失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    fun deleteIncome(income: IncomeItem) {
        viewModelScope.launch {
            try {
                repo.deleteIncome(income)
                _snackbarEvents.emit(
                    LedgerSnackbarEvent(
                        message = "收入已删除",
                        deletedEntry = DeletedLedgerEntry.Income(income)
                    )
                )
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("删除失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    fun restoreDeletedEntry(entry: DeletedLedgerEntry) {
        viewModelScope.launch {
            try {
                when (entry) {
                    is DeletedLedgerEntry.Bill -> repo.insertBill(entry.item)
                    is DeletedLedgerEntry.Income -> repo.insertIncome(entry.item)
                }
                _snackbarEvents.emit(LedgerSnackbarEvent("已撤销删除"))
            } catch (e: Exception) {
                _snackbarEvents.emit(LedgerSnackbarEvent("撤销失败：${e.localizedMessage ?: "未知错误"}"))
            }
        }
    }

    suspend fun getIncomeById(id: Int) = repo.getIncomeById(id)
}

class LedgerViewModelFactory(
    private val repo: LedgerRepository,
    private val display: SharedPreferences? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LedgerViewModel::class.java)) {
            return LedgerViewModel(repo, display) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

internal fun monthRangeMillis(
    year: Int,
    zeroBasedMonth: Int,
    zoneId: ZoneId = ZoneId.systemDefault()
): Pair<Long, Long> {
    val month = YearMonth.of(year, zeroBasedMonth + 1)
    val start = month.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endExclusive = month.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    return start to endExclusive
}

internal fun calculateRemainingFunds(
    funds: CurrentFunds?,
    currentIncomeCents: Long,
    currentExpenseCents: Long
): Long = funds?.let {
    it.amountCents + (currentIncomeCents - it.incomeSnapshotCents) -
        (currentExpenseCents - it.expenseSnapshotCents)
} ?: 0L

internal fun yearMonthForMillis(
    timestamp: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): YearMonth = YearMonth.from(Instant.ofEpochMilli(timestamp).atZone(zoneId))
