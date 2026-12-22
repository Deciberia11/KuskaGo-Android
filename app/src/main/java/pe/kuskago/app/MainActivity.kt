package pe.kuskago.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import pe.kuskago.app.ui.components.HomeTutorial
import pe.kuskago.app.data.AccessPrefs
import pe.kuskago.app.data.KuskaStore
import pe.kuskago.app.ui.screens.AccessibilityScreen
import pe.kuskago.app.ui.screens.AlertsScreen
import pe.kuskago.app.ui.screens.CitizenRouteScreen
import pe.kuskago.app.ui.screens.BeforeVisitScreen
import pe.kuskago.app.ui.screens.DocumentsScreen
import pe.kuskago.app.ui.screens.EditProfileScreen
import pe.kuskago.app.ui.screens.FamilyScreen
import pe.kuskago.app.ui.screens.HelpScreen
import pe.kuskago.app.ui.screens.CompleteGuideScreen
import pe.kuskago.app.ui.screens.SupportScreen
import pe.kuskago.app.ui.screens.MyTramitesScreen
import pe.kuskago.app.ui.screens.RequisitoDetailScreen
import pe.kuskago.app.ui.screens.SimpleFlowScreen
import pe.kuskago.app.ui.screens.TemplatesScreen
import pe.kuskago.app.ui.screens.TramiteDetailScreen
import pe.kuskago.app.ui.screens.TramiteWizardScreen
import pe.kuskago.app.ui.screens.TranslatorScreen
import pe.kuskago.app.ui.screens.ForgotPasswordScreen
import pe.kuskago.app.ui.screens.HomeScreen
import pe.kuskago.app.ui.screens.HomeSimpleScreen
import pe.kuskago.app.ui.screens.LoginScreen
import pe.kuskago.app.ui.screens.PreferencesScreen
import pe.kuskago.app.ui.screens.ProfileScreen
import pe.kuskago.app.ui.screens.SearchScreen
import pe.kuskago.app.ui.screens.SignUpScreen
import pe.kuskago.app.ui.screens.WelcomeScreen
import pe.kuskago.app.ui.theme.KuskaTheme
import pe.kuskago.app.ui.theme.textScale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.light(0xFFFFFAF0.toInt(), 0xFF14302A.toInt()),
        )
        setContent {
            KuskaTheme {
                KuskaGoApp()
            }
        }
    }
}

enum class Route {
    Welcome, Login, SignUp, ForgotPassword, Preferences,
    Home, HomeSimple, Search, Profile, Accessibility,
    TramiteDetail, RequisitoDetail, Templates, Translator, TramiteWizard,
    Documents, Family, Help, CitizenRoute, Alerts, EditProfile, SimpleFlow,
    MyTramites, CompleteGuide, Support, BeforeVisit,
}

/** Pila de navegación simple: ir a una pantalla que ya está en la pila vuelve a ella. */
class Navigator(initial: List<Route>) {
    val stack = mutableStateListOf<Route>().apply { addAll(initial) }
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun go(route: Route) {
        val i = stack.lastIndexOf(route)
        if (i >= 0) {
            while (stack.size > i + 1) stack.removeAt(stack.lastIndex)
        } else {
            stack.add(route)
        }
    }

    fun replace(route: Route) {
        stack.removeAt(stack.lastIndex)
        go(route)
    }

    fun reset(vararg routes: Route) {
        stack.clear()
        stack.addAll(routes)
    }

