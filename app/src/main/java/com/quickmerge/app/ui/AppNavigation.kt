package com.quickmerge.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.ui.components.LoadingView
import com.quickmerge.app.ui.components.appContainer
import com.quickmerge.app.ui.create.CreatePrScreen
import com.quickmerge.app.ui.home.HomeShell
import com.quickmerge.app.ui.login.LoginScreen
import com.quickmerge.app.ui.pr.PrDetailScreen
import com.quickmerge.app.ui.repos.RepoPullRequestsScreen
import com.quickmerge.app.ui.vpn.NetworkScreen

private fun e(value: String) = Uri.encode(value)

private fun prRoute(repo: RepoRef, id: Long) = "pr/${e(repo.owner)}/${e(repo.slug)}/$id?name=${e(repo.name)}"
private fun repoRoute(repo: RepoRef) = "repo/${e(repo.owner)}/${e(repo.slug)}?name=${e(repo.name)}"
private fun createRoute(repo: RepoRef?) = if (repo == null) "create" else "create?owner=${e(repo.owner)}&slug=${e(repo.slug)}&name=${e(repo.name)}"

@Composable
fun AppRoot() {
    val container = appContainer()
    val restored by container.session.restored.collectAsStateWithLifecycle()
    val session by container.session.session.collectAsStateWithLifecycle()
    when {
        !restored -> LoadingView()
        session == null -> LoggedOutNavigation()
        else -> MainNavigation()
    }
}

@Composable
private fun LoggedOutNavigation() {
    val nav = rememberNavController()
    val container = appContainer()
    NavHost(nav, startDestination = "login") {
        composable("login") { LoginScreen(container.session, onOpenNetwork = { nav.navigate("network") }) }
        composable("network") { StandaloneNetwork(onBack = { nav.popBackStack() }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StandaloneNetwork(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("VPN / ZTNA") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        }
    ) { padding -> NetworkScreen(Modifier.padding(padding)) }
}

@Composable
private fun MainNavigation() {
    val nav = rememberNavController()
    val repoArgs = listOf(
        navArgument("owner") { type = NavType.StringType },
        navArgument("slug") { type = NavType.StringType },
        navArgument("name") { type = NavType.StringType; defaultValue = "" },
    )
    fun repoFrom(args: android.os.Bundle?): RepoRef {
        val owner = args?.getString("owner").orEmpty()
        val slug = args?.getString("slug").orEmpty()
        return RepoRef(owner, slug, args?.getString("name")?.ifBlank { null } ?: slug)
    }

    NavHost(nav, startDestination = "home") {
        composable("home") {
            HomeShell(
                onOpenPr = { nav.navigate(prRoute(it.repo, it.id)) },
                onOpenRepo = { nav.navigate(repoRoute(it.ref)) },
                onCreatePr = { nav.navigate(createRoute(null)) },
            )
        }
        composable(
            "pr/{owner}/{slug}/{id}?name={name}",
            arguments = repoArgs + navArgument("id") { type = NavType.LongType },
        ) { entry ->
            PrDetailScreen(
                repo = repoFrom(entry.arguments),
                id = entry.arguments?.getLong("id") ?: 0,
                onBack = { nav.popBackStack() },
                onOpenNetwork = { nav.navigate("network") },
            )
        }
        composable("repo/{owner}/{slug}?name={name}", arguments = repoArgs) { entry ->
            val repo = repoFrom(entry.arguments)
            RepoPullRequestsScreen(
                repo = repo,
                onBack = { nav.popBackStack() },
                onOpenPr = { nav.navigate(prRoute(it.repo, it.id)) },
                onCreatePr = { nav.navigate(createRoute(repo)) },
                onOpenNetwork = { nav.navigate("network") },
            )
        }
        composable(
            "create?owner={owner}&slug={slug}&name={name}",
            arguments = listOf(
                navArgument("owner") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("slug") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val owner = entry.arguments?.getString("owner")
            val slug = entry.arguments?.getString("slug")
            val initial = if (owner != null && slug != null) RepoRef(owner, slug, entry.arguments?.getString("name") ?: slug) else null
            CreatePrScreen(
                initialRepo = initial,
                onBack = { nav.popBackStack() },
                onCreated = { pr ->
                    nav.navigate(prRoute(pr.repo, pr.id)) {
                        popUpTo("home")
                    }
                },
            )
        }
        composable("network") { StandaloneNetwork(onBack = { nav.popBackStack() }) }
    }
}
