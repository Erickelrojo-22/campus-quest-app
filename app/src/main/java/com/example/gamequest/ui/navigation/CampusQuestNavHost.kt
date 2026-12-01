package com.example.gamequest.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.compose.currentBackStackEntryAsState
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.gamequest.di.CampusQuestDependencies
import com.example.gamequest.data.session.*
import com.example.gamequest.data.local.entity.Rol
import com.example.gamequest.ui.auth.AuthViewModel
import com.example.gamequest.ui.auth.LoginScreen
import com.example.gamequest.ui.auth.RegisterScreen
import com.example.gamequest.ui.auth.RegisterViewModel
import com.example.gamequest.ui.auth.LocalTutorSetupScreen
import com.example.gamequest.ui.auth.LocalTutorSetupViewModel

import com.example.gamequest.ui.badges.BadgeEarnedViewModel
import com.example.gamequest.ui.badges.BadgeEarnedScreen
import com.example.gamequest.ui.badges.BadgesScreen
import com.example.gamequest.ui.badges.BadgesViewModel
import com.example.gamequest.ui.common.GenericViewModelFactory
import com.example.gamequest.ui.common.SessionViewModel
import com.example.gamequest.ui.common.bottomTabs
import com.example.gamequest.ui.common.indiceDeTab
import com.example.gamequest.ui.crud.MissionFormEventos
import com.example.gamequest.ui.crud.MissionFormScreen
import com.example.gamequest.ui.crud.MissionFormViewModel
import com.example.gamequest.ui.crud.MissionManagementScreen
import com.example.gamequest.ui.crud.MissionManagementViewModel
import com.example.gamequest.ui.home.HomeScreen
import com.example.gamequest.ui.home.HomeViewModel
import com.example.gamequest.ui.missions.MissionDetailScreen
import com.example.gamequest.ui.missions.MissionDetailViewModel
import com.example.gamequest.ui.missions.MissionsScreen
import com.example.gamequest.ui.missions.MissionsViewModel
import com.example.gamequest.ui.profile.ProfileEventos
import com.example.gamequest.ui.profile.ProfileScreen
import com.example.gamequest.ui.profile.ProfileViewModel
import com.example.gamequest.ui.scanner.ScannerScreen
import com.example.gamequest.ui.scanner.ScannerViewModel
import com.example.gamequest.ui.settings.SettingsScreen
import com.example.gamequest.ui.settings.SettingsViewModel
import com.example.gamequest.ui.splash.SplashScreen

/**
 * Vuelve al contenedor de pestañas ([Routes.MAIN]) mostrando la pestaña [route]
 * (una de [Routes.HOME], [Routes.MISSIONS], [Routes.SCANNER], ...). La petición viaja
 * en el `savedStateHandle` de la entrada MAIN y [MainTabsScreen] la atiende.
 */
private fun NavHostController.mostrarTab(route: String, puntoDestinoId: Int? = null) {
    val indice = indiceDeTab(route)
    if (indice >= 0) {
        runCatching {
            val handle = getBackStackEntry(Routes.MAIN).savedStateHandle
            handle[Routes.KEY_TAB_SOLICITADA] = indice
            if (puntoDestinoId != null) {
                handle[Routes.KEY_PUNTO_DESTINO] = puntoDestinoId
            }
        }
    }
    popBackStack(Routes.MAIN, inclusive = false)
}

@Composable
fun CampusQuestNavHost(container: CampusQuestDependencies) {
    val navController = rememberNavController()
    val sessionViewModel: SessionViewModel = viewModel(
        factory = GenericViewModelFactory { SessionViewModel(container.sessionCoordinator) }
    )
    val state by sessionViewModel.state.collectAsStateWithLifecycle()
    CampusQuestNavGraph(navController, state, container,
        sessionViewModel::iniciarSesion, sessionViewModel::cerrarSesion, sessionViewModel::retry)
}

