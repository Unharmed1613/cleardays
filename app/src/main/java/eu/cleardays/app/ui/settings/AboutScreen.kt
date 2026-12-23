package eu.cleardays.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.cleardays.app.BuildConfig
import eu.cleardays.app.R
import eu.cleardays.app.ui.SectionHeading
import eu.cleardays.app.ui.Subscreen
import eu.cleardays.app.ui.theme.clearColors

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Subscreen(title = stringResource(R.string.about), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 24.dp),
        ) {
            Paragraph(stringResource(R.string.version, BuildConfig.VERSION_NAME))
            SectionHeading(stringResource(R.string.privacy))
            Paragraph(stringResource(R.string.privacy_text))
            SectionHeading(stringResource(R.string.license))
            Paragraph(stringResource(R.string.license_text))
            Paragraph(stringResource(R.string.symbols_license))
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = clearColors.body,
    )
}
