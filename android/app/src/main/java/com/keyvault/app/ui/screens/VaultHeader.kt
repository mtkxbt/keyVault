package com.keyvault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.model.VaultTab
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
    val isSeedsActive = activeTab == VaultTab.VAULT
    val isSettingsActive = activeTab == VaultTab.SETTINGS
    val seedsInteraction = remember { MutableInteractionSource() }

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
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(40.dp)
                        .clickable { onSelectTab(VaultTab.VAULT) },
                ) {
                    VaultBrandLogo(fontSizeSp = 19)
                }

                KeyVaultTooltip(text = "View seeds") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .pressScale(seedsInteraction)
                            .clip(CircleShape)
                            .background(if (isSeedsActive) colors.accentSoft else Color.Transparent)
                            .clickable(
                                interactionSource = seedsInteraction,
                                indication = null,
                                onClick = { onSelectTab(VaultTab.VAULT) },
                            )
                            .padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = "Seeds",
                            color = if (isSeedsActive) colors.accent else colors.inkMuted,
                            fontSize = 14.sp,
                            fontWeight = if (isSeedsActive) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .widthIn(min = 20.dp)
                                .clip(CircleShape)
                                .background(if (isSeedsActive) colors.surface else colors.surfaceSubtle)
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
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HeaderActionButton(
                    icon = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    label = if (isDark) "Light mode" else "Dark mode",
                    active = false,
                    onClick = onToggleTheme,
                )
                HeaderActionButton(
                    icon = Icons.Outlined.Settings,
                    label = "Settings",
                    active = isSettingsActive,
                    onClick = { onSelectTab(VaultTab.SETTINGS) },
                )
                HeaderActionButton(
                    icon = Icons.Outlined.Lock,
                    label = "Lock vault",
                    active = false,
                    onClick = onLock,
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun HeaderActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    KeyVaultTooltip(text = label) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .pressScale(interactionSource)
                .clip(RoundedCornerShape(8.dp))
                .background(if (active) colors.accentSoft else colors.surface)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) colors.accent else colors.inkMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