@Composable
fun CampusQuestNavGraph(navController: NavHostController, sessionState: SessionState,
    container: CampusQuestDependencies, onLogin: (Int) -> Unit, onLogout: () -> Unit,
    onRetryRestore: () -> Unit) {
    val auth = sessionState as? SessionState.Authenticated
    val userFlow = remember(auth?.localUserId) {
        auth?.let { container.campusRepository.observarUsuario(it.localUserId) } ?: flowOf(null)
    }
    val storedUser by userFlow.collectAsStateWithLifecycle(null)
    val usuario = storedUser?.takeIf { it.id == auth?.localUserId }
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var lastUserId by rememberSaveable { mutableStateOf<Int?>(null) }
    val signedOutRoutes = setOf(Routes.LOGIN, Routes.REGISTER) +
        if (container.tutorSetupRepository != null) setOf(Routes.LOCAL_TUTOR_SETUP) else emptySet()
    val publicRoutes = signedOutRoutes + Routes.SPLASH
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val reason = (sessionState as? SessionState.SignedOut)?.reason
    LaunchedEffect(reason) { reason?.let { snackbar.showSnackbar(it) } }
    LaunchedEffect(sessionState, route) {
        fun replaceRoot(destination: String) {
            navController.navigate(destination) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
        }
        when (sessionState) {
            // Private destinations render a loader until the saved stack's owner is resolved.
            SessionState.Restoring -> Unit
            is SessionState.RecoveryRequired -> {
                if (route != null && route != Routes.SPLASH) replaceRoot(Routes.SPLASH)
            }
            is SessionState.SignedOut -> {
                lastUserId = null
                if (route != null && route !in signedOutRoutes) replaceRoot(Routes.LOGIN)
            }
            is SessionState.Authenticated -> {
                if (route != null) {
                    if (lastUserId != sessionState.localUserId || route in publicRoutes)
                        replaceRoot(Routes.MAIN)
                    lastUserId = sessionState.localUserId
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    NavHost(navController = navController, startDestination = Routes.SPLASH) {

        composable(Routes.SPLASH) {
            if (sessionState is SessionState.RecoveryRequired) {
                androidx.compose.foundation.layout.Column(
                    Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Text(sessionState.message)
                    TextButton(onClick = onRetryRestore) { Text("Reintentar") }
                    TextButton(onClick = onLogout) { Text("Volver al inicio de sesi\u00f3n") }
                }
            } else SplashScreen()
        }

        composable(Routes.LOGIN) {
            val authViewModel: AuthViewModel = viewModel(factory = GenericViewModelFactory { AuthViewModel(container.authRepository) })
            val estadoAcceso by authViewModel.uiState.collectAsStateWithLifecycle()
            LoginScreen(
                uiState = estadoAcceso,
                onModoInstitucionalChange = authViewModel::onModoInstitucionalChange,
                onCorreoChange = authViewModel::onCorreoChange,
                onContrasenaChange = authViewModel::onContrasenaChange,
                onNombreChange = authViewModel::onNombreChange,
                onSeleccionarUsuarioPrueba = authViewModel::onSeleccionarUsuarioPrueba,
                onIniciarSesion = {
                    authViewModel.iniciarSesion { usuarioLogueado -> onLogin(usuarioLogueado.id) }
                },
                onIrARegistro = {
                    navController.navigate(Routes.REGISTER)
                },
                onConfigurarTutorLocal = container.tutorSetupRepository?.let { { navController.navigate(Routes.LOCAL_TUTOR_SETUP) } }
            )
        }

        composable(Routes.LOCAL_TUTOR_SETUP) {
            val setup = container.tutorSetupRepository
            if (setup == null) {
                AccesoNoAutorizado { navController.popBackStack() }
            } else {
                val setupViewModel: LocalTutorSetupViewModel = viewModel(
                    factory = GenericViewModelFactory { LocalTutorSetupViewModel(setup) }
                )
                val estadoTutor by setupViewModel.state.collectAsStateWithLifecycle()
                LocalTutorSetupScreen(
                    state = estadoTutor,
                    onNombresChange = setupViewModel::nombres,
                    onCorreoChange = setupViewModel::correo,
                    onCarreraChange = setupViewModel::carrera,
                    onContrasenaChange = setupViewModel::contrasena,
                    onGuardar = {
                        setupViewModel.save {
                            navController.navigate(Routes.MAIN) { popUpTo(Routes.LOGIN) { inclusive = true } }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable(Routes.REGISTER) {
            val registerViewModel: RegisterViewModel = viewModel(factory = GenericViewModelFactory { RegisterViewModel(container.authRepository) })
            val estadoRegistro by registerViewModel.uiState.collectAsStateWithLifecycle()
            RegisterScreen(
                uiState = estadoRegistro,
                onNombresChange = registerViewModel::onNombresChange,
                onCorreoChange = registerViewModel::onCorreoChange,
                onCarreraChange = registerViewModel::onCarreraChange,
                onContrasenaChange = registerViewModel::onContrasenaChange,
                onConfirmarContrasenaChange = registerViewModel::onConfirmarContrasenaChange,
                onRegistrar = {
                    registerViewModel.registrar { usuarioRegistrado -> onLogin(usuarioRegistrado.id) }
                },
                onVolverALogin = {
                    navController.popBackStack()
                }
            )
        }

        // Las 5 pestañas viven en un carrusel (deslizable) dentro de una sola ruta.
        // Cada ViewModel se crea al mostrar su página por primera vez (carga perezosa)
        // y queda asociado a esta entrada, así que sobrevive al cambiar de pestaña.
        composable(Routes.MAIN) { entrada ->
            val usuarioId = auth?.localUserId
            if (usuarioId == null) {
                CargandoPantallaCompleta()
            } else {
                val tabSolicitada by entrada.savedStateHandle
                    .getStateFlow(Routes.KEY_TAB_SOLICITADA, -1)
                    .collectAsStateWithLifecycle()
                val puntoDestinoId by entrada.savedStateHandle
                    .getStateFlow<Int?>(Routes.KEY_PUNTO_DESTINO, null)
                    .collectAsStateWithLifecycle()

                MainTabsScreen(
                    tabSolicitada = tabSolicitada,
                    onTabSolicitadaAtendida = {
                        entrada.savedStateHandle[Routes.KEY_TAB_SOLICITADA] = -1
                    }
                ) { tab, activa ->
                    when (bottomTabs[tab].route) {
                        Routes.HOME -> {
                            val homeViewModel: HomeViewModel = viewModel(
                                key = "home-$usuarioId",
                                factory = GenericViewModelFactory {
                                    HomeViewModel(container.campusRepository, usuarioId, container.preferencesRepository)
                                }
                            )
                            val estadoInicio by homeViewModel.uiState.collectAsStateWithLifecycle()
                            HomeScreen(
                                uiState = estadoInicio,
                                onBusquedaChange = homeViewModel::onBusquedaChange,
                                onTutorialVisto = homeViewModel::marcarTutorialVisto,
                                puntoDestinoId = puntoDestinoId,
                                onPuntoDestinoAtendido = {
                                    entrada.savedStateHandle[Routes.KEY_PUNTO_DESTINO] = null
                                },
                                onMisionClick = { misionId ->
                                    container.soundEffectManager.play(com.example.gamequest.util.SoundEffect.CLICK)
                                    navController.navigate(Routes.missionDetail(misionId))
                                }
                            )
                        }

                        Routes.MISSIONS -> {
                            val missionsViewModel: MissionsViewModel = viewModel(
                                key = "missions-$usuarioId",
                                factory = GenericViewModelFactory { MissionsViewModel(container.campusRepository, usuarioId) }
                            )
                            MissionsScreen(
                                uiState = missionsViewModel.uiState.collectAsStateWithLifecycle().value,
                                onBusquedaChange = missionsViewModel::onBusquedaChange,
                                onFiltroChange = missionsViewModel::onFiltroChange,
                                onLimpiarBusqueda = missionsViewModel::limpiarBusqueda,
                                onMisionClick = { misionId ->
                                    container.soundEffectManager.play(com.example.gamequest.util.SoundEffect.CLICK)
                                    navController.navigate(Routes.missionDetail(misionId))
                                }
                            )
                        }

                        Routes.SCANNER -> {
                            val scannerViewModel: ScannerViewModel = viewModel(
                                key = "scanner-$usuarioId",
                                factory = GenericViewModelFactory { ScannerViewModel(container.campusRepository, usuarioId) }
                            )
                            val estadoEscaner by scannerViewModel.uiState.collectAsStateWithLifecycle()
                            val mostrarDialogoManual by scannerViewModel.mostrarDialogoManual.collectAsStateWithLifecycle()
                            val codigoManual by scannerViewModel.codigoManual.collectAsStateWithLifecycle()
                            ScannerScreen(
                                uiState = estadoEscaner,
                                mostrarDialogoManual = mostrarDialogoManual,
                                codigoManual = codigoManual,
                                onQrDetectado = scannerViewModel::validar,
                                onReiniciar = scannerViewModel::reiniciar,
                                onAbrirDialogoManual = scannerViewModel::abrirDialogoManual,
                                onCerrarDialogoManual = scannerViewModel::cerrarDialogoManual,
                                onCodigoManualChange = scannerViewModel::onCodigoManualChange,
                                onValidarCodigoManual = scannerViewModel::validarCodigoManual,
                                activa = activa,
                                onBack = { navController.mostrarTab(Routes.HOME) },
                                onMisionCompletada = { misionId ->
                                    // Deja el escáner listo: al volver atrás no debe mostrar el resultado anterior.
                                    scannerViewModel.reiniciar()
                                    navController.navigate(Routes.badgeEarned(misionId))
                                }
                            )
                        }

                        Routes.BADGES -> {
                            val badgesViewModel: BadgesViewModel = viewModel(
                                key = "badges-$usuarioId",
                                factory = GenericViewModelFactory { BadgesViewModel(container.campusRepository, usuarioId) }
                            )
                            val estadoInsignias by badgesViewModel.estado.collectAsStateWithLifecycle()
                            BadgesScreen(
                                estado = estadoInsignias,
                                usuarioActualId = usuarioId,
                                onSeleccionarInsignia = badgesViewModel::seleccionarInsignia,
                                onCerrarDetalleInsignia = badgesViewModel::cerrarDetalleInsignia
                            )
                        }

                        else -> {
                            val profileViewModel: ProfileViewModel = viewModel(
                                key = "profile-$usuarioId",
                                factory = GenericViewModelFactory {
                                    ProfileViewModel(
                                        campusRepository = container.campusRepository,
                                        preferencesRepository = container.preferencesRepository,
                                        usuarioId = usuarioId
                                    )
                                }
                            )
                            val estadoPerfil by profileViewModel.uiState.collectAsStateWithLifecycle()
                            val eventosPerfil = remember(profileViewModel) {
                                ProfileEventos(
                                    toggleSpriteAnim = profileViewModel::toggleSpriteAnim,
                                    abrirEditor = profileViewModel::abrirEditor,
                                    cerrarEditor = profileViewModel::cerrarEditor,
                                    onEditorSpeciesChange = profileViewModel::onEditorSpeciesChange,
                                    onEditorColorSelected = profileViewModel::onEditorColorSelected,
                                    onEditorActiveZoneChange = profileViewModel::onEditorActiveZoneChange,
                                    toggleEditorPreviewAnim = profileViewModel::toggleEditorPreviewAnim,
                                    restablecerEditor = profileViewModel::restablecerEditor,
                                    guardarAvatar = profileViewModel::guardarAvatar,
                                    abrirTimeline = profileViewModel::abrirTimeline,
                                    cerrarTimeline = profileViewModel::cerrarTimeline,
                                    abrirAdventurerCard = profileViewModel::abrirAdventurerCard,
                                    cerrarAdventurerCard = profileViewModel::cerrarAdventurerCard,
                                    abrirOnboarding = profileViewModel::abrirOnboarding,
                                    cerrarOnboarding = profileViewModel::cerrarOnboarding,
                                    abrirRanking = profileViewModel::abrirRanking,
                                    cerrarRanking = profileViewModel::cerrarRanking
                                )
                            }
                            ProfileScreen(
                                uiState = estadoPerfil,
                                eventos = eventosPerfil,
                                onSettings = { navController.navigate(Routes.SETTINGS) },
                                onMissionManagement = { navController.navigate(Routes.MISSION_MANAGEMENT) },
                                onCerrarSesion = {
                                    onLogout()
                                }
                            )
                        }
                    }
                }
            }
        }

        composable(
            Routes.MISSION_DETAIL,
            arguments = listOf(navArgument("misionId") { type = NavType.IntType })
        ) { backStackEntry ->
            val usuarioId = auth?.localUserId
            val misionId = backStackEntry.arguments?.getInt("misionId") ?: -1
            if (usuarioId == null) {
                CargandoPantallaCompleta()
            } else {
                val detailViewModel: MissionDetailViewModel = viewModel(
                    key = "detail-$misionId-$usuarioId",
                    factory = GenericViewModelFactory { MissionDetailViewModel(container.campusRepository, misionId, usuarioId) }
                )
                val estadoDetalle by detailViewModel.estado.collectAsStateWithLifecycle()
                MissionDetailScreen(
                    estado = estadoDetalle,
                    onBack = {
                        container.soundEffectManager.play(com.example.gamequest.util.SoundEffect.CLICK)
                        navController.popBackStack()
                    },
                    onEscanear = {
                        container.soundEffectManager.play(com.example.gamequest.util.SoundEffect.CLICK)
                        navController.mostrarTab(Routes.SCANNER)
                    },
                    onVerRuta = {
                        container.soundEffectManager.play(com.example.gamequest.util.SoundEffect.CLICK)
                        val targetPuntoId = estadoDetalle.punto?.id
                        navController.mostrarTab(Routes.HOME, puntoDestinoId = targetPuntoId)
                    }
                )
            }
        }

        composable(
            Routes.BADGE_EARNED,
            arguments = listOf(navArgument("misionId") { type = NavType.IntType })
        ) { backStackEntry ->
            val usuarioId = auth?.localUserId
            val misionId = backStackEntry.arguments?.getInt("misionId") ?: -1
            if (usuarioId == null) {
                CargandoPantallaCompleta()
            } else {
                val badgeViewModel: BadgeEarnedViewModel = viewModel(
                    key = "badge-$misionId-$usuarioId",
                    factory = GenericViewModelFactory { BadgeEarnedViewModel(container.campusRepository, misionId, usuarioId) }
                )
                val estadoInsignia by badgeViewModel.estado.collectAsStateWithLifecycle()
                BadgeEarnedScreen(
                    estado = estadoInsignia,
                    onSiguienteMision = {
                        navController.mostrarTab(Routes.MISSIONS)
                    }
                )
            }
        }

        composable(Routes.SETTINGS) {
            if (auth == null) { CargandoPantallaCompleta(); return@composable }
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = GenericViewModelFactory { SettingsViewModel(container.preferencesRepository) }
            )
            val preferencias by settingsViewModel.preferencias.collectAsStateWithLifecycle()
            SettingsScreen(
                prefs = preferencias,
                onTemaOscuroChange = settingsViewModel::setTemaOscuro,
                onRecordatoriosMisionChange = settingsViewModel::setRecordatoriosMision,
                onAvisosCampusChange = settingsViewModel::setAvisosCampus,
                onSonidoVibracionChange = settingsViewModel::setSonidoVibracion,
                onDescargarMapaChange = settingsViewModel::setDescargarMapaSinConexion,
                onBack = { navController.popBackStack() },
                onCerrarSesion = {
                    onLogout()
                }
            )
        }

        composable(Routes.MISSION_MANAGEMENT) {
            if (auth == null) { CargandoPantallaCompleta(); return@composable }
            if (usuario?.rol == Rol.TUTOR) {
                val managementViewModel: MissionManagementViewModel = viewModel(
                    factory = GenericViewModelFactory { MissionManagementViewModel(container.campusRepository) }
                )
                val misiones by managementViewModel.misiones.collectAsStateWithLifecycle()
                val misionAEliminar by managementViewModel.misionAEliminar.collectAsStateWithLifecycle()
                MissionManagementScreen(
                    misiones = misiones,
                    misionAEliminar = misionAEliminar,
                    onSolicitarEliminacion = managementViewModel::solicitarEliminacion,
                    onConfirmarEliminacion = managementViewModel::confirmarEliminacion,
                    onCancelarEliminacion = managementViewModel::cancelarEliminacion,
                    onBack = { navController.popBackStack() },
                    onNuevaMision = { navController.navigate(Routes.missionFormNuevo()) },
                    onEditarMision = { puntoId -> navController.navigate(Routes.missionFormEditar(puntoId)) }
                )
            } else {
                AccesoNoAutorizado { navController.popBackStack() }
            }
        }

        composable(
            Routes.MISSION_FORM,
            arguments = listOf(navArgument("puntoId") { type = NavType.IntType; defaultValue = -1 })
        ) { backStackEntry ->
            if (auth == null) {
                CargandoPantallaCompleta()
            } else if (usuario?.rol == Rol.TUTOR) {
                val puntoId = backStackEntry.arguments?.getInt("puntoId")?.takeIf { it > 0 }
                val formViewModel: MissionFormViewModel = viewModel(
                    key = "form-$puntoId",
                    factory = GenericViewModelFactory { MissionFormViewModel(container.campusRepository, puntoId) }
                )
                val estadoFormulario by formViewModel.state.collectAsStateWithLifecycle()
                val eventosFormulario = remember(formViewModel) {
                    MissionFormEventos(
                        onTitulo = formViewModel::onTitulo,
                        onNombreLugar = formViewModel::onNombreLugar,
                        onCategoriaExpandida = formViewModel::onCategoriaExpandida,
                        onCategoria = formViewModel::onCategoria,
                        onHorario = formViewModel::onHorario,
                        onTramites = formViewModel::onTramites,
                        onDescripcionPista = formViewModel::onDescripcionPista,
                        onPuntos = formViewModel::onPuntos,
                        onTiempo = formViewModel::onTiempo,
                        onDificultad = formViewModel::onDificultad,
                        onInsigniaNombre = formViewModel::onInsigniaNombre,
                        onInsigniaEmoji = formViewModel::onInsigniaEmoji,
                        onCodigoQr = formViewModel::onCodigoQr,
                        onGenerarCodigoQr = formViewModel::generarCodigoQr,
                        onGuardar = { formViewModel.guardar { navController.popBackStack() } }
                    )
                }
                MissionFormScreen(
                    estado = estadoFormulario,
                    eventos = eventosFormulario,
                    onCancelar = { navController.popBackStack() }
                )
            } else {
                AccesoNoAutorizado { navController.popBackStack() }
            }
        }
    }
    androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun CargandoPantallaCompleta() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun AccesoNoAutorizado(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No tienes permisos para acceder a esta sección.")
            TextButton(onClick = onBack) { Text("Volver") }
        }
    }
}
