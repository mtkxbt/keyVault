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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.TextStyle
import com.keyvault.app.model.VaultTab
import com.keyvault.app.ui.components.AnchoredPopover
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
                modifier = Modifier.fillMaxHeight(),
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

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxHeight()
                        .clickable {
                            moreMenuOpen = false
                            onSelectTab(VaultTab.VAULT)
                        }
                        .padding(horizontal = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Seeds",
                            color = if (isSeedsActive) colors.accent else colors.inkMuted,
                            fontSize = 14.sp,
                            fontWeight = if (isSeedsActive) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSeedsActive) colors.accentSoft else colors.surfaceSubtle)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = seedCount.toString(),
                                color = if (isSeedsActive) colors.accent else colors.inkMuted,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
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

            Box {
                val triggerActive = moreMenuOpen || activeTab == VaultTab.SETTINGS
                val triggerInteraction = remember { MutableInteractionSource() }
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

                AnchoredPopover(
                    expanded = moreMenuOpen,
                    onDismissRequest = { moreMenuOpen = false },
                    alignment = Alignment.End,
                    verticalGap = 4.dp,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .padding(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    moreMenuOpen = false
                                    onLock()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.inkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Lock",
                                color = colors.ink,
                                fontSize = 14.sp,
                                maxLines = 1,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onToggleTheme()
                                    moreMenuOpen = false
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = null,
                                tint = colors.inkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (isDark) "Light" else "Dark",
                                color = colors.ink,
                                fontSize = 14.sp,
                                maxLines = 1,
                            )
                        }

                        val settingsActive = activeTab == VaultTab.SETTINGS
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (settingsActive) colors.accentSoft else colors.surface,
                                )
                                .clickable {
                                    moreMenuOpen = false
                                    onSelectTab(VaultTab.SETTINGS)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = if (settingsActive) colors.accent else colors.inkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Settings",
                                color = if (settingsActive) colors.accent else colors.ink,
                                fontSize = 14.sp,
                                fontWeight = if (settingsActive) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}
