package com.keyvault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.TextStyle
import com.keyvault.app.model.VaultTab
import com.keyvault.app.ui.components.AnchoredPopover
import com.keyvault.app.ui.components.KeyVaultTooltip
import com.keyvault.app.ui.components.VaultBrandLogo
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.JetBrainsMonoFontFamily
import com.keyvault.app.ui.theme.LocalKeyVaultColors

@Composable
fun VaultHeader(
    activeTab: VaultTab,
    seedCount: Int,
    isDark: Boolean,
    onSelectTab: (VaultTab) -> Unit,
    onToggleTheme: () -> Unit,
    onLock: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    var moreMenuOpen by remember { mutableStateOf(false) }
    val isSeedsActive = activeTab == VaultTab.VAULT
    val isSettingsActive = activeTab == VaultTab.SETTINGS

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .statusBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxHeight()
                    .padding(end = 16.dp),
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(40.dp)
                        .clickable {
                            moreMenuOpen = false
                            onSelectTab(VaultTab.VAULT)
                        },
                ) {
                    VaultBrandLogo(fontSizeSp = 19)
                }

                KeyVaultTooltip(
                    text = "View seeds",
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .fillMaxHeight()
                            .clickable {
                                moreMenuOpen = false
                                onSelectTab(VaultTab.VAULT)
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp),
                        ) {
                            Text(
                                text = "Seeds",
                                color = if (isSeedsActive) colors.accent else colors.inkMuted,
                                fontSize = 14.sp,
                                fontWeight = if (isSeedsActive) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                softWrap = false,
                            )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .widthIn(min = 18.dp)
                                .clip(CircleShape)
                                .background(if (isSeedsActive) colors.accentSoft else colors.surfaceSubtle)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = seedCount.toString(),
                                color = if (isSeedsActive) colors.accent else colors.inkMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }

                        if (isSeedsActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(colors.accent),
                            )
                        }
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxHeight(),
            ) {
                val triggerActive = moreMenuOpen || isSettingsActive
                val triggerInteraction = remember { MutableInteractionSource() }
                KeyVaultTooltip(
                    text = "More options",
                    enabled = !moreMenuOpen,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .pressScale(triggerInteraction)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (triggerActive) colors.accentSoft else colors.surface)
                            .clickable(
                                interactionSource = triggerInteraction,
                                indication = null,
                                onClick = { moreMenuOpen = !moreMenuOpen },
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "More options",
                            tint = if (triggerActive) colors.accent else colors.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                AnchoredPopover(
                    expanded = moreMenuOpen,
                    onDismissRequest = { moreMenuOpen = false },
                    alignment = Alignment.End,
                    verticalGap = 4.dp,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(4.dp),
                    ) {
                        HeaderMenuItem(
                            icon = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            label = if (isDark) "Light mode" else "Dark mode",
                            active = false,
                            onClick = {
                                onToggleTheme()
                                moreMenuOpen = false
                            },
                        )
                        HeaderMenuItem(
                            icon = Icons.Outlined.Settings,
                            label = "Settings",
                            active = isSettingsActive,
                            onClick = {
                                moreMenuOpen = false
                                onSelectTab(VaultTab.SETTINGS)
                            },
                        )
                        HeaderMenuItem(
                            icon = Icons.Outlined.Lock,
                            label = "Lock vault",
                            active = false,
                            onClick = {
                                moreMenuOpen = false
                                onLock()
                            },
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun HeaderMenuItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    KeyVaultTooltip(text = label) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (active) colors.accentSoft else colors.surface)
                .clickable(onClick = onClick),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) colors.accent else colors.inkMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
