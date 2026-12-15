package dev.buildgate.app.features.publishapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.applisting.repository.AppListingRepository
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.shared.media.PickedAppIcon
import dev.buildgate.app.shared.network.SupabaseConfig
import dev.buildgate.app.shared.time.BuildGateClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DeepLinkSnippetLanguage(val label: String) {
    KOTLIN("Kotlin"),
    JAVA("Java"),
    FLUTTER("Flutter"),
    REACT_NATIVE("React Native"),
    UNITY("Unity C#"),
    GODOT("Godot")
}

data class SplitDeepLinkSnippet(
    val manifestPath: String,
    val manifestXml: String,
    val handlerPath: String,
    val handlerCode: String
)

data class PublishAppUiState(
    val editingAppId: String? = null,
    val title: String = "",
    val packageName: String = "",
    val shortSummary: String = "",
    val googleGroupUrl: String = "https://groups.google.com/g/",
    val playStoreOptInUrl: String = "https://play.google.com/apps/testing/",
    val currentBuildVersion: String = "v1.0.0-rc1",
    val minVersionCode: String = "1",
    val targetDays: Int = 16,
    val targetTesters: String = "16",
    val category: String = "Productivity",
    val enableDeepLinkHandshake: Boolean = false,
    val collectDeviceSpecs: Boolean = false,
    val deepLinkScheme: String = "",
    val selectedSnippetLanguage: DeepLinkSnippetLanguage = DeepLinkSnippetLanguage.KOTLIN,
    val initialMissionTitle: String = "",
    val initialMissionInstructions: String = "",
    val iconUrl: String? = null,
    val pendingIcon: PickedAppIcon? = null,
    val isSubmitting: Boolean = false
) {
    val isEditMode: Boolean
        get() = !editingAppId.isNullOrBlank()
    /**
     * Unified, globally collision-free custom URI scheme derived automatically from the Android package ID
     * (valid RFC 3986 scheme syntax: lowercase letters, digits, dots, hyphens).
     * Example: com.mkdinteractive.shatterhorde -> buildgate.com.mkdinteractive.shatterhorde
     */
    val unifiedDefaultScheme: String
        get() {
            val cleanPkg = packageName.trim().lowercase().replace(Regex("[^a-z0-9.-]"), "")
            return if (cleanPkg.isNotBlank()) "buildgate.$cleanPkg" else "buildgate.com.yourcompany.app"
        }

    /** Active scheme used in snippets and published when [enableDeepLinkHandshake] is enabled. */
    val resolvedDeepLinkScheme: String
        get() = deepLinkScheme.trim().lowercase().ifBlank { unifiedDefaultScheme }

    val unifiedFullUriPreview: String
        get() = "$resolvedDeepLinkScheme://buildgate-verify?nonce=<one_time_token>"

    val adbTestCommand: String
        get() = "adb shell am start -W -a android.intent.action.VIEW -d \"$resolvedDeepLinkScheme://buildgate-verify?nonce=test_123\""

    val currentSplitSnippet: SplitDeepLinkSnippet
        get() = splitSnippetFor(selectedSnippetLanguage)

    fun splitSnippetFor(language: DeepLinkSnippetLanguage): SplitDeepLinkSnippet {
        val scheme = resolvedDeepLinkScheme
        val pkg = packageName.trim().ifBlank { "com.yourcompany.app" }
        val baseUrl = SupabaseConfig().takeIf { it.isLiveConfigured }?.supabaseUrl?.trimEnd('/')
            ?: "https://<PROJECT>.supabase.co"
        val endpoint = "$baseUrl/functions/v1/verify-deeplink-heartbeat"
        val manifestXml = """
<intent-filter>
    <action android:name="android.intent.action.VIEW" />
    <category android:name="android.intent.category.DEFAULT" />
    <category android:name="android.intent.category.BROWSABLE" />
    <data android:scheme="$scheme" android:host="buildgate-verify" />
</intent-filter>
        """.trimIndent()

        val specsFlag = if (collectDeviceSpecs) "true" else "false"
        val pyBool = if (collectDeviceSpecs) "true" else "false"
        return when (language) {
            DeepLinkSnippetLanguage.KOTLIN -> SplitDeepLinkSnippet(
                manifestPath = "app/src/main/AndroidManifest.xml (inside main <activity>)",
                manifestXml = manifestXml,
                handlerPath = "MainActivity.kt (call from onCreate & onNewIntent; handles BuildGate & External testers)",
                handlerCode = """
// Set to false anytime to stop sending optional non-PII device specs (OS, model, type, screen size/DPI)
val COLLECT_DEVICE_SPECS = $specsFlag

val prefs = getSharedPreferences("buildgate_prefs", MODE_PRIVATE)
val installId = prefs.getString("bg_install_id", null)
    ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("bg_install_id", it).apply() }

fun deviceSpecsJson(): String {
    if (!COLLECT_DEVICE_SPECS) return ""
    val dm = resources.displayMetrics
    val swDp = resources.configuration.smallestScreenWidthDp
    val aspect = maxOf(dm.widthPixels, dm.heightPixels).toFloat() / minOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1)
    val dType = when {
        swDp >= 600 -> "Tablet"
        aspect < 1.35f -> "Foldable"
        else -> "Phone"
    }
    val model = "${'$'}{android.os.Build.MANUFACTURER} ${'$'}{android.os.Build.MODEL}".trim().replace("\"", "")
    val os = "Android ${'$'}{android.os.Build.VERSION.RELEASE} (API ${'$'}{android.os.Build.VERSION.SDK_INT})"
    return ",\"os_version\":\"${'$'}os\",\"device_model\":\"${'$'}model\",\"device_type\":\"${'$'}dType\",\"screen_resolution\":\"${'$'}{dm.widthPixels}x${'$'}{dm.heightPixels}\",\"screen_dpi\":${'$'}{dm.densityDpi}"
}

fun postBg(json: String) = lifecycleScope.launch(Dispatchers.IO) {
    runCatching {
        (URL("$endpoint").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/json")
            outputStream.write(json.toByteArray()); inputStream.close()
        }
    }
}

intent?.data?.takeIf { it.scheme == "$scheme" && it.host == "buildgate-verify" }?.let { uri ->
    uri.getQueryParameter("bg_tester_token")?.let { tok ->
        prefs.edit().putString("bg_tester_token", tok).apply()
        postBg("{\"package_name\":\"$pkg\",\"bg_tester_token\":\"${'$'}tok\",\"install_id\":\"${'$'}installId\",\"active_seconds\":0${'$'}{deviceSpecsJson()}}")
    }
    uri.getQueryParameter("nonce")?.let { nonce ->
        postBg("{\"nonce\":\"${'$'}nonce\",\"package_name\":\"$pkg\"}")
    }
}

// Home-screen auto-credit (BuildGate testers) + anonymous 0s / 10s / 60s telemetry (External testers)
lifecycleScope.launch {
    val specs = deviceSpecsJson()
    for (sec in listOf(0, 10, 60)) {
        if (sec == 10) kotlinx.coroutines.delay(10_000L)
        if (sec == 60) kotlinx.coroutines.delay(50_000L)
        val tok = prefs.getString("bg_tester_token", null)
        val idField = if (tok != null) "\"bg_tester_token\":\"${'$'}tok\",\"install_id\":\"${'$'}installId\"" else "\"install_id\":\"${'$'}installId\""
        postBg("{\"package_name\":\"$pkg\",${'$'}idField,\"active_seconds\":${'$'}sec${'$'}specs}")
    }
}
                """.trimIndent()
            )

            DeepLinkSnippetLanguage.JAVA -> SplitDeepLinkSnippet(
                manifestPath = "app/src/main/AndroidManifest.xml (inside main <activity>)",
                manifestXml = manifestXml,
                handlerPath = "MainActivity.java (call from onCreate & onNewIntent; handles BuildGate & External testers)",
                handlerCode = """
// Set to false anytime to stop sending optional non-PII device specs
final boolean COLLECT_DEVICE_SPECS = $specsFlag;

SharedPreferences prefs = getSharedPreferences("buildgate_prefs", MODE_PRIVATE);
String installId = prefs.getString("bg_install_id", null);
if (installId == null) {
    installId = java.util.UUID.randomUUID().toString();
    prefs.edit().putString("bg_install_id", installId).apply();
}
final String fInstallId = installId;
String specsJson = "";
if (COLLECT_DEVICE_SPECS) {
    DisplayMetrics dm = getResources().getDisplayMetrics();
    int swDp = getResources().getConfiguration().smallestScreenWidthDp;
    String dType = swDp >= 600 ? "Tablet" : "Phone";
    String model = (Build.MANUFACTURER + " " + Build.MODEL).trim().replace("\"", "");
    String os = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
    specsJson = ",\"os_version\":\"" + os + "\",\"device_model\":\"" + model + "\",\"device_type\":\"" + dType +
        "\",\"screen_resolution\":\"" + dm.widthPixels + "x" + dm.heightPixels + "\",\"screen_dpi\":" + dm.densityDpi;
}
final String fSpecs = specsJson;
ExecutorService bgExec = Executors.newSingleThreadExecutor();
java.util.function.Consumer<String> postBg = json -> bgExec.execute(() -> {
    try {
        HttpURLConnection c = (HttpURLConnection) new URL("$endpoint").openConnection();
        c.setRequestMethod("POST"); c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.getOutputStream().write(json.getBytes()); c.getInputStream().close();
    } catch (Exception ignored) {}
});

Uri uri = getIntent() != null ? getIntent().getData() : null;
if (uri != null && "$scheme".equals(uri.getScheme()) && "buildgate-verify".equals(uri.getHost())) {
    String tok = uri.getQueryParameter("bg_tester_token");
    if (tok != null) prefs.edit().putString("bg_tester_token", tok).apply();
    String nonce = uri.getQueryParameter("nonce");
    if (nonce != null) postBg.accept("{\"nonce\":\"" + nonce + "\",\"package_name\":\"$pkg\"}");
}

Runnable sendPing = () -> {};
Handler h = new Handler(Looper.getMainLooper());
for (int sec : new int[]{0, 10, 60}) {
    final int s = sec;
    h.postDelayed(() -> {
        String tok = prefs.getString("bg_tester_token", null);
        String idField = tok != null
            ? "\"bg_tester_token\":\"" + tok + "\",\"install_id\":\"" + fInstallId + "\""
            : "\"install_id\":\"" + fInstallId + "\"";
        postBg.accept("{\"package_name\":\"$pkg\"," + idField + ",\"active_seconds\":" + s + fSpecs + "}");
    }, sec * 1000L);
}
                """.trimIndent()
            )

            DeepLinkSnippetLanguage.FLUTTER -> SplitDeepLinkSnippet(
                manifestPath = "android/app/src/main/AndroidManifest.xml (inside MainActivity)",
                manifestXml = manifestXml,
                handlerPath = "lib/buildgate_service.dart (pubspec: app_links, shared_preferences; built-in dart:io HttpClient)",
                handlerCode = """
// Set to false anytime to stop sending optional non-PII device specs (OS, screen size/DPI, device type)
const bool kCollectDeviceSpecs = $specsFlag;

Map<String, dynamic> _buildNonPiiSpecs() {
  if (!kCollectDeviceSpecs) return const {};
  final view = WidgetsBinding.instance.platformDispatcher.implicitView;
  final phys = view?.physicalSize;
  final dpr = view?.devicePixelRatio ?? 1.0;
  final shortestDp = phys != null ? (phys.shortestSide / dpr) : 390.0;
  final aspect = phys != null && phys.shortestSide > 0 ? (phys.longestSide / phys.shortestSide) : 2.0;
  final dType = shortestDp >= 600 ? 'Tablet' : (aspect < 1.35 ? 'Foldable' : 'Phone');
  return {
    'os_version': Platform.operatingSystemVersion.split(' ').take(3).join(' '),
    'device_type': dType,
    if (phys != null) 'screen_resolution': '${'$'}{phys.width.round()}x${'$'}{phys.height.round()}',
    'screen_dpi': (dpr * 160).round(),
  };
}

Future<void> postBg(Map<String, dynamic> body) async {
  try {
    final req = await HttpClient().postUrl(Uri.parse('$endpoint'));
    req.headers.contentType = ContentType.json;
    req.write(jsonEncode(body));
    await (await req.close()).drain();
  } catch (_) {}
}

Future<void> initBuildGate() async {
  final prefs = await SharedPreferences.getInstance();
  final installId = prefs.getString('bg_install_id') ??
      '${'$'}{DateTime.now().microsecondsSinceEpoch}-${'$'}{Random().nextInt(999999)}';
  await prefs.setString('bg_install_id', installId);

  AppLinks().uriLinkStream.listen((uri) async {
    if (uri.scheme == '$scheme' && uri.host == 'buildgate-verify') {
      final tok = uri.queryParameters['bg_tester_token'];
      if (tok != null) await prefs.setString('bg_tester_token', tok);
      final nonce = uri.queryParameters['nonce'];
      if (nonce != null) await postBg({'nonce': nonce, 'package_name': '$pkg'});
    }
  });

  final specs = _buildNonPiiSpecs();
  for (final sec in [0, 10, 60]) {
    Future.delayed(Duration(seconds: sec), () {
      final tok = prefs.getString('bg_tester_token');
      postBg({
        'package_name': '$pkg',
        if (tok != null) 'bg_tester_token': tok,
        'install_id': installId,
        'active_seconds': sec,
        ...specs,
      });
    });
  }
}
                """.trimIndent()
            )

            DeepLinkSnippetLanguage.REACT_NATIVE -> SplitDeepLinkSnippet(
                manifestPath = "android/app/src/main/AndroidManifest.xml (or Expo app.json \"scheme\": \"$scheme\")",
                manifestXml = manifestXml,
                handlerPath = "App.tsx (React Native / Expo Linking + AsyncStorage)",
                handlerCode = """
import { Dimensions, Linking, PixelRatio, Platform } from 'react-native';
import AsyncStorage from '@react-native-async-storage/async-storage';

// Set to false anytime to stop sending optional non-PII device specs
const COLLECT_DEVICE_SPECS = $specsFlag;

const getNonPiiSpecs = () => {
  if (!COLLECT_DEVICE_SPECS) return {};
  const { width, height } = Dimensions.get('window');
  const pr = PixelRatio.get();
  const shortest = Math.min(width, height);
  const dType = shortest >= 600 ? 'Tablet' : (Math.max(width, height) / Math.max(shortest, 1) < 1.35 ? 'Foldable' : 'Phone');
  return {
    os_version: `Android API ${'$'}{Platform.Version}`,
    device_type: dType,
    screen_resolution: `${'$'}{Math.round(width * pr)}x${'$'}{Math.round(height * pr)}`,
    screen_dpi: Math.round(pr * 160),
  };
};

const postBg = (body: Record<string, unknown>) =>
  fetch('$endpoint', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }).catch(() => {});

const handleUrl = async ({ url }: { url: string }) => {
  if (!url.startsWith('$scheme://buildgate-verify')) return;
  const params = new URL(url).searchParams;
  const tok = params.get('bg_tester_token');
  if (tok) await AsyncStorage.setItem('bg_tester_token', tok);
  const nonce = params.get('nonce');
  if (nonce) postBg({ nonce, package_name: '$pkg' });
};

(async () => {
  let installId = await AsyncStorage.getItem('bg_install_id');
  if (!installId) {
    installId = `${'$'}{Date.now()}-${'$'}{Math.random().toString(36).slice(2)}`;
    await AsyncStorage.setItem('bg_install_id', installId);
  }
  const initial = await Linking.getInitialURL();
  if (initial) await handleUrl({ url: initial });
  Linking.addEventListener('url', handleUrl);

  const specs = getNonPiiSpecs();
  [0, 10, 60].forEach((sec) => setTimeout(async () => {
    const tok = await AsyncStorage.getItem('bg_tester_token');
    postBg({ package_name: '$pkg', install_id: installId, ...(tok ? { bg_tester_token: tok } : {}), active_seconds: sec, ...specs });
  }, sec * 1000));
})();
                """.trimIndent()
            )

            DeepLinkSnippetLanguage.UNITY -> SplitDeepLinkSnippet(
                manifestPath = "Assets/Plugins/Android/AndroidManifest.xml (inside UnityPlayerActivity)",
                manifestXml = manifestXml,
                handlerPath = "BuildGateVerifier.cs (attach to a GameObject in your first scene)",
                handlerCode = """
// Set to false anytime to stop sending optional non-PII device specs
private const bool COLLECT_DEVICE_SPECS = $specsFlag;

void Awake() {
    if (!PlayerPrefs.HasKey("bg_install_id"))
        PlayerPrefs.SetString("bg_install_id", System.Guid.NewGuid().ToString());
    Application.deepLinkActivated += OnDeepLink;
    if (!string.IsNullOrEmpty(Application.absoluteURL)) OnDeepLink(Application.absoluteURL);
    StartCoroutine(HeartbeatLoop());
}
void OnDeepLink(string url) {
    if (!url.StartsWith("$scheme://buildgate-verify")) return;
    var q = new Uri(url).Query;
    if (q.Contains("bg_tester_token=")) {
        var tok = q.Split("bg_tester_token=")[1].Split('&')[0];
        PlayerPrefs.SetString("bg_tester_token", Uri.UnescapeDataString(tok));
    }
    if (q.Contains("nonce=")) {
        var nonce = q.Split("nonce=")[1].Split('&')[0];
        StartCoroutine(PostJson($"{{\"nonce\":\"{nonce}\",\"package_name\":\"$pkg\"}}"));
    }
}
string BuildSpecsJson() {
    if (!COLLECT_DEVICE_SPECS) return "";
    int dpi = Screen.dpi > 0 ? Mathf.RoundToInt(Screen.dpi) : 320;
    float shortestIn = Mathf.Min(Screen.width, Screen.height) / (float)dpi;
    string dType = shortestIn >= 4.5f ? "Tablet" : "Phone";
    string model = SystemInfo.deviceModel.Replace("\"", "");
    string os = SystemInfo.operatingSystem.Replace("\"", "");
    return $",\"os_version\":\"{os}\",\"device_model\":\"{model}\",\"device_type\":\"{dType}\",\"screen_resolution\":\"{Screen.width}x{Screen.height}\",\"screen_dpi\":{dpi},\"app_version_name\":\"{Application.version}\"";
}
IEnumerator HeartbeatLoop() {
    string id = PlayerPrefs.GetString("bg_install_id");
    string specs = BuildSpecsJson();
    foreach (int sec in new[] { 0, 10, 60 }) {
        if (sec == 10) yield return new WaitForSecondsRealtime(10f);
        if (sec == 60) yield return new WaitForSecondsRealtime(50f);
        string tok = PlayerPrefs.GetString("bg_tester_token", "");
        string idField = string.IsNullOrEmpty(tok) ? $"\"install_id\":\"{id}\"" : $"\"bg_tester_token\":\"{tok}\",\"install_id\":\"{id}\"";
        yield return PostJson($"{{\"package_name\":\"$pkg\",{idField},\"active_seconds\":{sec}{specs}}}");
    }
}
IEnumerator PostJson(string json) {
    using var req = UnityWebRequest.Post("$endpoint", json, "application/json");
    yield return req.SendWebRequest();
}
                """.trimIndent()
            )

            DeepLinkSnippetLanguage.GODOT -> SplitDeepLinkSnippet(
                manifestPath = "android/build/AndroidManifest.xml (inside GodotApp activity)",
                manifestXml = manifestXml,
                handlerPath = "buildgate_verify.gd (Autoload script in Godot 4)",
                handlerCode = """
const CFG = "user://buildgate.cfg"
# Set to false anytime to stop sending optional non-PII device specs
const COLLECT_DEVICE_SPECS := $pyBool

func _ready() -> void:
    var cfg = ConfigFile.new(); cfg.load(CFG)
    var install_id = cfg.get_value("bg", "install_id", "")
    if install_id == "":
        install_id = "%d-%d" % [Time.get_unix_time_from_system(), randi()]
        cfg.set_value("bg", "install_id", install_id); cfg.save(CFG)
    for arg in OS.get_cmdline_args():
        if arg.begins_with("$scheme://buildgate-verify"):
            if "bg_tester_token=" in arg:
                cfg.set_value("bg", "tok", arg.get_slice("bg_tester_token=", 1).get_slice("&", 0).uri_decode())
                cfg.save(CFG)
            if "nonce=" in arg:
                _post({"nonce": arg.get_slice("nonce=", 1).get_slice("&", 0), "package_name": "$pkg"})
    _ping(cfg, install_id, 0)
    await get_tree().create_timer(10.0).timeout; _ping(cfg, install_id, 10)
    await get_tree().create_timer(50.0).timeout; _ping(cfg, install_id, 60)

func _ping(cfg: ConfigFile, iid: String, sec: int) -> void:
    var tok = cfg.get_value("bg", "tok", "")
    var d = {"package_name": "$pkg", "install_id": iid, "active_seconds": sec}
    if tok != "": d["bg_tester_token"] = tok
    if COLLECT_DEVICE_SPECS:
        var sz = DisplayServer.screen_get_size()
        var dpi = DisplayServer.screen_get_dpi()
        d["os_version"] = OS.get_name() + " " + OS.get_version()
        d["device_model"] = OS.get_model_name()
        d["device_type"] = "Tablet" if min(sz.x, sz.y) / max(float(dpi), 160.0) >= 4.5 else "Phone"
        d["screen_resolution"] = "%dx%d" % [sz.x, sz.y]
        d["screen_dpi"] = dpi
    _post(d)

func _post(payload: Dictionary) -> void:
    var http = HTTPRequest.new(); add_child(http)
    http.request("$endpoint", ["Content-Type: application/json"], HTTPClient.METHOD_POST, JSON.stringify(payload))
                """.trimIndent()
            )
        }
    }
}

