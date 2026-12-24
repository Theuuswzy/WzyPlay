package com.wzyplay.store.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.AppEntry
import com.wzyplay.store.platform.AiProvider
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.WzyAiClient
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

private data class ChatTurn(
    val isUser: Boolean,
    val text: String,
    val apps: List<AppEntry> = emptyList(),
)

private data class OnDeviceModelSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val ramInfo: String,
    val fileName: String,
    val downloadUrl: String,
    val recommended: Boolean = false,
)

private val OnDeviceModels = listOf(
    OnDeviceModelSpec(
        id = "phi4_mini",
        name = "Phi-4 mini",
        subtitle = "O mais capaz para respostas detalhadas offline.",
        ramInfo = "3,9 GB • para celulares com 12 GB+",
        fileName = "phi-4-mini.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Phi-4-mini-instruct/resolve/main/phi4_q8_ekv1280.task",
        recommended = true,
    ),
    OnDeviceModelSpec(
        id = "smollm2_360m",
        name = "SmolLM2 360M",
        subtitle = "O mais leve. Rápido em qualquer celular para perguntas simples.",
        ramInfo = "374 MB • para celulares com 3 GB+",
        fileName = "smollm2-360m.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/SmolLM2-360M-Instruct/resolve/main/smollm2-360m-instruct_q8_ekv1280.task",
    ),
    OnDeviceModelSpec(
        id = "qwen3_06b",
        name = "Qwen3 0.6B",
        subtitle = "Rápido e capaz. Melhor equilíbrio para a maioria dos celulares.",
        ramInfo = "614 MB • para celulares com 4 GB+",
        fileName = "qwen3-0.6b.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
    ),
    OnDeviceModelSpec(
        id = "qwen25_15b",
        name = "Qwen2.5 1.5B",
        subtitle = "Respostas mais inteligentes para celulares intermediários/recentes.",
        ramInfo = "1,6 GB • para celulares com 6 GB+",
        fileName = "qwen2.5-1.5b.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
    ),
)

