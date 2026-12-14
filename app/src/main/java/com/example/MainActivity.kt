package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FloorPlanRepository
import com.example.data.PlanCraftDatabase
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProjectsDashboardScreen
import com.example.ui.theme.PlanCraftTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var isDarkTheme by rememberSaveable { mutableStateOf(true) }
            PlanCraftTheme(darkTheme = isDarkTheme) {
                PlanCraftStudioRoot(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { isDarkTheme = !isDarkTheme }
                )
            }
        }
    }
}

@Composable
private fun PlanCraftStudioRoot(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val studioViewModel: StudioViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = PlanCraftDatabase.getInstance(app)
                StudioViewModel(
                    repository = FloorPlanRepository(db.floorPlanDao())
                )
            }
        }
    )

    val projectsState by studioViewModel.projectsState.collectAsStateWithLifecycle()
    val editorState by studioViewModel.editorState.collectAsStateWithLifecycle()

    when {
        editorState.isInitializing -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        editorState.activeProject != null -> {
            EditorScreen(
                state = editorState,
                viewModel = studioViewModel,
                onNavigateBack = studioViewModel::closeProject
            )
        }

        else -> {
            ProjectsDashboardScreen(
                projectsState = projectsState,
                statusMessage = editorState.statusMessage,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onClearStatusMessage = studioViewModel::clearStatusMessage,
                onOpenProject = studioViewModel::openProject,
                onCreateFromTemplate = studioViewModel::createFromTemplate,
                onRenameProject = studioViewModel::renameProject,
                onDeleteProject = studioViewModel::deleteProject
            )
        }
    }
}