sealed interface PublishAppEvent {
    data class ShowMessage(val msg: String) : PublishAppEvent
    data class Published(val packageName: String) : PublishAppEvent
}

class PublishAppViewModel(
    private val appListingRepository: AppListingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PublishAppUiState())
    val uiState: StateFlow<PublishAppUiState> = _uiState.asStateFlow()

    private val _eventChannel = Channel<PublishAppEvent>(Channel.BUFFERED)
    val eventFlow = _eventChannel.receiveAsFlow()

    private val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    fun loadForEditing(appId: String) {
        viewModelScope.launch {
            val existing = appListingRepository.getListingById(appId) ?: return@launch
            _uiState.value = PublishAppUiState(
                editingAppId = existing.id,
                title = existing.title,
                packageName = existing.packageName,
                shortSummary = existing.shortSummary,
                googleGroupUrl = existing.googleGroupUrl,
                playStoreOptInUrl = existing.playStoreOptInUrl,
                currentBuildVersion = existing.currentBuildVersion,
                minVersionCode = existing.minVersionCode.toString(),
                targetDays = existing.targetDays.coerceIn(14, 30),
                targetTesters = existing.targetTesters.toString(),
                category = existing.category,
                enableDeepLinkHandshake = existing.hasDeepLinkHandshake,
                collectDeviceSpecs = existing.collectDeviceSpecs,
                deepLinkScheme = existing.deepLinkScheme.orEmpty(),
                iconUrl = existing.iconUrl
            )
        }
    }

    fun resetForNewCampaign() {
        if (_uiState.value.isEditMode) {
            _uiState.value = PublishAppUiState()
        }
    }

    fun onTitleChanged(v: String) { _uiState.update { it.copy(title = v) } }
    fun onPackageNameChanged(v: String) {
        if (_uiState.value.isEditMode) return
        val clean = v.trim()
        _uiState.update {
            it.copy(
                packageName = clean,
                playStoreOptInUrl = if (it.playStoreOptInUrl.startsWith("https://play.google.com/apps/testing/")) {
                    "https://play.google.com/apps/testing/$clean"
                } else it.playStoreOptInUrl
            )
        }
    }
    fun onSummaryChanged(v: String) { _uiState.update { it.copy(shortSummary = v) } }
    fun onGoogleGroupUrlChanged(v: String) { _uiState.update { it.copy(googleGroupUrl = v) } }
    fun onPlayOptInUrlChanged(v: String) { _uiState.update { it.copy(playStoreOptInUrl = v) } }
    fun onBuildVersionChanged(v: String) { _uiState.update { it.copy(currentBuildVersion = v) } }
    fun onMinVersionCodeChanged(v: String) { _uiState.update { it.copy(minVersionCode = v.filter { ch -> ch.isDigit() }) } }
    fun onTargetDaysChanged(days: Int) { _uiState.update { it.copy(targetDays = days.coerceIn(14, 30)) } }
    fun onTargetTestersChanged(v: String) { _uiState.update { it.copy(targetTesters = v) } }
    fun onCategoryChanged(v: String) { _uiState.update { it.copy(category = v) } }
    fun onToggleDeepLinkHandshake(enabled: Boolean) { _uiState.update { it.copy(enableDeepLinkHandshake = enabled) } }
    fun onToggleCollectDeviceSpecs(enabled: Boolean) { _uiState.update { it.copy(collectDeviceSpecs = enabled) } }
    fun onDeepLinkSchemeChanged(v: String) { _uiState.update { it.copy(deepLinkScheme = v.lowercase().trim()) } }
    fun onSnippetLanguageSelected(lang: DeepLinkSnippetLanguage) { _uiState.update { it.copy(selectedSnippetLanguage = lang) } }
    fun onInitialMissionTitleChanged(v: String) { _uiState.update { it.copy(initialMissionTitle = v) } }
    fun onInitialMissionInstructionsChanged(v: String) { _uiState.update { it.copy(initialMissionInstructions = v) } }
    fun onIconPicked(icon: PickedAppIcon) {
        _uiState.update { it.copy(pendingIcon = icon) }
        viewModelScope.launch {
            _eventChannel.send(PublishAppEvent.ShowMessage("Icon ready (${icon.width}×${icon.height} px, ${icon.bytes.size / 1024} KB)"))
        }
    }
    fun onIconError(reason: String) {
        viewModelScope.launch { _eventChannel.send(PublishAppEvent.ShowMessage(reason)) }
    }
    fun onRemoveIcon() {
        _uiState.update { it.copy(iconUrl = null, pendingIcon = null) }
    }

    fun publishCampaign(ownerId: String, ownerKarma: Int) {
        if (ownerId.isBlank()) {
            viewModelScope.launch {
                _eventChannel.send(PublishAppEvent.ShowMessage("Please sign in or create an account before publishing an app."))
            }
            return
        }
        val s = _uiState.value
        val pkg = s.packageName.trim()
        if (s.title.isBlank() || !packageRegex.matches(pkg)) {
            viewModelScope.launch {
                _eventChannel.send(PublishAppEvent.ShowMessage("Enter a valid app title and reverse-domain package name (e.g. io.studio.myapp)"))
            }
            return
        }
        if (!s.googleGroupUrl.startsWith("https://") || !s.playStoreOptInUrl.startsWith("https://")) {
            viewModelScope.launch {
                _eventChannel.send(PublishAppEvent.ShowMessage("Both Google Group URL and Play Opt-In URL must start with https://"))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            var finalIconUrl = s.iconUrl
            val pending = s.pendingIcon
            if (pending != null) {
                val uploadRes = appListingRepository.uploadAppIcon(
                    packageName = pkg,
                    bytes = pending.bytes,
                    fileName = pending.fileName,
                    mimeType = pending.mimeType
                )
                finalIconUrl = uploadRes.getOrElse { err ->
                    _uiState.update { it.copy(isSubmitting = false) }
                    _eventChannel.send(
                        PublishAppEvent.ShowMessage("Icon upload failed: ${err.message ?: "try again"}")
                    )
                    return@launch
                }
            }
            val payload = AppListing(
                id = s.editingAppId.orEmpty(),
                ownerId = ownerId,
                packageName = pkg,
                title = s.title.trim(),
                shortSummary = s.shortSummary.trim().ifBlank { "14-day closed testing campaign on BuildGate" },
                playStoreOptInUrl = s.playStoreOptInUrl.trim(),
                googleGroupUrl = s.googleGroupUrl.trim(),
                deepLinkScheme = if (s.enableDeepLinkHandshake) s.resolvedDeepLinkScheme else null,
                collectDeviceSpecs = s.enableDeepLinkHandshake && s.collectDeviceSpecs,
                currentBuildVersion = s.currentBuildVersion.trim().ifBlank { "v1.0.0" },
                minVersionCode = (s.minVersionCode.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                targetDays = s.targetDays.coerceIn(14, 30),
                targetTesters = (s.targetTesters.toIntOrNull() ?: 16).coerceAtLeast(12),
                ownerKarmaBalance = ownerKarma,
                category = s.category.trim().ifBlank { "Productivity" },
                iconUrl = finalIconUrl,
                createdAtIso = BuildGateClock.nowIso()
            )
            val saved = runCatching {
                if (s.isEditMode) {
                    appListingRepository.updateListing(payload)
                } else {
                    appListingRepository.createListing(payload)
                }
            }.getOrElse { err ->
                _uiState.update { it.copy(isSubmitting = false) }
                val raw = err.message.orEmpty()
                val friendly = when {
                    raw.contains("23505") || raw.contains("app_listings_package_name_key") ->
                        "This package ID ($pkg) is already published on BuildGate! Check the Discover tab."
                    raw.contains("row-level security") || raw.contains("42501") ->
                        "Only the app owner can update this campaign."
                    else -> raw.lineSequence().firstOrNull()?.take(140) ?: "Failed to save campaign"
                }
                _eventChannel.send(PublishAppEvent.ShowMessage(friendly))
                return@launch
            }

            if (!s.isEditMode && s.initialMissionTitle.isNotBlank()) {
                appListingRepository.createMission(
                    TestMission(
                        id = "m_${(1000..9999).random()}",
                        appId = saved.id,
                        buildVersion = saved.currentBuildVersion,
                        title = s.initialMissionTitle.trim(),
                        instructions = s.initialMissionInstructions.trim().ifBlank { "Test core flow and report any UX friction." },
                        isRequired = true
                    )
                )
            }

            _uiState.value = PublishAppUiState()
            _eventChannel.send(
                PublishAppEvent.ShowMessage(
                    if (s.isEditMode) "Updated ${saved.title} (${saved.currentBuildVersion})!"
                    else "Published ${saved.title}!"
                )
            )
            _eventChannel.send(PublishAppEvent.Published(saved.packageName))
        }
    }
}
