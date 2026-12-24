package com.myapp.tadu

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapp.tadu.navigation.Screen
import com.myapp.tadu.navigation.screenInBottom
import com.myapp.tadu.ui.theme.LocalDynamicColors
import java.time.LocalDate

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun BottomBar(
    currentScreen: Screen,
    currentRoute: String,
    today: LocalDate,
    onRouteSelected: (String) -> Unit,
) {
    if (currentScreen is Screen.BottomScreen.Today ||
        currentScreen is Screen.BottomScreen.Inbox ||
        currentScreen is Screen.BottomScreen.Search) {

        // Modern Navigation Bar with glassmorphism effect
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                // Glassmorphism background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.15f),
                                    Color.White.copy(alpha = 0.05f)
                                )
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.3f),
                                    Color.White.copy(alpha = 0.1f)
                                )
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                )

                // Navigation items
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    screenInBottom.forEach { item ->
                        val isSelected = currentRoute == item.bRoute
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 1.1f else 1f,
                            animationSpec = tween(300),
                            label = "scale"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .scale(scale)
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    if (currentRoute != item.bRoute) {
                                        onRouteSelected(item.bRoute)
                                    }
                                }
                                .then(
                                    if (isSelected) {
                                        Modifier.background(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    LocalDynamicColors.current.niceColor.copy(alpha = 0.2f),
                                                    Color.Transparent
                                                ),
                                                radius = 60f
                                            ),
                                            shape = RoundedCornerShape(20.dp)
                                        )
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Icon with animated container
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .then(
                                            if (isSelected) {
                                                Modifier.background(
                                                    LocalDynamicColors.current.niceColor,
                                                    CircleShape
                                                )
                                            } else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val icon = remember(item, isSelected, today) {
                                        if (isSelected) item.selectedIcon(today) else item.unselectedIcon(today)
                                    }
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = item.bTitle,
                                        tint = if (isSelected) {
                                            LocalDynamicColors.current.onAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                // Label with animated color
                                Text(
                                    text = item.bTitle,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) {
                                        LocalDynamicColors.current.accentText
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}