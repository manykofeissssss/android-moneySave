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
    onOpenReminderSettings: () -> Unit,
    onOpenDailyReport: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    updateFrequencyLabel: String,
    onOpenUpdateSettings: () -> Unit,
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
                title = "记账提醒",
                description = "设置每日提醒时间与通知权限",
                icon = Icons.Outlined.Notifications,
                onClick = onOpenReminderSettings
            )
            FeatureDivider()
            FeatureRow(
                title = "每日简报",
                description = "设置本地或 AI 简报，预览与回看报告",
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