@Composable
fun WzyAiScreen(
    catalog: List<AppEntry>,
    client: OkHttpClient,
    savedProvider: AiProvider,
    savedKey: String,
    savedModel: String,
    onSaveConfig: (AiProvider, String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modelsDir = remember { File(context.filesDir, "ai_models").apply { mkdirs() } }

    var provider by remember { mutableStateOf(savedProvider) }
    var apiKey by remember { mutableStateOf(savedKey) }
    var model by remember { mutableStateOf(savedModel) }
    var showConfigSheet by remember { mutableStateOf(false) }

    var input by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    var messages by remember { mutableStateOf<List<ChatTurn>>(emptyList()) }

    var downloadedModels by remember {
        mutableStateOf(modelsDir.listFiles()?.map { it.name }?.toSet() ?: emptySet())
    }
    var downloadingModelId by remember { mutableStateOf<String?>(null) }
    var modelDownloadProgress by remember { mutableStateOf(0f) }
    var modelStatusMsg by remember { mutableStateOf<String?>(null) }

    val importModelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                modelStatusMsg = "Importando modelo local..."
                val importedName = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = "imported_${System.currentTimeMillis()}.litertlm"
                        val out = File(modelsDir, name)
                        context.contentResolver.openInputStream(uri)?.use { inp ->
                            out.outputStream().use { outp -> inp.copyTo(outp) }
                        }
                        name
                    }.getOrNull()
                }
                if (importedName != null) {
                    downloadedModels = modelsDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                    modelStatusMsg = "Modelo importado: $importedName"
                    WzySounds.success()
                } else {
                    modelStatusMsg = "Falha ao importar arquivo."
                }
            }
        }
    }

    fun downloadModel(id: String, fileName: String, url: String) {
        if (downloadingModelId != null) return
        scope.launch {
            downloadingModelId = id
            modelDownloadProgress = 0f
            modelStatusMsg = "Baixando $fileName..."
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder().url(url).header("User-Agent", "WzyPlay/2.0").build()
                    val out = File(modelsDir, fileName)
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                        val body = resp.body
                        val total = body.contentLength()
                        var got = 0L
                        body.byteStream().use { inp ->
                            out.outputStream().use { outp ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val r = inp.read(buf)
                                    if (r == -1) break
                                    outp.write(buf, 0, r)
                                    got += r
                                    if (total > 0) modelDownloadProgress = (got.toFloat() / total).coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
                    out.length()
                }
            }
            res.onSuccess { bytes ->
                downloadedModels = modelsDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                modelStatusMsg = "Modelo salvo (${ApkInstaller.formatBytes(bytes)})!"
                WzySounds.success()
            }.onFailure { err ->
                modelStatusMsg = "Erro ao baixar: ${err.message}"
            }
            downloadingModelId = null
        }
    }

    fun send(text: String) {
        val q = text.trim()
        if (q.isEmpty() || thinking) return
        WzySounds.pop()
        input = ""
        messages = messages + ChatTurn(isUser = true, text = q)
        scope.launch {
            thinking = true
            WzyAiClient.ask(client, provider, apiKey, model, q, catalog)
                .onSuccess { reply ->
                    WzySounds.tap()
                    messages = messages + ChatTurn(isUser = false, text = reply.text, apps = reply.suggestedApps)
                }
            thinking = false
        }
    }

    if (showConfigSheet) {
        var isCloudTab by remember { mutableStateOf(true) }
        var draftProvider by remember { mutableStateOf(provider) }
        var draftKey by remember { mutableStateOf(apiKey) }
        var draftModel by remember { mutableStateOf(model) }
        var showKey by remember { mutableStateOf(false) }
        var hfLink by remember { mutableStateOf("") }
        var soundsOn by remember { mutableStateOf(WzySounds.isEnabled(context)) }

        ModalBottomSheet(
            onDismissRequest = { showConfigSheet = false },
            containerColor = p.surface,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Configurações da IA", color = p.text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Suas chaves ficam neste aparelho e só vão para o provedor escolhido.", color = p.muted, fontSize = 12.sp)
                    }
                }

                // Segmented buttons: Nuvem vs No aparelho
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isCloudTab) p.primary else p.surfaceHigh,
                            modifier = Modifier.weight(1f).clickable { WzySounds.tap(); isCloudTab = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Cloud, null, tint = if (isCloudTab) p.onPrimary else p.text, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Nuvem", color = if (isCloudTab) p.onPrimary else p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (!isCloudTab) p.primary else p.surfaceHigh,
                            modifier = Modifier.weight(1f).clickable { WzySounds.tap(); isCloudTab = false },
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 11.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Smartphone, null, tint = if (!isCloudTab) p.onPrimary else p.text, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("No aparelho", color = if (!isCloudTab) p.onPrimary else p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }

                if (isCloudTab) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AiProvider.entries) { prov ->
                                FilterChip(
                                    selected = draftProvider == prov,
                                    onClick = { draftProvider = prov },
                                    label = { Text(prov.label) },
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = draftKey,
                            onValueChange = { draftKey = it },
                            label = { Text("Chave de API") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        TextButton(onClick = { onOpenUrl(draftProvider.keyUrl) }) {
                            Text("Gerar chave ${draftProvider.label}", color = p.primary)
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = draftModel,
                            onValueChange = { draftModel = it },
                            label = { Text("Modelo (opcional)") },
                            placeholder = { Text(draftProvider.defaultModel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Efeitos sonoros", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("Toques sutis ao enviar e receber respostas", color = p.muted, fontSize = 12.sp)
                            }
                            Switch(
                                checked = soundsOn,
                                onCheckedChange = { v ->
                                    soundsOn = v
                                    WzySounds.setEnabled(context, v)
                                },
                            )
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                provider = draftProvider
                                apiKey = draftKey
                                model = draftModel
                                onSaveConfig(draftProvider, draftKey, draftModel)
                                showConfigSheet = false
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("Salvar", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // On-device models tab (matches reference screenshot!)
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = hfLink,
                                onValueChange = { hfLink = it },
                                placeholder = { Text("Link do Hugging Face (.litertlm / .task)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            FilledIconButton(
                                enabled = hfLink.startsWith("http") && downloadingModelId == null,
                                onClick = {
                                    val name = hfLink.substringAfterLast('/').ifBlank { "custom_model.litertlm" }
                                    downloadModel("custom_hf", name, hfLink.trim())
                                },
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = "Baixar")
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { runCatching { importModelPicker.launch(arrayOf("*/*")) } },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Importar deste celular")
                        }
                    }
                    item {
                        Text(
                            "O arquivo precisa ser um modelo LiteRT terminado em .litertlm ou .task.",
                            color = p.muted,
                            fontSize = 12.sp,
                        )
                    }
                    modelStatusMsg?.let { msg ->
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(msg, color = p.primary, fontSize = 12.sp)
                                if (downloadingModelId != null) {
                                    LinearProgressIndicator(
                                        progress = { modelDownloadProgress },
                                        color = p.primary,
                                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                                    )
                                }
                            }
                        }
                    }
                    items(OnDeviceModels, key = { it.id }) { spec ->
                        val isDownloaded = downloadedModels.contains(spec.fileName)
                        val isDownloading = downloadingModelId == spec.id
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = p.surfaceHigh,
                            border = BorderStroke(1.dp, if (isDownloaded) p.primary else p.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (spec.recommended) {
                                            Icon(Icons.Filled.AutoAwesome, null, tint = p.primary, modifier = Modifier.size(16.dp))
                                        }
                                        Text(spec.name, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    }
                                    Text(spec.subtitle, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                                    Text(spec.ramInfo, color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                FilledTonalButton(
                                    enabled = !isDownloading && downloadingModelId == null,
                                    onClick = {
                                        if (!isDownloaded) {
                                            downloadModel(spec.id, spec.fileName, spec.downloadUrl)
                                        } else {
                                            modelStatusMsg = "${spec.name} já está baixado neste aparelho."
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        when {
                                            isDownloading -> "${(modelDownloadProgress * 100).toInt()}%"
                                            isDownloaded -> "Salvo"
                                            else -> "Obter"
                                        },
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = p.text)
                    }
                },
                title = {
                    Column {
                        Text("WzyPlay IA", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(
                            when {
                                apiKey.isNotBlank() -> "${provider.label} • Conectado"
                                downloadedModels.isNotEmpty() -> "${downloadedModels.size} modelo(s) offline salvo(s)"
                                else -> "Busca inteligente local • Toque para conectar"
                            },
                            color = p.muted,
                            fontSize = 11.sp,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showConfigSheet = true }) {
                        Icon(Icons.Filled.Tune, contentDescription = "Configurar IA", tint = p.text)
                    }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Descreva o app que você precisa...") },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f),
                )
                FilledIconButton(
                    onClick = { send(input) },
                    enabled = input.isNotBlank() && !thinking,
                    modifier = Modifier.size(50.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar")
                }
            }
        },
    ) { padding ->
        if (messages.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(color = p.heroStart, shape = CircleShape) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = p.primary, modifier = Modifier.padding(20.dp).size(36.dp))
                    }
                    Text("Conectar uma IA", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Use sua própria chave do Gemini, ChatGPT ou AI/ML API, ou baixe um dos 4 modelos offline direto no aparelho.",
                        color = p.muted,
                        fontSize = 14.sp,
                    )
                    Button(
                        onClick = { showConfigSheet = true },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Filled.Key, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Configurar WzyPlay IA")
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("Player de música", "Emulador de PSP", "Sem anúncios", "Senhas offline")) { chip ->
                            AssistChip(onClick = { send(chip) }, label = { Text(chip) })
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages) { msg ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (msg.isUser) p.primary else p.surface,
                                border = if (msg.isUser) null else BorderStroke(1.dp, p.border),
                                modifier = Modifier.widthIn(max = 300.dp),
                            ) {
                                Text(
                                    msg.text,
                                    color = if (msg.isUser) p.onPrimary else p.text,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                        if (msg.apps.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(msg.apps, key = { "ai_${it.id}_${it.name}" }) { app ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = p.surface,
                                        border = BorderStroke(1.dp, p.border),
                                        modifier = Modifier.width(150.dp).clickable { onOpenApp(app) },
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(app.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                                            Text(app.category, color = p.primary, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (thinking) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = p.primary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Pensando...", color = p.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
