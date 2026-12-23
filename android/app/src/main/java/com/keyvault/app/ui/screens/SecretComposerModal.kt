package com.keyvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.Bip39Engine
import com.keyvault.app.model.SeedPhraseSecret
import com.keyvault.app.model.VaultSecret
import com.keyvault.app.ui.components.AnimatedModalDialog
import com.keyvault.app.ui.components.ErrorAlertBox
import com.keyvault.app.ui.components.PrimaryPillButton
import com.keyvault.app.ui.components.SecondaryPillButton
import com.keyvault.app.ui.components.WalletAddressesCard
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.InterFontFamily
import com.keyvault.app.ui.theme.JetBrainsMonoFontFamily
import com.keyvault.app.ui.theme.KeyVaultRadius
import com.keyvault.app.ui.theme.LocalKeyVaultColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecretComposerModal(
    editingSecret: VaultSecret?,
    bip39: Bip39Engine,
    isSaving: Boolean,
    onCopySensitive: (String) -> Unit,
    onSaveSeed: (
        existing: VaultSecret?,
        title: String,
        words: List<String>,
        checksumValid: Boolean,
        passphrase: String,
        derivationHint: String,
    ) -> Unit,
    onCancel: () -> Unit,
    onUserInteraction: () -> Unit = {},
) {
    val colors = LocalKeyVaultColors.current
    val initialSeed = editingSecret as? SeedPhraseSecret

    var title by remember(editingSecret?.id) {
        mutableStateOf(editingSecret?.title.orEmpty())
    }
    var wordCount by remember(editingSecret?.id) {
        mutableIntStateOf(initialSeed?.wordCount ?: 12)
    }
    val initialPhrase = remember(editingSecret?.id) {
        initialSeed?.words?.joinToString(" ").orEmpty()
    }
    var mnemonicField by remember(editingSecret?.id) {
        mutableStateOf(
            TextFieldValue(
                text = initialPhrase,
                selection = TextRange(initialPhrase.length),
            ),
        )
    }
    var passphrase by remember(editingSecret?.id) {
        mutableStateOf(initialSeed?.passphrase.orEmpty())
    }
    var derivationHint by remember(editingSecret?.id) {
        mutableStateOf(initialSeed?.derivationHint ?: "m/84'/0'/0'")
    }
    var formError by remember(editingSecret?.id) { mutableStateOf<String?>(null) }

    val mnemonicInput = mnemonicField.text
    val parsedWords = remember(mnemonicInput) { bip39.splitMnemonicWords(mnemonicInput) }
    val checksumValid = remember(mnemonicInput) { bip39.validateBip39Mnemonic(mnemonicInput) }

    val lastTypedWord = remember(mnemonicInput, parsedWords) {
        if (mnemonicInput.isEmpty() || mnemonicInput.endsWith(" ")) {
            ""
        } else {
            parsedWords.lastOrNull().orEmpty()
        }
    }

    val wordSuggestions = remember(lastTypedWord) {
        if (lastTypedWord.isEmpty() || bip39.isValidBip39Word(lastTypedWord)) {
            emptyList()
        } else {
            bip39.searchBip39Words(lastTypedWord, limit = 6)
        }
    }

    val derivedAddresses = remember(mnemonicInput, passphrase, derivationHint) {
        bip39.deriveWalletAddresses(
            phrase = mnemonicInput,
            passphrase = passphrase,
            derivationHint = derivationHint,
        )
    }

    fun setMnemonicText(nextText: String) {
        mnemonicField = TextFieldValue(
            text = nextText,
            selection = TextRange(nextText.length),
        )
    }

    fun applySuggestion(word: String) {
        val tokens = bip39.splitMnemonicWords(mnemonicInput).toMutableList()
        if (tokens.isEmpty()) {
            setMnemonicText("$word ")
        } else {
            tokens[tokens.lastIndex] = word
            setMnemonicText("${tokens.joinToString(" ")} ")
        }
    }

    fun handleSubmit() {
        formError = null
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            formError = "Provide a descriptive label for this vault entry."
            return
        }
        val words = bip39.splitMnemonicWords(mnemonicInput)
        if (words.size != 12 && words.size != 24) {
            formError = "Seed phrase must contain exactly 12 or 24 BIP39 words."
            return
        }
        val invalidWords = words.filter { !bip39.isValidBip39Word(it) }
        if (invalidWords.isNotEmpty()) {
            formError =
                "Unknown BIP39 word(s): ${invalidWords.take(3).joinToString(", ")}. Check spelling."
            return
        }
        val isValid = bip39.validateBip39Mnemonic(words.joinToString(" "))
        if (!isValid) {
            formError = "BIP39 checksum failed. Verify word order before saving."
            return
        }
        onSaveSeed(editingSecret, cleanTitle, words, isValid, passphrase, derivationHint.trim())
    }

    AnimatedModalDialog(
        onDismissRequest = { if (!isSaving) onCancel() },
        maxWidth = 672.dp,
        useDialogWindow = false,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderHairline),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (editingSecret != null) "Edit Seed Phrase" else "New Seed Phrase",
                        color = colors.ink,
                        fontSize = 17.sp,
                        lineHeight = 23.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.37).sp,
                    )
                    val closeInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale(closeInteraction)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                onClick = { if (!isSaving) onCancel() },
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = colors.inkMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Name + Word Count + Generate row
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isWide = maxWidth >= 500.dp
                    if (isWide) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SeedNameInput(
                                value = title,
                                onValueChange = {
                                    title = it
                                    onUserInteraction()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            WordCountAndGenerateControls(
                                wordCount = wordCount,
                                onSelectWordCount = { wordCount = it },
                                onGenerate = {
                                    setMnemonicText(bip39.generateBip39Mnemonic(wordCount))
                                    passphrase = ""
                                    derivationHint = "m/84'/0'/0'"
                                    formError = null
                                },
                            )
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SeedNameInput(
                                value = title,
                                onValueChange = {
                                    title = it
                                    onUserInteraction()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                WordCountSegmentedToggle(
                                    wordCount = wordCount,
                                    onSelectWordCount = { wordCount = it },
                                )
                                GenerateSeedPillButton(
                                    onClick = {
                                        setMnemonicText(bip39.generateBip39Mnemonic(wordCount))
                                        passphrase = ""
                                        derivationHint = "m/84'/0'/0'"
                                        formError = null
                                    },
                                )
                            }
                        }
                    }
                }

                // Mnemonic input + BIP39 matches + checksum status
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    var textareaFocused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp)
                            .clip(KeyVaultRadius.TextareaShape)
                            .background(colors.surface)
                            .border(
                                width = 1.dp,
                                color = if (textareaFocused) colors.focusRing else colors.borderHairline,
                                shape = KeyVaultRadius.TextareaShape,
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                    ) {
                        if (mnemonicInput.isEmpty()) {
                            Text(
                                text = "Mnemonic Words (space separated)",
                                color = colors.inkMuted.copy(alpha = 0.75f),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                            )
                        }
                        BasicTextField(
                            value = mnemonicField,
                            onValueChange = {
                                mnemonicField = it
                                onUserInteraction()
                            },
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                            cursorBrush = SolidColor(colors.focusRing),
                            textStyle = TextStyle(
                                color = colors.ink,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 22.75.sp,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 100.dp)
                                .onFocusChanged { textareaFocused = it.isFocused },
                        )
                    }

                    if (wordSuggestions.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = "BIP39 matches:",
                                    color = colors.inkMuted,
                                    fontSize = 12.sp,
                                )
                            }
                            wordSuggestions.forEach { suggestion ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.surfaceSubtle)
                                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                                        .clickable { applySuggestion(suggestion) }
                                        .padding(horizontal = 10.dp),
                                ) {
                                    Text(
                                        text = suggestion,
                                        color = colors.accent,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (parsedWords.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            ) {
                                Icon(
                                    imageVector = if (checksumValid) {
                                        Icons.Outlined.CheckCircle
                                    } else {
                                        Icons.Outlined.WarningAmber
                                    },
                                    contentDescription = null,
                                    tint = if (checksumValid) colors.accent else colors.warning,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (checksumValid) {
                                        "Valid BIP39 & SHA-256"
                                    } else {
                                        "Checksum incomplete or invalid"
                                    },
                                    color = if (checksumValid) colors.accent else colors.warning,
                                    fontSize = 12.sp,
                                    fontWeight = if (checksumValid) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f))
                        }

                        Text(
                            text = "${parsedWords.size} / $wordCount words",
                            color = colors.inkMuted,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                    }
                }

                if (derivedAddresses != null) {
                    WalletAddressesCard(
                        addresses = derivedAddresses,
                        masked = false,
                        onCopyAddress = onCopySensitive,
                    )
                }

                if (formError != null) {
                    ErrorAlertBox(message = formError!!)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SecondaryPillButton(
                        label = "Cancel",
                        onClick = onCancel,
                        enabled = !isSaving,
                        height = 44.dp,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryPillButton(
                        label = "Save",
                        onClick = ::handleSubmit,
                        enabled = !isSaving,
                        isBusy = isSaving,
                        height = 44.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeedNameInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKeyVaultColors.current
    var focused by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .height(44.dp)
            .clip(KeyVaultRadius.InputShape)
            .background(colors.surface)
            .border(
                width = 1.dp,
                color = if (focused) colors.focusRing else colors.borderHairline,
                shape = KeyVaultRadius.InputShape,
            )
            .padding(horizontal = 14.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = "Name",
                color = colors.inkMuted.copy(alpha = 0.75f),
                fontSize = 15.sp,
                maxLines = 1,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            cursorBrush = SolidColor(colors.focusRing),
            textStyle = TextStyle(
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

@Composable
private fun WordCountAndGenerateControls(
    wordCount: Int,
    onSelectWordCount: (Int) -> Unit,
    onGenerate: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WordCountSegmentedToggle(
            wordCount = wordCount,
            onSelectWordCount = onSelectWordCount,
        )
        GenerateSeedPillButton(onClick = onGenerate)
    }
}

@Composable
private fun WordCountSegmentedToggle(
    wordCount: Int,
    onSelectWordCount: (Int) -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.borderHairline, CircleShape)
            .padding(4.dp),
    ) {
        listOf(12, 24).forEach { count ->
            val selected = wordCount == count
            val segInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(36.dp)
                    .pressScale(segInteraction)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentSoft else colors.surface)
                    .clickable(
                        interactionSource = segInteraction,
                        indication = null,
                        onClick = { onSelectWordCount(count) },
                    )
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = "$count Words",
                    color = if (selected) colors.accent else colors.inkMuted,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }
    }
}

@Composable
private fun GenerateSeedPillButton(onClick: () -> Unit) {
    val colors = LocalKeyVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accentSoft,
            contentColor = colors.accent,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier
            .height(38.dp)
            .pressScale(interactionSource),
    ) {
        Text(
            text = "Generate",
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
