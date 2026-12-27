package com.example.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LightNavyInk
import com.example.ui.theme.LightOutline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.MutedSlate

// Official Google brand multicolor "G" mark geometry colors
private val GoogleBlue = Color(0xFF4285F4)
private val GoogleRed = Color(0xFFEA4335)
private val GoogleYellow = Color(0xFFFBBC05)
private val GoogleGreen = Color(0xFF34A853)

@Composable
fun GoogleGLogo(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val strokeWidth = this.size.minDimension * 0.20f
        val inset = strokeWidth / 2f
        val arcSize = Size(
            width = this.size.width - strokeWidth,
            height = this.size.height - strokeWidth
        )
        val topLeft = Offset(inset, inset)

        drawArc(
            color = GoogleRed,
            startAngle = -140f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawArc(
            color = GoogleYellow,
            startAngle = 140f,
            sweepAngle = 82f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawArc(
            color = GoogleGreen,
            startAngle = 42f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawArc(
            color = GoogleBlue,
            startAngle = -12f,
            sweepAngle = 56f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        drawLine(
            color = GoogleBlue,
            start = Offset(this.size.width * 0.50f, this.size.height * 0.50f),
            end = Offset(this.size.width - inset * 0.35f, this.size.height * 0.50f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun GoogleSignInBrandedButton(
    text: String,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CrispWhite,
            contentColor = LightNavyInk,
            disabledContainerColor = CrispWhite.copy(alpha = 0.72f),
            disabledContentColor = LightNavyInk.copy(alpha = 0.6f)
        ),
        border = BorderStroke(1.dp, LightOutline.copy(alpha = 0.45f)),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = GoogleBlue,
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.size(10.dp))
            Text(
                text = "Connecting Google Account...",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = LightNavyInk
            )
        } else {
            GoogleGLogo(size = 20.dp)
            Spacer(modifier = Modifier.size(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = LightNavyInk
            )
        }
    }
}

@Composable
fun AuthStatusBanner(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isError) LivePulseRed else ElectricBlueBright
    val container = if (isError) LivePulseRed.copy(alpha = 0.16f) else DeepNavy.copy(alpha = 0.90f)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.Info,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = CrispWhite
            )
        }
    }
}

@Composable
fun AuthDividerWithLabel(
    modifier: Modifier = Modifier,
    label: String = "OR"
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = CrispWhite.copy(alpha = 0.16f)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MutedSlate
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = CrispWhite.copy(alpha = 0.16f)
        )
    }
}

@Composable
fun AuthSecurityFooter(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = EmeraldOnline,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Secured by Firebase Auth & Google Credential Manager. Passwords are never stored in this app.",
            style = MaterialTheme.typography.labelSmall,
            color = MutedSlate.copy(alpha = 0.85f)
        )
    }
}

@Composable
fun AuthCreatorFooter(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.fillMaxWidth(0.45f),
            color = CrispWhite.copy(alpha = 0.14f)
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = DeepNavy.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Created by Jahed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CrispWhite.copy(alpha = 0.92f)
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricBlueBright
                )
                Text(
                    text = "Est. 2026",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ElectricBlueBright
                )
            }
        }
    }
}
