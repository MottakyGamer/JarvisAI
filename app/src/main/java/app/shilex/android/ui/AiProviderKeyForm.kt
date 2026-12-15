package app.shilex.android.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.shilex.android.data.AiProvider
import kotlinx.coroutines.launch

@Composable
fun AiProviderKeyForm(provider: AiProvider, onSave: suspend (String) -> String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember(provider) { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    Column {
        Text("Your key is tested with a short request, then encrypted in Android Keystore. It is sent only to ${provider.title} when that provider is used. Provider fees and limits are separate.", style = MaterialTheme.typography.bodyMedium, color = Muted)
        TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.keyUrl))) }) { Text("Get ${provider.title} API key") }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it; problem = null },
            label = { Text("${provider.title} API key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        problem?.let { Spacer(Modifier.height(8.dp)); Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(10.dp))
        Button(enabled = key.isNotBlank() && !checking, onClick = {
            checking = true
            scope.launch { problem = onSave(key.trim()); checking = false }
        }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(if (checking) "Testing ${provider.title}…" else "Test and save key") }
    }
}