    fun back() {
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    companion object {
        val saver = Saver<Navigator, List<String>>(
            save = { nav -> nav.stack.map { it.name } },
            restore = { names -> Navigator(names.map { Route.valueOf(it) }) },
        )
    }
}

@Composable
fun KuskaGoApp() {
    val context = LocalContext.current
    val store = remember { KuskaStore(context) }
    val nav = rememberSaveable(saver = Navigator.saver) {
        // Si el usuario marcó "Recordarme" y su sesión sigue abierta, entra directo al inicio.
        val user = store.currentUser()
        when {
            user != null && store.rememberSession() -> {
                val guided = store.getPrefs(user.dni)?.guided == true
                if (store.preferencesSetupCompleted(user.dni)) {
                    Navigator(listOf(if (guided) Route.HomeSimple else Route.Home))
                } else {
                    store.beginPreferencesSetup(user.dni)
                    Navigator(listOf(Route.Preferences))
                }
            }
            else -> {
                if (user != null) store.setCurrentUser(null)   // sesión sin "Recordarme": se cierra
                Navigator(listOf(Route.Welcome))
            }
        }
    }
    var wizardType by rememberSaveable { mutableStateOf("terreno") }
    var familyWizardDnis by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedTramiteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var detailTab by rememberSaveable { mutableStateOf("resumen") }
    var profileUpdated by rememberSaveable { mutableStateOf(false) }

    fun selectedHome(): Route = if (store.currentUser()?.dni?.let { store.getPrefs(it) }?.guided == true) Route.HomeSimple else Route.Home
    fun selectNormalMode() {
        store.currentUser()?.dni?.let { dni ->
            store.savePrefs(dni, (store.getPrefs(dni) ?: AccessPrefs()).copy(guided = false))
        }
        nav.reset(Route.Home)
    }
    val currentRoute = if (nav.current == Route.Home || nav.current == Route.HomeSimple) selectedHome() else nav.current
    val go: (Route) -> Unit = { r ->
        if (r == Route.TramiteDetail) detailTab = "resumen"
        if (r == Route.MyTramites) selectedTramiteId = null
        nav.go(if (r == Route.Home || r == Route.HomeSimple) selectedHome() else r)
    }
    val openEntity: () -> Unit = { detailTab = "entidad"; nav.go(Route.TramiteDetail) }
    val openWizard: (String) -> Unit = { t -> familyWizardDnis=emptyList(); wizardType = t; nav.go(Route.TramiteWizard) }

    LaunchedEffect(nav.current) {
        if (nav.current != Route.Profile) profileUpdated = false
    }

    BackHandler(enabled = nav.canGoBack) { nav.back() }

    // "Texto grande" de las preferencias se aplica a TODA la app (se vuelve a leer al cambiar de pantalla).
    val appTextScale = remember(nav.current) {
        store.currentUser()?.dni?.let { store.getPrefs(it) }.textScale()
    }
    LaunchedEffect(nav.current) {
        val prefs = store.currentUser()?.dni?.let { store.getPrefs(it) }
        pe.kuskago.app.ui.theme.K.contrastLevel = if (prefs?.contrast == true) prefs.contrastLevel else 0
    }
    val baseDensity = LocalDensity.current

    Crossfade(targetState = currentRoute, label = "pantalla") { route ->
        // Preferencias y Accesibilidad ya muestran su propia vista previa del tamaño.
        val scale = if (route == Route.Preferences || route == Route.Accessibility) 1f else appTextScale
        CompositionLocalProvider(
            LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * scale),
        ) {
        when (route) {
            Route.Welcome -> WelcomeScreen(
                onStart = { nav.go(Route.Login) },
                onHaveAccount = { nav.go(Route.Login) },
            )

            Route.Login -> LoginScreen(
                store = store,
                onBack = { nav.go(Route.Welcome) },
                onForgot = { nav.go(Route.ForgotPassword) },
                onSignUp = { nav.go(Route.SignUp) },
                onLoggedIn = {
                    val dni = store.currentUser()?.dni.orEmpty()
                    if (store.preferencesSetupCompleted(dni)) {
                        nav.reset(selectedHome())
                    } else {
                        store.beginPreferencesSetup(dni)
                        nav.go(Route.Preferences)
                    }
                },
            )

            Route.SignUp -> SignUpScreen(
                store = store,
                onBack = { nav.go(Route.Login) },
                onGoToLogin = { nav.go(Route.Login) },
            )

            Route.ForgotPassword -> ForgotPasswordScreen(
                store = store,
                onExit = { nav.back() },
                onGoToLogin = { nav.go(Route.Login) },
                onSupport = { nav.go(Route.Support) },
            )

            Route.Preferences -> PreferencesScreen(
                store = store,
                onBack = { nav.go(Route.Login) },
                onContinue = { _ ->
                    store.completePreferencesSetup(store.currentUser()?.dni.orEmpty())
                    nav.reset(selectedHome())
                },
                onSkip = {
                    store.completePreferencesSetup(store.currentUser()?.dni.orEmpty())
                    selectNormalMode()
                },
            )

            Route.Home -> HomeTutorial(store, simple = false, active = route == currentRoute && selectedHome() == Route.Home) { target ->
                HomeScreen(store = store, go = go, target = target)
            }

            Route.HomeSimple -> HomeTutorial(store, simple = true, active = route == currentRoute && selectedHome() == Route.HomeSimple) { target -> HomeSimpleScreen(
                target = target,
                go = go,
                onNormalMode = { selectNormalMode() },
            ) }

            Route.Search -> SearchScreen(
                onBack = { nav.back() },
                go = go,
                onPick = openWizard,
            )

            Route.TramiteWizard -> TramiteWizardScreen(
                type = wizardType,
                familyDnis = familyWizardDnis,
                store = store,
                onExit = { nav.back() },
                go = go,
            )

            Route.TramiteDetail -> TramiteDetailScreen(
                store = store,
                initialTab = detailTab,
                onBack = { nav.back() },
                go = { r -> if (r == Route.TramiteWizard) openWizard("terreno") else go(r) },
            )

            Route.RequisitoDetail -> RequisitoDetailScreen(
                onBack = { nav.back() },
                go = go,
                onEntity = openEntity,
            )

            Route.Templates -> TemplatesScreen(store = store, onExit = { nav.back() }, go = go)

            Route.Translator -> TranslatorScreen(onBack = { nav.back() })

            Route.Documents -> DocumentsScreen(store = store, onExit = { nav.back() }, go = go)

            Route.Family -> FamilyScreen(
                store = store,
                onExit = { nav.back() },
                go = go,
                onFamilyWizard = { dnis -> openWizard("herencia"); familyWizardDnis=dnis },
            )

            Route.Help -> HelpScreen(onExit = { nav.back() }, go = go)

            Route.CompleteGuide -> CompleteGuideScreen(store = store, onBack = { nav.back() }, go = go)

            Route.Support -> SupportScreen(onBack = { nav.back() })

            Route.MyTramites -> MyTramitesScreen(
                initialTramiteId = selectedTramiteId,
                store = store,
                onBack = { nav.back() },
                go = go,
                onOpenWizard = openWizard,
            )

            Route.BeforeVisit -> BeforeVisitScreen(store, { nav.back() },
                { nav.go(Route.CitizenRoute) }, openWizard)

            Route.CitizenRoute -> CitizenRouteScreen(
                store = store,
                onExit = { nav.back() },
                go = go,
                onEntity = openEntity,
                onOpenWizard = openWizard,
            )

            Route.Alerts -> AlertsScreen(store = store, onExit = { nav.back() }, go = go,
                onOpenTramite = { id ->
                    if (store.getTramites().any { it.id==id }) { selectedTramiteId=id; nav.go(Route.MyTramites) }
                })

            Route.SimpleFlow -> SimpleFlowScreen(onExit = { nav.back() }, go = go)

            Route.Profile -> ProfileScreen(
                store = store,
                showUpdated = profileUpdated,
                onAccountDeleted = { familyWizardDnis=emptyList(); selectedTramiteId=null; nav.reset(Route.Welcome, Route.Login) },
                onBack = { nav.back() },
                go = go,
                onLogout = {
                    familyWizardDnis=emptyList(); selectedTramiteId=null
                    store.setRememberSession(false)
                    store.setCurrentUser(null)
                    nav.reset(Route.Welcome, Route.Login)
                },
            )

            Route.EditProfile -> EditProfileScreen(
                store = store,
                onBack = { nav.back() },
                onSaved = {
                    nav.back()
                    if (nav.current != Route.Profile) nav.go(Route.Profile)
                    profileUpdated = true
                },
            )

            Route.Accessibility -> AccessibilityScreen(
                store = store,
                onBack = { nav.go(Route.Profile) },
            )
        }
        }
    }
}
