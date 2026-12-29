package spending.tracker.android.presentation.screen.spendings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuBoxScope
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.ui.text.input.KeyboardCapitalization
import spending.tracker.android.R
import spending.tracker.android.domain.model.Category
import spending.tracker.android.domain.model.SubCategory
import spending.tracker.android.presentation.components.DeleteSpendingDialog
import spending.tracker.android.util.formatDateDmYyyy
import spending.tracker.android.util.formatMoney
import spending.tracker.android.util.parseDateDmYyyy
import java.time.LocalDate

private const val MAX_DESCRIPTION_LENGTH = 40

/**
 * Modal-bottom-sheet для добавления или редактирования расхода.
 *
 * В режиме редактирования дату расхода можно выбрать через DatePicker;
 * для нового расхода дату по умолчанию подставляет сервер.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpendingSheet(
    onDismiss: () -> Unit,
    spendingId: Long? = null,
    viewModel: AddSpendingViewModel = koinViewModel(key = "add_spending_$spendingId") {
        parametersOf(spendingId)
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // При каждом открытии sheet в режиме редактирования — загружаем данные заново.
    LaunchedEffect(spendingId) {
        spendingId?.let { viewModel.onEditOpened(it) }
    }

    ModalBottomSheet(
        onDismissRequest = {
            viewModel.reset()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(
                    if (state.isEditMode) R.string.spending_edit_title else R.string.spending_add_title,
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))

            if (state.isInitialLoading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                OutlinedTextField(
                    value = state.amountInput,
                    onValueChange = viewModel::onAmountChange,
                    label = { Text(stringResource(R.string.spending_amount_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))

                CategoryDropdown(
                    categories = state.categories,
                    selectedId = state.selectedCategoryId,
                    onSelect = viewModel::onCategoryChange,
                    onAddNew = viewModel::addCategory,
                )
                Spacer(Modifier.height(8.dp))

                SubCategoryDropdown(
                    subCategories = state.subCategories,
                    selectedId = state.selectedSubCategoryId,
                    onSelect = viewModel::onSubCategoryChange,
                    onAddNew = viewModel::addSubCategory,
                    enabled = state.selectedCategoryId != null,
                )
                Spacer(Modifier.height(8.dp))

                // Поле даты с DatePicker
                state.editingDate?.let {
                    DatePickerField(
                        value = state.dateInput,
                        onValueChange = viewModel::onDateChange,
                    )
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = state.description,
                    onValueChange = { if (it.length <= MAX_DESCRIPTION_LENGTH) viewModel.onDescriptionChange(it) },
                    label = { Text(stringResource(R.string.spending_description_label)) },
                    singleLine = true,
                    supportingText = { Text("${state.description.length}/$MAX_DESCRIPTION_LENGTH") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state.errorMessageRes?.let {
                Text(
                    text = stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Левая часть: кнопка Удалить (только в режиме редактирования)
                if (state.isEditMode) {
                    TextButton(onClick = { showDeleteConfirm = true }) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                // Правая часть: Отмена и Сохранить/Добавить
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        scope.launch { sheetState.hide() }
                        viewModel.reset()
                        onDismiss()
                    }) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = state.canSubmit,
                        onClick = {
                            viewModel.submit {
                                scope.launch { sheetState.hide() }
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            stringResource(
                                when {
                                    state.isSubmitting -> R.string.action_saving
                                    state.isEditMode -> R.string.dialog_save
                                    else -> R.string.action_add
                                }
                            )
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        val categoryName = state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name
            ?: stringResource(R.string.spending_no_category)
        val amountText = state.amountInput.toBigDecimalOrNull()?.let(::formatMoney)
            ?: state.amountInput
        DeleteSpendingDialog(
            categoryName = categoryName,
            amountText = amountText,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteSpending {
                    scope.launch { sheetState.hide() }
                    onDismiss()
                }
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    onAddNew: (String, () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    val selectedName = categories.firstOrNull { it.id == selectedId }?.name ?: ""

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.spending_category_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        DropdownMenuContent(
            expanded = expanded,
            onDismiss = { expanded = false },
        ) {
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        onSelect(category.id)
                        expanded = false
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.category_add_action),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                onClick = {
                    expanded = false
                    showAddDialog = true
                },
            )
        }
    }

    if (showAddDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                newCategoryName = ""
            },
            title = { Text(stringResource(R.string.category_add_title)) },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text(stringResource(R.string.dialog_name_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCategoryName.isNotBlank()) {
                            onAddNew(newCategoryName) {
                                showAddDialog = false
                                newCategoryName = ""
                            }
                        }
                    },
                    enabled = newCategoryName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.action_add))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    newCategoryName = ""
                }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubCategoryDropdown(
    subCategories: List<SubCategory>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    onAddNew: (String, () -> Unit) -> Unit,
    enabled: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newSubCategoryName by remember { mutableStateOf("") }
    val selectedName = subCategories.firstOrNull { it.id == selectedId }?.name ?: ""

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(stringResource(R.string.spending_subcategory_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        DropdownMenuContent(
            expanded = expanded,
            onDismiss = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.spending_subcategory_none)) },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            subCategories.forEach { sub ->
                DropdownMenuItem(
                    text = { Text(sub.name) },
                    onClick = {
                        onSelect(sub.id)
                        expanded = false
                    },
                )
            }
            if (enabled) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.subcategory_add_action),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        showAddDialog = true
                    },
                )
            }
        }
    }

    if (showAddDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                newSubCategoryName = ""
            },
            title = { Text(stringResource(R.string.subcategory_add_title)) },
            text = {
                OutlinedTextField(
                    value = newSubCategoryName,
                    onValueChange = { newSubCategoryName = it },
                    label = { Text(stringResource(R.string.dialog_name_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newSubCategoryName.isNotBlank()) {
                            onAddNew(newSubCategoryName) {
                                showAddDialog = false
                                newSubCategoryName = ""
                            }
                        }
                    },
                    enabled = newSubCategoryName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.action_add))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    newSubCategoryName = ""
                }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExposedDropdownMenuBoxScope.DropdownMenuContent(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        content = content,
    )
}

/**
 * Поле даты с DatePickerDialog.
 * При клике на поле открывается календарь для выбора даты.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(
    value: String,
    onValueChange: (String) -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.spending_date_label)) },
        placeholder = { Text(stringResource(R.string.spending_date_placeholder)) },
        readOnly = true,
        singleLine = true,
        trailingIcon = {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = stringResource(R.string.spending_pick_date),
                modifier = Modifier.clickable { showDatePicker = true },
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showDatePicker = true },
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val selectedDate = LocalDate.ofEpochDay(millis / (24 * 60 * 60 * 1000))
                            onValueChange(formatDateDmYyyy(selectedDate))
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.dialog_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
            content = { DatePicker(state = datePickerState) },
        )
    }
}
