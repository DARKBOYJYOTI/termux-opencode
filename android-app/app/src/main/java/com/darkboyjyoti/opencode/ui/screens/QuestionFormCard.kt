package com.darkboyjyoti.opencode.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darkboyjyoti.opencode.data.FormField
import com.darkboyjyoti.opencode.data.PendingForm
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

@Composable
fun QuestionFormCard(
    form: PendingForm,
    onSubmit: (JsonObject) -> Unit,
    onCancel: () -> Unit,
    onMinimize: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var expanded by remember(form.id) { mutableStateOf(true) }
    val chevronDeg by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "q_chev",
    )

    // Field values keyed by field.key
    val stringValues = remember(form.id) {
        mutableStateMapOf<String, String>().apply {
            form.fields.forEach { f ->
                if (!f.defaultString.isNullOrBlank()) put(f.key, f.defaultString)
            }
        }
    }
    val customInputs = remember(form.id) { mutableStateMapOf<String, String>() }
    val usingCustom = remember(form.id) { mutableStateMapOf<String, Boolean>() }
    val multiValues = remember(form.id) {
        mutableStateMapOf<String, List<String>>().apply {
            form.fields.forEach { f ->
                if (f.defaultList.isNotEmpty()) put(f.key, f.defaultList)
            }
        }
    }
    val boolValues = remember(form.id) {
        mutableStateMapOf<String, Boolean>().apply {
            form.fields.forEach { f ->
                if (f.defaultBool != null) put(f.key, f.defaultBool)
            }
        }
    }

    fun isFieldVisible(field: FormField): Boolean {
        if (field.hidden) return false
        if (field.whenConditions.isEmpty()) return true
        return field.whenConditions.all { cond ->
            val actual = stringValues[cond.key]
                ?: boolValues[cond.key]?.toString()
                ?: ""
            when (cond.op) {
                "neq" -> actual != cond.value
                else -> actual == cond.value
            }
        }
    }

    val visibleFields = form.fields.filter { isFieldVisible(it) }

    fun canSubmit(): Boolean {
        return visibleFields.all { f ->
            if (!f.required || f.type == "external") return@all true
            when (f.type) {
                "multiselect" -> {
                    val selected = multiValues[f.key].orEmpty()
                    val customText = customInputs[f.key]?.trim().orEmpty()
                    val count = selected.size + (if (customText.isNotEmpty()) 1 else 0)
                    count >= (f.minItems ?: 1).coerceAtLeast(1)
                }
                "boolean" -> boolValues.containsKey(f.key)
                "number", "integer" -> {
                    val v = stringValues[f.key]?.trim().orEmpty()
                    if (f.type == "integer") v.toLongOrNull() != null else v.toDoubleOrNull() != null
                }
                else -> {
                    if (usingCustom[f.key] == true) {
                        !customInputs[f.key].isNullOrBlank()
                    } else {
                        !stringValues[f.key].isNullOrBlank()
                    }
                }
            }
        }
    }

    fun buildAnswerPayload(): JsonObject = buildJsonObject {
        visibleFields.forEach { f ->
            when (f.type) {
                "multiselect" -> {
                    val list = buildList {
                        addAll(multiValues[f.key].orEmpty())
                        val customText = customInputs[f.key]?.trim().orEmpty()
                        if (customText.isNotEmpty() && customText !in this) add(customText)
                    }
                    if (list.isNotEmpty() || f.required) {
                        put(f.key, JsonArray(list.map { JsonPrimitive(it) }))
                    }
                }
                "boolean" -> {
                    boolValues[f.key]?.let { put(f.key, JsonPrimitive(it)) }
                }
                "integer" -> {
                    stringValues[f.key]?.trim()?.toLongOrNull()?.let { put(f.key, JsonPrimitive(it)) }
                }
                "number" -> {
                    stringValues[f.key]?.trim()?.toDoubleOrNull()?.let { put(f.key, JsonPrimitive(it)) }
                }
                "external" -> Unit
                else -> {
                    val finalVal = if (usingCustom[f.key] == true) {
                        customInputs[f.key]?.trim().orEmpty()
                    } else {
                        stringValues[f.key]?.trim().orEmpty()
                    }
                    if (finalVal.isNotEmpty()) {
                        put(f.key, JsonPrimitive(finalVal))
                    }
                }
            }
        }
    }

    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (clickable to minimize modal so user can freely scroll/read chat behind it)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .clickable {
                        if (onMinimize != null) onMinimize() else expanded = !expanded
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = colors.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = form.title.ifBlank { "Question" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!expanded) {
                        Text(
                            text = "Tap to answer (${visibleFields.size} item${if (visibleFields.size == 1) "" else "s"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronDeg),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(140)) + expandVertically(tween(180)),
                exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        visibleFields.forEach { field ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!field.title.isNullOrBlank() && field.title != form.title) {
                                    Text(
                                        text = field.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                }
                                if (!field.description.isNullOrBlank()) {
                                    Text(
                                        text = field.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }

                                when (field.type) {
                                    "multiselect" -> {
                                        Text(
                                            text = "Select one or more",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        val selectedList = multiValues[field.key].orEmpty()
                                        field.options.forEach { opt ->
                                            val isSelected = opt.value in selectedList
                                            OptionSelectionTile(
                                                label = opt.label,
                                                description = opt.description,
                                                selected = isSelected,
                                                isMulti = true,
                                                onClick = {
                                                    val next = if (isSelected) {
                                                        selectedList - opt.value
                                                    } else {
                                                        val max = field.maxItems
                                                        if (max != null && selectedList.size >= max) selectedList
                                                        else selectedList + opt.value
                                                    }
                                                    multiValues[field.key] = next
                                                },
                                            )
                                        }
                                        if (field.custom) {
                                            OutlinedTextField(
                                                value = customInputs[field.key].orEmpty(),
                                                onValueChange = { customInputs[field.key] = it },
                                                placeholder = {
                                                    Text(
                                                        "Or type your own answer...",
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }

                                    "string" -> {
                                        if (field.options.isNotEmpty()) {
                                            val currentVal = stringValues[field.key]
                                            val isCustomActive = usingCustom[field.key] == true
                                            field.options.forEach { opt ->
                                                val isSelected = !isCustomActive && currentVal == opt.value
                                                OptionSelectionTile(
                                                    label = opt.label,
                                                    description = opt.description,
                                                    selected = isSelected,
                                                    isMulti = false,
                                                    onClick = {
                                                        usingCustom[field.key] = false
                                                        stringValues[field.key] = opt.value
                                                    },
                                                )
                                            }
                                            if (field.custom) {
                                                val customFocusRequester = remember(field.key) {
                                                    androidx.compose.ui.focus.FocusRequester()
                                                }
                                                val kbController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                                                LaunchedEffect(isCustomActive) {
                                                    if (isCustomActive) {
                                                        kotlinx.coroutines.delay(90)
                                                        runCatching {
                                                            customFocusRequester.requestFocus()
                                                            kbController?.show()
                                                        }
                                                    } else {
                                                        kbController?.hide()
                                                    }
                                                }
                                                OptionSelectionTile(
                                                    label = "Type your own answer",
                                                    description = null,
                                                    selected = isCustomActive,
                                                    isMulti = false,
                                                    onClick = { usingCustom[field.key] = true },
                                                )
                                                AnimatedVisibility(visible = isCustomActive) {
                                                    OutlinedTextField(
                                                        value = customInputs[field.key].orEmpty(),
                                                        onValueChange = { customInputs[field.key] = it },
                                                        placeholder = {
                                                            Text(
                                                                field.placeholder ?: "Enter custom answer...",
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        },
                                                        singleLine = false,
                                                        maxLines = 3,
                                                        shape = RoundedCornerShape(14.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .focusRequester(customFocusRequester),
                                                    )
                                                }
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = stringValues[field.key].orEmpty(),
                                                onValueChange = { stringValues[field.key] = it },
                                                placeholder = {
                                                    Text(
                                                        field.placeholder ?: "Type your answer...",
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                singleLine = false,
                                                maxLines = 3,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }

                                    "boolean" -> {
                                        val cur = boolValues[field.key]
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            listOf(true to "Yes", false to "No").forEach { (bVal, bLabel) ->
                                                val sel = cur == bVal
                                                Surface(
                                                    color = if (sel) colors.primaryContainer else colors.background,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .border(
                                                            1.dp,
                                                            if (sel) colors.primary else colors.outline,
                                                            RoundedCornerShape(14.dp),
                                                        )
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable { boolValues[field.key] = bVal },
                                                ) {
                                                    Box(
                                                        modifier = Modifier.padding(vertical = 11.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = bLabel,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (sel) colors.primary else colors.onSurface,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    "number", "integer" -> {
                                        OutlinedTextField(
                                            value = stringValues[field.key].orEmpty(),
                                            onValueChange = { stringValues[field.key] = it },
                                            placeholder = {
                                                Text(
                                                    field.placeholder ?: "Enter number...",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = if (field.type == "integer") KeyboardType.Number else KeyboardType.Decimal,
                                            ),
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    "external" -> {
                                        field.url?.takeIf { it.isNotBlank() }?.let { url ->
                                            OutlinedButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    }
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Open link")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Action buttons row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Skip")
                        }
                        Button(
                            onClick = { onSubmit(buildAnswerPayload()) },
                            enabled = canSubmit(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.secondary,
                                contentColor = colors.onSecondary,
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1.4f),
                        ) {
                            Text("Submit")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSelectionTile(
    label: String,
    description: String?,
    selected: Boolean,
    isMulti: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (selected) colors.primaryContainer else colors.background,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.primary else colors.outline,
                shape = RoundedCornerShape(14.dp),
            )
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
                    .clip(if (isMulti) RoundedCornerShape(6.dp) else CircleShape)
                    .background(if (selected) colors.primary else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.6f),
                        shape = if (isMulti) RoundedCornerShape(6.dp) else CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    if (isMulti) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.onSurface,
                )
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
