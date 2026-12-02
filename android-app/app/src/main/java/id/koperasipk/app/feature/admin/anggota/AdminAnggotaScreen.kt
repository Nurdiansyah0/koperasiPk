package id.koperasipk.app.feature.admin.anggota

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.BrandSlate
import id.koperasipk.app.core.designsystem.ConfirmDialog
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiBottomSheet
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.data.AdminAnggotaDto
import id.koperasipk.app.feature.admin.ui.AdminPaginationFooter
import id.koperasipk.app.feature.admin.ui.AdminSearchField
import id.koperasipk.app.feature.admin.ui.AdminSurfaceCard

@Composable
fun AdminAnggotaScreen(
    viewModel: AdminAnggotaViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AdminAnggotaEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    val deleteTarget = state.deleteTarget
    ConfirmDialog(
        visible = deleteTarget != null,
        title = "Hapus User & Anggota?",
        message = "Hapus akun \"${deleteTarget?.displayName.orEmpty()}\" (@${deleteTarget?.username.orEmpty()}) secara permanen? Tindakan ini tidak dapat dibatalkan.",
        confirmLabel = "Hapus User",
        isDestructive = true,
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminAnggotaEvent.ConfirmDeleteUser) },
        onDismiss = { viewModel.onEvent(AdminAnggotaEvent.DismissDeleteUser) },
    )

    ConfirmDialog(
        visible = state.confirmResetPending,
        title = "Konfirmasi Reset Password?",
        message = "Reset password untuk ${state.resetPasswordForm?.target?.displayName.orEmpty()}? Semua sesi aktif user akan otomatis keluar.",
        confirmLabel = "Ya, Reset Password",
        isDestructive = true,
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminAnggotaEvent.ConfirmResetPassword) },
        onDismiss = { viewModel.onEvent(AdminAnggotaEvent.DismissConfirmReset) },
    )

    state.userForm?.let { form ->
        UserCrudBottomSheet(
            form = form,
            isSubmitting = state.isSubmitting,
            onUpdate = { viewModel.onEvent(AdminAnggotaEvent.UpdateUserForm(it)) },
            onDismiss = { viewModel.onEvent(AdminAnggotaEvent.DismissUserForm) },
            onSubmit = { viewModel.onEvent(AdminAnggotaEvent.SubmitUserForm) },
        )
    }

    val resetForm = state.resetPasswordForm
    if (resetForm != null && !state.confirmResetPending) {
        ResetPasswordBottomSheet(
            form = resetForm,
            isSubmitting = state.isSubmitting,
            onUpdate = { viewModel.onEvent(AdminAnggotaEvent.UpdateResetPasswordForm(it)) },
            onDismiss = { viewModel.onEvent(AdminAnggotaEvent.DismissResetPassword) },
            onRequestConfirm = { viewModel.onEvent(AdminAnggotaEvent.RequestConfirmReset) },
        )
    }

    state.exitForm?.let { exitForm ->
        ExitSettlementBottomSheet(
            form = exitForm,
            isSubmitting = state.isSubmitting,
            onMethodChange = { viewModel.onEvent(AdminAnggotaEvent.UpdateExitMethod(it)) },
            onReasonChange = { viewModel.onEvent(AdminAnggotaEvent.UpdateExitReason(it)) },
            onDismiss = { viewModel.onEvent(AdminAnggotaEvent.DismissExitSettlement) },
            onConfirm = { viewModel.onEvent(AdminAnggotaEvent.ConfirmExitSettlement) },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            KoperasiTopBar(title = "Anggota & User")
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.onEvent(AdminAnggotaEvent.OpenAddOrEditUser(null)) },
                containerColor = BrandNavy,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                text = { Text("Tambah Anggota", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { innerPadding ->
        val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        when {
            state.isLoading && state.items.isEmpty() -> LoadingState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                message = "Memuat daftar anggota...",
            )

            state.errorMessage != null && state.items.isEmpty() -> ErrorState(
                message = state.errorMessage.orEmpty(),
                onRetry = { viewModel.onEvent(AdminAnggotaEvent.Load) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            else -> {
                val filterAllLabel = "Aktif (${state.totalAnggota})"
                val filterDebtLabel = "Berhutang (${state.anggotaBerhutang})"
                val filterSaldoLabel = "Bersaldo (${state.anggotaAktifSaldo})"
                val filterStaffLabel = "Pengurus/Kasir (${state.pengurusKasirCount})"
                val filterKeluarLabel = "Keluar (${state.totalKeluar})"
                val filterOptions = listOf(
                    filterAllLabel,
                    filterDebtLabel,
                    filterSaldoLabel,
                    filterStaffLabel,
                    filterKeluarLabel,
                )
                val selectedFilterLabel = when (state.filterTab) {
                    AnggotaFilterTab.ALL -> filterAllLabel
                    AnggotaFilterTab.BERHUTANG -> filterDebtLabel
                    AnggotaFilterTab.BERSALDO -> filterSaldoLabel
                    AnggotaFilterTab.PENGURUS_KASIR -> filterStaffLabel
                    AnggotaFilterTab.KELUAR -> filterKeluarLabel
                }

                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(AdminAnggotaEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 92.dp + navBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            AnggotaCompactSummaryCard(state = state)
                        }

                        item {
                            AdminSearchField(
                                query = state.searchQuery,
                                onQueryChange = { viewModel.onEvent(AdminAnggotaEvent.SearchChanged(it)) },
                                placeholder = "Cari nama atau username...",
                            )
                        }

                        item {
                            FilterChipBar(
                                options = filterOptions,
                                selected = selectedFilterLabel,
                                onSelect = { selected ->
                                    val nextTab = when {
                                        selected.startsWith("Berhutang") -> AnggotaFilterTab.BERHUTANG
                                        selected.startsWith("Bersaldo") -> AnggotaFilterTab.BERSALDO
                                        selected.startsWith("Pengurus/Kasir") -> AnggotaFilterTab.PENGURUS_KASIR
                                        selected.startsWith("Keluar") -> AnggotaFilterTab.KELUAR
                                        else -> AnggotaFilterTab.ALL
                                    }
                                    viewModel.onEvent(AdminAnggotaEvent.FilterChanged(nextTab))
                                },
                            )
                        }

                        if (state.pagedItems.isEmpty()) {
                            item {
                                EmptyState(
                                    title = "Tidak ada anggota",
                                    description = if (state.searchQuery.isNotBlank() || state.filterTab != AnggotaFilterTab.ALL) {
                                        "Tidak ada anggota yang cocok dengan filter atau pencarian saat ini."
                                    } else {
                                        "Belum ada akun anggota terdaftar."
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                )
                            }
                        } else {
                            items(state.pagedItems, key = { "${it.userId}-${it.anggotaId}" }) { item ->
                                AnggotaItemCard(
                                    item = item,
                                    onEdit = { viewModel.onEvent(AdminAnggotaEvent.OpenAddOrEditUser(item)) },
                                    onResetPassword = { viewModel.onEvent(AdminAnggotaEvent.OpenResetPassword(item)) },
                                    onExitSettlement = { viewModel.onEvent(AdminAnggotaEvent.OpenExitSettlement(item)) },
                                    onDelete = { viewModel.onEvent(AdminAnggotaEvent.RequestDeleteUser(item)) },
                                )
                            }

                            if (state.totalPages > 1) {
                                item {
                                    AdminPaginationFooter(
                                        currentPage = state.currentPage,
                                        totalPages = state.totalPages,
                                        totalItems = state.filteredItems.size,
                                        onPrevPage = { viewModel.onEvent(AdminAnggotaEvent.PageChanged(state.currentPage - 1)) },
                                        onNextPage = { viewModel.onEvent(AdminAnggotaEvent.PageChanged(state.currentPage + 1)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnggotaCompactSummaryCard(
    state: AdminAnggotaUiState,
) {
    AdminSurfaceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "TOTAL ANGGOTA TERDAFTAR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    )
                    Text(
                        text = "${state.totalAnggota} Orang",
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                StatusBadge(
                    text = "${state.pengurusKasirCount} Pengurus/Kasir",
                    variant = BadgeVariant.INFO,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Memiliki Saldo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${state.anggotaAktifSaldo} orang",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = BrandEmeraldDark,
                    )
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(32.dp)
                        .padding(horizontal = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Memiliki Hutang",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${state.anggotaBerhutang} orang",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (state.anggotaBerhutang > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnggotaItemCard(
    item: AdminAnggotaDto,
    onEdit: () -> Unit,
    onResetPassword: () -> Unit,
    onExitSettlement: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val initials = remember(item.displayName) { computeInitials(item.displayName) }
    val roleVariant = when (item.role.lowercase()) {
        "admin", "pengurus" -> BadgeVariant.PURPLE
        "kasir" -> BadgeVariant.INFO
        else -> BadgeVariant.DEFAULT
    }

    AdminSurfaceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(BrandNavy, BrandSlate))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "@${item.username.ifBlank { "-" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StatusBadge(
                            text = if (item.isKeluar) "KELUAR" else item.role.uppercase().ifBlank { "ANGGOTA" },
                            variant = if (item.isKeluar) BadgeVariant.DANGER else roleVariant,
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Aksi akun",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit Profil & Role") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Reset Password") },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onResetPassword()
                            },
                        )
                        if (!item.isKeluar) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Proses Anggota Keluar (Hitung Hak)",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.ExitToApp,
                                        contentDescription = null,
                                        tint = BrandNavy,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onExitSettlement()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Hapus Akun Kosong",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniAmountTile(
                        label = "Saldo",
                        amount = CurrencyFormatter.format(item.saldo),
                        valueColor = if (item.saldo > 0.0) BrandEmeraldDark else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(
                        modifier = Modifier
                            .height(28.dp)
                            .padding(horizontal = 6.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    )
                    MiniAmountTile(
                        label = "Hutang",
                        amount = CurrencyFormatter.format(item.hutang),
                        valueColor = if (item.hutang > 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(
                        modifier = Modifier
                            .height(28.dp)
                            .padding(horizontal = 6.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    )
                    MiniAmountTile(
                        label = "SHU",
                        amount = CurrencyFormatter.format(item.shu),
                        valueColor = if (item.shu > 0.0) BrandNavy else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniAmountTile(
    label: String,
    amount: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun computeInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

@Composable
private fun UserCrudBottomSheet(
    form: UserCrudFormState,
    isSubmitting: Boolean,
    onUpdate: (UserCrudFormState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = if (form.isEditing) "Edit Anggota & User" else "Tambah Anggota / User",
        subtitle = if (form.isEditing) {
            "Perbarui profil, username, atau hak akses akun."
        } else {
            "Buat akun baru untuk anggota, kasir, atau admin koperasi."
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onSubmit,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (form.isEditing) "Simpan Perubahan" else "Buat Akun")
                }
            }
        },
    ) {
        OutlinedTextField(
            value = form.namaLengkap,
            onValueChange = { onUpdate(form.copy(namaLengkap = it)) },
            label = { Text("Nama Lengkap") },
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.username,
            onValueChange = { onUpdate(form.copy(username = it.trim())) },
            label = { Text("Username") },
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.password,
            onValueChange = { onUpdate(form.copy(password = it)) },
            label = {
                Text(if (form.isEditing) "Password Baru (opsional, min. 6)" else "Password (min. 6 karakter)")
            },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Role Akun",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.role == "anggota",
                    onClick = { onUpdate(form.copy(role = "anggota")) },
                    label = { Text("Anggota") },
                )
                FilterChip(
                    selected = form.role == "kasir",
                    onClick = { onUpdate(form.copy(role = "kasir")) },
                    label = { Text("Kasir") },
                )
                FilterChip(
                    selected = form.role == "admin",
                    onClick = { onUpdate(form.copy(role = "admin")) },
                    label = { Text("Admin") },
                )
            }
        }
    }
}

@Composable
private fun ResetPasswordBottomSheet(
    form: ResetPasswordFormState,
    isSubmitting: Boolean,
    onUpdate: (ResetPasswordFormState) -> Unit,
    onDismiss: () -> Unit,
    onRequestConfirm: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = "Reset Password User",
        subtitle = "${form.target.displayName} (@${form.target.username}) • Semua sesi aktif akan keluar.",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onRequestConfirm,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Lanjut Reset")
                }
            }
        },
    ) {
        OutlinedTextField(
            value = form.newPassword,
            onValueChange = { onUpdate(form.copy(newPassword = it)) },
            label = { Text("Password Baru (min. 6 karakter)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = form.confirmPassword,
            onValueChange = { onUpdate(form.copy(confirmPassword = it)) },
            label = { Text("Konfirmasi Password Baru") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ExitSettlementBottomSheet(
    form: ExitSettlementFormState,
    isSubmitting: Boolean,
    onMethodChange: (String) -> Unit,
    onReasonChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val preview = form.preview
    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = "Proses Anggota Keluar",
        subtitle = "${form.target.displayName} (@${form.target.username}) • SHU 10% Pengurus & 30% Cadangan tetap utuh di Koperasi.",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onConfirm,
                    enabled = !isSubmitting && preview?.canProcess == true,
                    modifier = Modifier.weight(1.6f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Cairkan Hak & Nonaktifkan")
                }
            }
        },
    ) {
        if (form.isLoadingPreview || preview == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Menghitung rincian hak & kewajiban...",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SettlementRow("Simpanan Pokok", CurrencyFormatter.format(preview.simpananPokok))
                    SettlementRow("Simpanan Wajib", CurrencyFormatter.format(preview.simpananWajib))
                    SettlementRow("Saldo E-Wallet", CurrencyFormatter.format(preview.saldo))
                    SettlementRow(
                        label = "SHU Anggota (60%)",
                        value = CurrencyFormatter.format(preview.shu),
                        valueColor = BrandEmeraldDark,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    SettlementRow(
                        label = "Total Hak Anggota",
                        value = CurrencyFormatter.format(preview.totalHak),
                        bold = true,
                    )
                    SettlementRow(
                        label = "Dikurangi Sisa Hutang",
                        value = "- ${CurrencyFormatter.format(preview.totalKewajiban)}",
                        valueColor = MaterialTheme.colorScheme.error,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sisa Hak Dicairkan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = CurrencyFormatter.format(preview.pencairanBersih),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandEmeraldDark,
                        )
                    }
                }
            }

            if (preview.blockers.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        preview.blockers.forEach { blocker ->
                            Text(
                                text = "• $blocker",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            if (preview.canProcess) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sumber Kas Pencairan",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = form.metodePencairan == "CASH",
                            onClick = { onMethodChange("CASH") },
                            label = { Text("Tunai Kas (CASH)") },
                        )
                        FilterChip(
                            selected = form.metodePencairan == "BANK",
                            onClick = { onMethodChange("BANK") },
                            label = { Text("Transfer (BANK)") },
                        )
                    }
                }

                OutlinedTextField(
                    value = form.alasan,
                    onValueChange = onReasonChange,
                    label = { Text("Catatan / Alasan Keluar (opsional)") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SettlementRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}
