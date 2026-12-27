package com.example.billkeeper.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.BugReport
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.diagnostics.LogMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel

@Composable
fun MoreFeaturesScreen(
    onOpenLedgerSearch: () -> Unit,
    onOpenLedgerTrend: () -> Unit,
    onOpenDailyLedger: () -> Unit,
    onOpenRecurringEntries: () -> Unit,
    onOpenDefaultNotes: () -> Unit,
    onOpenReminderSettings: () -> Unit,
    onOpenDailyReport: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    updateFrequencyLabel: String,
    onOpenUpdateSettings: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onOpenCurrentFunds: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LedgerPanel {
            FeatureHeading("查询与统计")
            FeatureRow(
                title = "账单搜索",
                description = "跨月查找备注、分类和金额",
                icon = Icons.Outlined.Search,
                onClick = onOpenLedgerSearch
            )
            FeatureDivider()
            FeatureRow(
                title = "单日账单查询",
                description = "按日期查看收支和结余",
                icon = Icons.Outlined.CalendarMonth,
                onClick = onOpenDailyLedger
            )
            FeatureDivider()
            FeatureRow(
                title = "收支趋势",
                description = "对比近半年或一年的收支变化",
                icon = Icons.AutoMirrored.Outlined.ShowChart,
                onClick = onOpenLedgerTrend
            )
        }
        LedgerPanel {
            FeatureHeading("账本管理")
            FeatureRow(
                title = "周期记账",
                description = "每周或每月自动记一笔",
                icon = Icons.Outlined.Repeat,
                onClick = onOpenRecurringEntries
            )
            FeatureDivider()
            FeatureRow(
                title = "现有资金",
                description = "查看或调整资金余额",
                icon = Icons.Outlined.AccountBalanceWallet,
                onClick = onOpenCurrentFunds
            )
        }
        LedgerPanel {
            FeatureHeading("偏好设置")
            FeatureRow(
                title = "默认备注",
                description = "为支出分类和收入来源分别设置备注",
                icon = Icons.Outlined.EditNote,
                onClick = onOpenDefaultNotes
            )
            FeatureDivider()
            FeatureRow(
                title = "记账提醒",
                description = "设置每日提醒时间与通知权限",
                icon = Icons.Outlined.Notifications,
                onClick = onOpenReminderSettings
            )
            FeatureDivider()
            FeatureRow(
                title = "简报推送",
                description = "设置每日简报推送，查看往日与月度报告",
                icon = Icons.Outlined.Description,
                onClick = onOpenDailyReport
            )
            FeatureDivider()
            FeatureRow(
                title = "外观设置",
                description = "自定义主题色与背景",
                icon = Icons.Outlined.Palette,
                onClick = onOpenAppearanceSettings
            )
            FeatureDivider()
            FeatureRow(
                title = "版本更新",
                description = updateFrequencyLabel,
                icon = Icons.Outlined.SystemUpdate,
                onClick = onOpenUpdateSettings
            )
            FeatureDivider()
            FeatureRow(
                title = "改进建议",
                description = "分享你的想法，帮助我们改进",
                icon = Icons.Outlined.RateReview,
                onClick = onOpenFeedback
            )
            if (DebugLog.mode.collectAsStateWithLifecycle().value != LogMode.OFF) {
                FeatureDivider()
                FeatureRow("开发者工具", "运行日志与 AI 调试", Icons.Outlined.BugReport, onOpenDeveloper)
            }
        }
    }
}

@Composable
private fun FeatureHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 2.dp)
    )
}

@Composable
private fun FeatureDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
internal fun FeatureRow(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LedgerIcon(icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
