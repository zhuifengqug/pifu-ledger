package com.pifu.ledger.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.pifu.ledger.BuildConfig
import com.pifu.ledger.data.local.SyncConfig
import com.pifu.ledger.domain.model.Category
import com.pifu.ledger.domain.model.CategoryRule
import com.pifu.ledger.domain.model.TransactionType
import com.pifu.ledger.ui.UpdateUiState
import com.pifu.ledger.ui.components.MinimalCard
import com.pifu.ledger.ui.components.SectionHeader
import com.pifu.ledger.ui.theme.AmberWarn
import com.pifu.ledger.ui.theme.IncomeGreen
import com.pifu.ledger.util.CapturePermissionStatus
import com.pifu.ledger.util.OppoKeepAliveHelper
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    permissionStatus: CapturePermissionStatus,
    syncConfig: SyncConfig,
    dirtyCount: Int,
    isSyncing: Boolean,
    updateState: UpdateUiState,
    rules: List<CategoryRule>,
    categories: List<Category>,
    onRefreshPermissions: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onSaveUpdaterConfig: (String, Boolean, String) -> Unit,
    onExportBackup: (android.net.Uri) -> Unit,
    onRestoreBackup: (android.net.Uri) -> Unit,
    onImportCsv: (android.net.Uri) -> Unit,
    onPickScreenshotOcr: (android.net.Uri) -> Unit,
    onSaveAiConfig: (String, String, String, Boolean) -> Unit,
    onTestAiConnection: () -> Unit,
    onSaveServerConfig: (String, String) -> Unit,
    onTestConnection: () -> Unit,
    onSyncNow: () -> Unit,
    onUpdateCapturePrefs: (Boolean, Boolean) -> Unit,
    onAddRule: (String, String, String) -> Unit,
    onToggleRule: (CategoryRule, Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
    onSimulateWeChat: () -> Unit,
    onSimulateBankMerge: () -> Unit,
    onSimulateHuabeiRepay: () -> Unit,
    onSimulateAlipayReview: () -> Unit
) {
    val context = LocalContext.current
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showUpdateAdvanced by remember { mutableStateOf(false) }
    var showCloudSyncSection by remember { mutableStateOf(syncConfig.serverUrl.isNotBlank()) }
    var showRulesExpanded by remember { mutableStateOf(false) }

    var githubRepo by remember(syncConfig.githubUpdateRepo) { mutableStateOf(syncConfig.githubUpdateRepo) }
    var useChinaMirror by remember(syncConfig.useChinaMirror) { mutableStateOf(syncConfig.useChinaMirror) }
    var customUpdateUrl by remember(syncConfig.customUpdateUrl) { mutableStateOf(syncConfig.customUpdateUrl) }
    var aiBaseUrl by remember(syncConfig.aiBaseUrl) { mutableStateOf(syncConfig.aiBaseUrl) }
    var aiApiKey by remember(syncConfig.aiApiKey) { mutableStateOf(syncConfig.aiApiKey) }
    var aiModel by remember(syncConfig.aiModel) { mutableStateOf(syncConfig.aiModel) }
    var aiAutoFallback by remember(syncConfig.aiAutoClassifyFallback) { mutableStateOf(syncConfig.aiAutoClassifyFallback) }
    var serverUrl by remember(syncConfig.serverUrl) { mutableStateOf(syncConfig.serverUrl) }
    var apiToken by remember(syncConfig.apiToken) { mutableStateOf(syncConfig.apiToken) }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onRefreshPermissions() }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportBackup(uri) }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onRestoreBackup(uri) }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCsv(uri) }

    val screenshotLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) onPickScreenshotOcr(uri) }

    val catMap = remember(categories) { categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. In-App Auto Update
        item(key = "updater") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("应用版本与自动更新")
                MinimalCard(contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("蚍蜉记账 v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            val sub = when (updateState) {
                                UpdateUiState.Checking -> "正在检查新版本..."
                                UpdateUiState.UpToDate -> "已是最新版本"
                                is UpdateUiState.Available -> "发现新版本 v${updateState.info.versionName}"
                                is UpdateUiState.Downloading -> "正在下载 v${updateState.info.versionName} (${(updateState.progress * 100).toInt()}%)"
                                is UpdateUiState.ReadyToInstall -> "v${updateState.info.versionName} 已下载，可一键覆盖安装"
                                is UpdateUiState.Error -> updateState.message
                                UpdateUiState.Idle -> "支持 App 内自动检测并覆盖更新（不丢本地账单）"
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        when (updateState) {
                            is UpdateUiState.Available -> Button(onClick = onDownloadUpdate) { Text("下载更新") }
                            is UpdateUiState.ReadyToInstall -> Button(onClick = onInstallUpdate) { Text("立即安装") }
                            is UpdateUiState.Downloading -> Unit
                            else -> OutlinedButton(
                                onClick = onCheckUpdate,
                                enabled = updateState !is UpdateUiState.Checking
                            ) { Text("检查更新") }
                        }
                    }

                    if (updateState is UpdateUiState.Downloading) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { updateState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("国内加速镜像下载（推荐）", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = useChinaMirror,
                            onCheckedChange = {
                                useChinaMirror = it
                                onSaveUpdaterConfig(githubRepo, it, customUpdateUrl)
                            }
                        )
                    }

                    TextButton(
                        onClick = { showUpdateAdvanced = !showUpdateAdvanced },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(if (showUpdateAdvanced) "收起更新源配置" else "自定义更新源（GitHub / 私有链接）", style = MaterialTheme.typography.labelMedium)
                    }
                    AnimatedVisibility(visible = showUpdateAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = githubRepo,
                                onValueChange = { githubRepo = it },
                                label = { Text("GitHub 仓库 (owner/repo)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customUpdateUrl,
                                onValueChange = { customUpdateUrl = it },
                                label = { Text("自定义 version.json 地址（留空走 GitHub）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = { onSaveUpdaterConfig(githubRepo, useChinaMirror, customUpdateUrl) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("保存更新源") }
                        }
                    }
                }
            }
        }

        // 1.5 AI Assistant Config (② Auto-Classify Fallback / ③ Screenshot OCR+AI / ④ Natural-Language Q&A)
        item(key = "ai-config") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("AI 智能助手（自动分类 / 截图识账 / 问账复盘）")
                MinimalCard(contentPadding = 16.dp) {
                    Text(
                        "仅存于手机本地，发送前自动脱敏卡号与余额。留空 Key 时完全静默不打扰。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = aiBaseUrl.contains("api-a6api.asia"),
                            onClick = {
                                aiBaseUrl = "https://api-a6api.asia"
                                aiModel = "deepseek-v4.1-flash-1214"
                            },
                            label = { Text("A6API (ds1214)") }
                        )
                        FilterChip(
                            selected = aiBaseUrl.contains("api.deepseek.com"),
                            onClick = {
                                aiBaseUrl = "https://api.deepseek.com"
                                aiModel = "deepseek-chat"
                            },
                            label = { Text("DeepSeek 官方") }
                        )
                        FilterChip(
                            selected = aiBaseUrl.contains("siliconflow"),
                            onClick = {
                                aiBaseUrl = "https://api.siliconflow.cn"
                                aiModel = "deepseek-ai/DeepSeek-V3"
                            },
                            label = { Text("硅基流动") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = aiBaseUrl,
                            onValueChange = { aiBaseUrl = it },
                            label = { Text("接口地址 (OpenAI 兼容)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = aiModel,
                            onValueChange = { aiModel = it },
                            label = { Text("模型名称") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = aiApiKey,
                            onValueChange = { aiApiKey = it },
                            label = { Text("API Key（仅存本机）") },
                            placeholder = { Text("粘贴 sk-... 密钥") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("未知商户自动 AI 分类与名称清洗", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = aiAutoFallback,
                            onCheckedChange = {
                                aiAutoFallback = it
                                onSaveAiConfig(aiBaseUrl, aiApiKey, aiModel, it)
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSaveAiConfig(aiBaseUrl, aiApiKey, aiModel, aiAutoFallback) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("保存配置") }
                        Button(
                            onClick = {
                                onSaveAiConfig(aiBaseUrl, aiApiKey, aiModel, aiAutoFallback)
                                onTestAiConnection()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("测试连通") }
                    }
                }
            }
        }

        // 2. Local Backup / Restore & Official CSV Import
        item(key = "backup-import") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("本地数据备份、截图识账与账单导入")
                MinimalCard(contentPadding = 16.dp) {
                    Text(
                        "支持系统分享任意支付截图给「蚍蜉记账」自动识账；也可定期导出 JSON 备份或导入微信/支付宝 CSV 补漏。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                exportBackupLauncher.launch("pifu-backup-${LocalDate.now()}.json")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("导出备份") }
                        OutlinedButton(
                            onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("恢复备份") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { screenshotLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("选截图识账") }
                        Button(
                            onClick = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("导入CSV账单") }
                    }
                }
            }
        }

        // 3. OPPO ColorOS Permissions & Keep-Alive
        item(key = "oppo-perms") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("OPPO ColorOS 自动记账与保活")
                MinimalCard(contentPadding = 16.dp) {
                    PermissionRow("系统通知使用权（微信/支付宝/银行App）", permissionStatus.notificationListenerGranted, "去开启") {
                        OppoKeepAliveHelper.openNotificationListenerSettings(context)
                    }
                    PermissionRow("银行动账短信读取权限", permissionStatus.smsGranted, "授权") {
                        smsPermLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
                    }
                    PermissionRow("允许弹出记账快捷通知", permissionStatus.postNotificationGranted, "授权") {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            OppoKeepAliveHelper.openAppDetailsSettings(context)
                        }
                    }
                    PermissionRow("忽略电池优化（防止后台断连）", permissionStatus.batteryOptimizationIgnored, "去开启") {
                        OppoKeepAliveHelper.openIgnoreBatteryOptimization(context)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { OppoKeepAliveHelper.openOppoAutoStartSettings(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("OPPO 自启动/耗电") }
                        OutlinedButton(
                            onClick = onRefreshPermissions,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("刷新状态") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("命中规则直接自动入账", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = syncConfig.autoRecordEnabled,
                            onCheckedChange = { onUpdateCapturePrefs(it, syncConfig.notifyOnAutoRecord) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("自动记账后弹出快捷通知", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = syncConfig.notifyOnAutoRecord,
                            onCheckedChange = { onUpdateCapturePrefs(syncConfig.autoRecordEnabled, it) }
                        )
                    }
                }
            }
        }

        // 4. Built-in Simulator
        item(key = "sim") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("自动记账自测台")
                MinimalCard(contentPadding = 16.dp) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onSimulateWeChat) { Text("微信瑞幸 ¥28.5") }
                        OutlinedButton(onClick = onSimulateBankMerge) { Text("招行短信 ¥28.5（测合并）") }
                        OutlinedButton(onClick = onSimulateHuabeiRepay) { Text("支付宝还花呗 ¥500") }
                        OutlinedButton(onClick = onSimulateAlipayReview) { Text("未知商户 ¥68（待确认）") }
                    }
                }
            }
        }

        // 5. Category Rules (collapsible to keep Settings clean)
        item(key = "rules") {
            MinimalCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRulesExpanded = !showRulesExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("自动分类规则（${rules.size}）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showAddRuleDialog = true }) { Text("+ 新增") }
                        Icon(if (showRulesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                    }
                }
                AnimatedVisibility(visible = showRulesExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rules.forEachIndexed { idx, rule ->
                            if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rule.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${rule.matchPattern} → ${catMap[rule.targetCategoryId]?.name ?: "未分类"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = rule.enabled, onCheckedChange = { onToggleRule(rule, it) })
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Optional Cloud Sync (collapsed by default for pure-local users)
        item(key = "cloud-optional") {
            MinimalCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCloudSyncSection = !showCloudSyncSection },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("进阶：个人服务器同步（可选）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (syncConfig.serverUrl.isBlank()) "当前纯本地运行，暂未连接服务器" else syncConfig.lastSyncMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(if (showCloudSyncSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                AnimatedVisibility(visible = showCloudSyncSection) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text("服务器地址") },
                            placeholder = { Text("http://IP:8765 或 https://...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiToken,
                            onValueChange = { apiToken = it },
                            label = { Text("API Token") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onSaveServerConfig(serverUrl, apiToken)
                                    onTestConnection()
                                },
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f)
                            ) { Text("测试连接") }
                            Button(
                                onClick = {
                                    onSaveServerConfig(serverUrl, apiToken)
                                    onSyncNow()
                                },
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f)
                            ) { Text(if (isSyncing) "同步中..." else "立即同步($dirtyCount)") }
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        AddRuleDialog(
            categories = categories.filter { it.type != TransactionType.ADJUSTMENT },
            onDismiss = { showAddRuleDialog = false },
            onConfirm = { name, pattern, catId ->
                onAddRule(name, pattern, catId)
                showAddRuleDialog = false
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) IncomeGreen else AmberWarn,
            modifier = Modifier.size(18.dp)
        )
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Text("已就绪", style = MaterialTheme.typography.labelSmall, color = IncomeGreen)
        } else {
            TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRuleDialog(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pattern by remember { mutableStateOf("") }
    var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.id ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增自动分类规则") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称") },
                    placeholder = { Text("如：学校食堂") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("关键词（多个用 | 分隔）") },
                    placeholder = { Text("如：一食堂|二食堂|餐饮中心") },
                    singleLine = true
                )
                Text("目标分类", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(10).forEach { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (pattern.isNotBlank() && selectedCatId.isNotBlank()) {
                    onConfirm(name, pattern, selectedCatId)
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
