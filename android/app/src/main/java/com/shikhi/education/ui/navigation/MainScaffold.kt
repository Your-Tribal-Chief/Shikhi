package com.shikhi.education.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.shikhi.education.R
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.feature.chapter.ChapterDetailScreen
import com.shikhi.education.feature.exams.ExamScreen
import com.shikhi.education.feature.exams.ExamsScreen
import com.shikhi.education.feature.leaderboard.LeaderboardScreen
import com.shikhi.education.feature.practice.PracticeScreen
import com.shikhi.education.feature.progress.ProgressScreen
import com.shikhi.education.feature.written.WrittenDetailScreen
import com.shikhi.education.feature.home.HomeScreen
import com.shikhi.education.feature.learn.ChapterListScreen
import com.shikhi.education.feature.learn.SubjectListScreen
import com.shikhi.education.feature.profile.EditProfileScreen
import com.shikhi.education.feature.profile.ProfileScreen
import com.shikhi.education.feature.profile.SettingsScreen
import com.shikhi.education.feature.tutor.TutorScreen
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable data object HomeRoute
@Serializable data object LearnRoute
@Serializable data object ExamsRoute
@Serializable data object TutorRoute
@Serializable data object ProfileRoute
@Serializable data class ChaptersRoute(val subjectId: String, val subjectName: String)
@Serializable data class ChapterDetailRoute(val chapterId: String, val subjectId: String, val title: String)
/** An empty chapterId means a test over the whole subject; durationSec 0 means untimed. */
@Serializable data class PracticeRoute(
    val chapterId: String, val subjectId: String, val mode: String, val count: Int, val durationSec: Int = 0, val negativeMark: Float = 0f,
)
@Serializable data class ExamRoute(val examId: String)
@Serializable data object LeaderboardRoute
@Serializable data object ProgressRoute
@Serializable data class WrittenDetailRoute(val chapterId: String, val questionId: String)
@Serializable data object EditProfileRoute
@Serializable data object SettingsRoute

private data class TopLevel(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val label: Int,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
)

private val topLevels = listOf(
    TopLevel(HomeRoute, HomeRoute::class, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    TopLevel(LearnRoute, LearnRoute::class, R.string.nav_learn, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    TopLevel(ExamsRoute, ExamsRoute::class, R.string.nav_exams, Icons.Filled.Quiz, Icons.Outlined.Quiz),
    TopLevel(TutorRoute, TutorRoute::class, R.string.nav_tutor, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    TopLevel(ProfileRoute, ProfileRoute::class, R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person),
)

@Composable
fun MainScaffold(profile: UserProfile, onSignOut: () -> Unit) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = topLevels.any { top -> destination?.hasRoute(top.routeClass) == true }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        // Inner screens handle the status bar via their top app bars.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevels.forEach { top ->
                        val selected = destination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(top.route) },
                            icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = null) },
                            label = { Text(stringResource(top.label), maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(padding),
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    profile = profile,
                    onOpenLearn = { navigateTopLevel(LearnRoute) },
                    onOpenExams = { navigateTopLevel(ExamsRoute) },
                    onOpenTutor = { navigateTopLevel(TutorRoute) },
                    onOpenExam = { navController.navigate(ExamRoute(it)) },
                    onOpenProgress = { navController.navigate(ProgressRoute) },
                )
            }
            composable<LearnRoute> {
                SubjectListScreen(
                    profile = profile,
                    onSubjectClick = { subject, name -> navController.navigate(ChaptersRoute(subject, name)) },
                )
            }
            composable<ChaptersRoute> { entry ->
                val route = entry.toRoute<ChaptersRoute>()
                ChapterListScreen(
                    subjectName = route.subjectName,
                    onBack = { navController.popBackStack() },
                    onChapterClick = { chapterId, title ->
                        navController.navigate(ChapterDetailRoute(chapterId, route.subjectId, title))
                    },
                )
            }
            composable<ChapterDetailRoute> { entry ->
                val route = entry.toRoute<ChapterDetailRoute>()
                ChapterDetailScreen(
                    onBack = { navController.popBackStack() },
                    onStartPractice = { mode, count ->
                        navController.navigate(PracticeRoute(route.chapterId, route.subjectId, mode.name, count))
                    },
                    onOpenWritten = { qid -> navController.navigate(WrittenDetailRoute(route.chapterId, qid)) },
                )
            }
            composable<PracticeRoute> {
                PracticeScreen(onClose = { navController.popBackStack() }, onExplain = { navigateTopLevel(TutorRoute) })
            }
            composable<WrittenDetailRoute> {
                WrittenDetailScreen(onBack = { navController.popBackStack() })
            }
            composable<ExamsRoute> {
                ExamsScreen(
                    profile = profile,
                    onOpenExam = { navController.navigate(ExamRoute(it)) },
                    onStartTest = { navController.navigate(it) },
                    onLeaderboard = { navController.navigate(LeaderboardRoute) },
                    onProgress = { navController.navigate(ProgressRoute) },
                )
            }
            composable<ExamRoute> {
                ExamScreen(
                    profile = profile,
                    onClose = { navController.popBackStack() },
                    onExplain = { navigateTopLevel(TutorRoute) },
                    onLeaderboard = { navController.navigate(LeaderboardRoute) },
                )
            }
            composable<LeaderboardRoute> { LeaderboardScreen(profile = profile, onBack = { navController.popBackStack() }) }
            composable<ProgressRoute> { ProgressScreen(onBack = { navController.popBackStack() }) }
            composable<TutorRoute> { TutorScreen(profile = profile, onOpenSettings = { navController.navigate(SettingsRoute) }) }
            composable<ProfileRoute> {
                ProfileScreen(
                    profile = profile,
                    onEditProfile = { navController.navigate(EditProfileRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenProgress = { navController.navigate(ProgressRoute) },
                    onOpenLeaderboard = { navController.navigate(LeaderboardRoute) },
                    onSignOut = onSignOut,
                )
            }
            composable<EditProfileRoute> {
                EditProfileScreen(profile = profile, onDone = { navController.popBackStack() })
            }
            composable<SettingsRoute> {
                SettingsScreen(profile = profile, onBack = { navController.popBackStack() })
            }
        }
    }
}
