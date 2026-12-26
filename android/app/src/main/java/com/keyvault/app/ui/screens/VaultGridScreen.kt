package com.keyvault.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.Bip39Engine
import com.keyvault.app.crypto.DerivedWalletAddresses
import com.keyvault.app.model.SeedPhraseSecret
import com.keyvault.app.model.VaultSecret
import com.keyvault.app.ui.components.KeyVaultTooltip
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.InterFontFamily
import com.keyvault.app.ui.theme.JetBrainsMonoFontFamily
import com.keyvault.app.ui.theme.KeyVaultSpacing
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.launch

@Composable
fun VaultGridScreen(
    allSeedsCount: Int,
    filteredSeeds: List<SeedPhraseSecret>,
    searchQuery: String,
    deriveAddresses: (SeedPhraseSecret) -> DerivedWalletAddresses?,
    onSearchChange: (String) -> Unit,
    onAddSeed: () -> Unit,
    onSelectSecret: (VaultSecret) -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showBackToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 2 || gridState.firstVisibleItemScrollOffset > 240 }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val horizontalPadding = when {
            maxWidth >= 1024.dp -> KeyVaultSpacing.gutterDesktop
            maxWidth >= 640.dp -> KeyVaultSpacing.gutterTablet
            else -> KeyVaultSpacing.gutterMobile
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 1440.dp)
                .fillMaxSize()
                .padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = KeyVaultSpacing.pageYTop,
                    bottom = KeyVaultSpacing.pageYBottom,
                ),
        ) {
            // Search & Add Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KeyVaultSpacing.row),
                modifier = Modifier.fillMaxWidth(),
            ) {
                var searchFocused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(
                            1.dp,
                            if (searchFocused) colors.focusRing else colors.borderHairline,
                            CircleShape,
                        )
                        .padding(start = 14.dp, end = if (searchQuery.isNotEmpty()) 6.dp else 16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(10.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search seeds...",
                                color = colors.inkMuted.copy(alpha = 0.7f),
                                fontSize = 15.sp,
                                letterSpacing = (-0.21).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                            cursorBrush = SolidColor(colors.focusRing),
                            textStyle = TextStyle(
                                color = colors.ink,
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                letterSpacing = (-0.21).sp,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { searchFocused = it.isFocused },
                        )
                    }

                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChange("") },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = colors.inkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                val addInteraction = remember { MutableInteractionSource() }
                KeyVaultTooltip(text = "Add Seed") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .pressScale(addInteraction)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .border(1.dp, colors.accentBorder, CircleShape)
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                onClick = onAddSeed,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add Seed",
                            tint = colors.onAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (allSeedsCount == 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "Vault is empty",
                        color = colors.inkMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (filteredSeeds.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "No matching entries.",
                        color = colors.inkMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Spacer(Modifier.height(KeyVaultSpacing.section))
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val columns = when {
                        maxWidth >= 1024.dp -> 4
                        maxWidth >= 768.dp -> 3
                        maxWidth >= 640.dp -> 2
                        else -> 1
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(KeyVaultSpacing.gridGap),
                        verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.gridGap),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filteredSeeds, key = { it.id }) { item ->
                            val addresses = remember(item) { deriveAddresses(item) }
                            val cardInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = { onSelectSecret(item) },
                                interactionSource = cardInteraction,
                                shape = RoundedCornerShape(18.dp),
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.borderHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .pressScale(cardInteraction),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                        .padding(KeyVaultSpacing.card),
                                ) {
                                    Text(
                                        text = item.title,
                                        color = colors.ink,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.37).sp,
                                        lineHeight = 23.5.sp,
                                    )

                                    Spacer(Modifier.height(12.dp))

                                    if (addresses != null) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = Bip39Engine.shortenAddress(addresses.ethAddress),
                                                color = colors.inkMuted,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = Bip39Engine.shortenAddress(addresses.btcAddress),
                                                    color = colors.inkMuted,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 6.dp),
                                                )
                                                Text(
                                                    text = "${item.wordCount} Words",
                                                    color = colors.inkMuted,
                                                    style = TextStyle(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 11.sp,
                                                        lineHeight = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    maxLines = 1,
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
        }

        AnimatedVisibility(
            visible = showBackToTop,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) {
            val topInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    scope.launch { gridState.animateScrollToItem(0) }
                },
                interactionSource = topInteraction,
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderHairline),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(40.dp)
                    .pressScale(topInteraction),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowUpward,
                        contentDescription = "Back to top",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
