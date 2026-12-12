package br.org.educacao.mobile.features.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.org.educacao.mobile.core.platformName

@Composable
fun HomeScreen(
    onExploreCatalog: () -> Unit,
    onMyCourses: () -> Unit,
    onCreatorStudio: () -> Unit,
    onPaths: () -> Unit,
    onCertificates: () -> Unit,
    onVerifyCertificate: () -> Unit,
    onTutor: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "LearningJ",
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            text = "Plataforma educacional aberta",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = platformName(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onExploreCatalog,
            modifier = Modifier.padding(top = 24.dp),
        ) {
            Text("Explorar cursos")
        }
        Button(
            onClick = onMyCourses,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text("Meus cursos")
        }
        Button(
            onClick = onCreatorStudio,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text("Creator Studio")
        }
        Button(
            onClick = onPaths,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text("Trilhas")
        }
        Button(
            onClick = onCertificates,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text("Meus certificados")
        }
        Button(
            onClick = onTutor,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text("Tutor")
        }
        Button(
            onClick = onVerifyCertificate,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text("Verificar certificado")
        }
    }
}
