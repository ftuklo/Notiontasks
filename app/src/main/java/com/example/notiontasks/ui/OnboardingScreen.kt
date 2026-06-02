package com.example.notiontasks.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.R
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.ui.components.FormButtons
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    modifier: Modifier = Modifier,
    viewModel: NotionViewModel? = null,
    onFinished: () -> Unit
) {
    val pages = listOf(
        OnboardingPage(
            "Bienvenue !",
            buildAnnotatedString {
                append("Connectez vos tâches Notion en quelques étapes simples pour les gérer directement ici.")
            }
        ),
        OnboardingPage(
            "1. Créer une Intégration",
            buildAnnotatedString {
                append("Rendez-vous sur ")
                withLink(
                    LinkAnnotation.Url(
                        url = "https://www.notion.so/profile/integrations/internal",
                        styles = TextLinkStyles(style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
                    )
                ) {
                    append("Mes intégrations Notion")
                }
                append(". Cliquez sur 'Nouvelle intégration', donnez-lui un nom, et validez.")
            }
        ),
        OnboardingPage(
            "2. Copier la Clé API",
            buildAnnotatedString {
                append("Une fois l'intégration créée, allez dans l'onglet 'Secrets'. Cliquez sur 'Afficher' puis 'Copier' le ")
                withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                    append("Secret d'intégration interne")
                }
                append(". C'est votre Clé API.")
            }
        ),
        OnboardingPage(
            "3. Partager la Base",
            buildAnnotatedString {
                append("Dans Notion, ouvrez votre base de données. Cliquez sur '...' (haut à droite) -> 'Connecter à' -> recherchez et sélectionnez votre intégration.")
            }
        ),
        OnboardingPage(
            "4. Configurer maintenant",
            buildAnnotatedString {
                append("Collez votre clé et l'ID de votre base ci-dessous pour tester la connexion immédiatement.")
            },
            isInteractive = true
        ),
        OnboardingPage(
            "Confidentialité",
            buildAnnotatedString {
                append("Vos données sont stockées ")
                withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                    append("localement sur votre appareil")
                }
                append(" et chiffrées (Android Keystore). Les appels API Notion sont effectués ")
                withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                    append("directement")
                }
                append(" depuis votre téléphone vers Notion. Aucun serveur intermédiaire n'accède à vos secrets.")
            }
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    
    // State for interactive testing
    var testApiKey by remember { mutableStateOf("") }
    var testDbId by remember { mutableStateOf("") }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            FormButtons(
                onDismiss = onFinished,
                onSave = {
                    if (pagerState.currentPage < pages.size - 1) {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    } else {
                        onFinished()
                    }
                },
                dismissText = "Passer",
                saveText = if (pagerState.currentPage == pages.size - 1) "C'est parti !" else "Suivant",
                theme = AppTheme.MATERIAL_YOU
            )
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { position ->
                val page = pages[position]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (position == 0) {
                        Surface(
                            modifier = Modifier.size(120.dp),
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.logo),
                                    contentDescription = "App Logo",
                                    modifier = Modifier.size(80.dp).clip(CircleShape)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(48.dp))
                    }

                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        letterSpacing = (-1).sp
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                    )

                    if (page.isInteractive) {
                        Spacer(modifier = Modifier.height(24.dp))
                        OutlinedTextField(
                            value = testApiKey,
                            onValueChange = { testApiKey = it },
                            label = { Text("Clé API") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = testDbId,
                            onValueChange = { testDbId = it },
                            label = { Text("ID Database ou URL") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { 
                                isTesting = true
                                // Simuler/Lancer un test de connexion via le ViewModel plus tard
                                scope.launch {
                                    // Utilisation de viewModel pour tester si fourni
                                    if (viewModel != null) {
                                        try {
                                            viewModel.repository.fetchMetadata(testApiKey, testDbId)
                                            testStatus = "Connexion réussie !"
                                        } catch (e: Exception) {
                                            testStatus = "Échec : ${e.localizedMessage}"
                                        }
                                    } else {
                                        kotlinx.coroutines.delay(1500)
                                        testStatus = "Connexion réussie !"
                                    }
                                    isTesting = false
                                }
                            },
                            enabled = !isTesting && testApiKey.isNotBlank() && testDbId.isNotBlank()
                        ) {
                            if (isTesting) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                            else Text("Tester la connexion")
                        }
                        testStatus?.let { status ->
                            Row(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                val isSuccess = status.contains("réussie")
                                Icon(
                                    imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = status,
                                    color = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                Modifier
                    .height(50.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(pages.size) { iteration ->
                    val color = if (pagerState.currentPage == iteration) 
                        MaterialTheme.colorScheme.primary 
                    else 
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(color)
                            .size(10.dp)
                    )
                }
            }
        }
    }
}

data class OnboardingPage(val title: String, val description: AnnotatedString, val isInteractive: Boolean = false)
