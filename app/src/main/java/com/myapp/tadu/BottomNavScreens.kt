package com.myapp.tadu

import android.content.res.Resources
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.abs
import kotlin.math.sin
// Import for Lottie animations
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.myapp.tadu.ui.theme.DynamicColors
import com.myapp.tadu.ui.theme.LocalDynamicColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.SoftwareKeyboardController
import com.myapp.tadu.ui.theme.SwipeDateBackground
import com.myapp.tadu.view_model.TaskViewModel
import kotlinx.coroutines.CoroutineScope


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun BottomNavScreens(
    viewModel: TaskViewModel,
    currentRoute: String,
    today: LocalDate,
    modifier: Modifier = Modifier,
    undoToastManager: UndoToastManager
) {
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }

    // Memorize date calculations
    val dateInfo = remember(today) {
        val niceFormatter = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)
        DateInfo(
            today = today,
            niceFormatter = niceFormatter,
            currentYear = today.year,
            nicerDate = today.format(niceFormatter)
        )
    }

    val listState = rememberLazyListState()

    // Scroll to top on screen change
    LaunchedEffect(currentRoute) {
        listState.scrollToItem(0)
    }

    val taskList = viewModel.getPendingTasks.collectAsStateWithLifecycle(initialValue = listOf())
    val tasks = taskList.value

    // Observe UI state for keyboard management
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Handle keyboard management with smoother transitions
    LaunchedEffect(uiState.showBottomSheet, uiState.taskBeingEdited) {
        if (!uiState.showBottomSheet && !uiState.taskBeingEdited) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    // Memoize filtered tasks to avoid recomputation
    val tasksToDisplay = remember(tasks, currentRoute, searchQuery, selectedLabel, dateInfo) {
        filterTasks(tasks, currentRoute, searchQuery, selectedLabel, dateInfo)
    }

    // Get colors outside of remember block for consistency
    val dynamicColors = LocalDynamicColors.current
    val resources = LocalResources.current

    // Memoize grouped tasks with better performance
    val groupedTasks = remember(tasksToDisplay, dateInfo, currentRoute, searchQuery, selectedLabel, dynamicColors, resources) {
        groupTasks(tasksToDisplay, currentRoute, searchQuery, selectedLabel, dateInfo, dynamicColors, resources)
    }

    // Memoize label data
    val labelData = remember(tasks) {
        tasks.asSequence()
            .mapNotNull { task -> if (task.label.isNotBlank()) task.label else null }
            .groupingBy { it }
            .eachCount()
            .toList()
            .sortedBy { it.first }
    }

    // Clear state when switching routes with smooth transition
    LaunchedEffect(currentRoute) {
        if (currentRoute != "search") {
            keyboardController?.hide()
            focusManager.clearFocus()
            searchQuery = ""
            selectedLabel = null
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // Search section - only show when current route is "search"
        if (currentRoute == "search") {
            SearchSection(
                searchQuery = searchQuery,
                onSearchQueryChange = { query ->
                    searchQuery = query
                    if (query.isNotBlank()) {
                        selectedLabel = null
                    }
                },
                selectedLabel = selectedLabel,
                onLabelSelectionChange = { label ->
                    selectedLabel = label
                    keyboardController?.hide()
                    focusManager.clearFocus()
                },
                onClearSelection = { selectedLabel = null },
                labelData = labelData,
                searchFocusRequester = searchFocusRequester,
                keyboardController = keyboardController,
                focusManager = focusManager
            )
        }

        // Task list with optimized rendering
        TaskList(
            currentRoute = currentRoute,
            searchQuery = searchQuery,
            selectedLabel = selectedLabel,
            groupedTasks = groupedTasks,
            labelData = labelData,
            viewModel = viewModel,
            undoToastManager = undoToastManager,
            keyboardController = keyboardController,
            focusManager = focusManager,
            listState = listState,
            today = today,
        )
    }
}

// Data class for date information
private data class DateInfo(
    val today: LocalDate,
    val niceFormatter: DateTimeFormatter,
    val currentYear: Int,
    val nicerDate: String
)

// Data class for task groups
private data class TaskGroup(
    val title: String,
    val tasks: List<Task>,
    val color: Color
)

// Separate function for filtering tasks - more efficient
@RequiresApi(Build.VERSION_CODES.O)
private fun filterTasks(
    tasks: List<Task>,
    currentRoute: String,
    searchQuery: String,
    selectedLabel: String?,
    dateInfo: DateInfo
): List<Task> {

    return when (currentRoute) {
        "today" -> tasks.filter { task ->
            val taskDate = Deadline.parse(task.deadline, dateInfo.currentYear)
            taskDate != null && !taskDate.isAfter(dateInfo.today) // includes overdue + today
        }


        "search" -> when {
            searchQuery.isNotBlank() -> tasks.filter { it.title.contains(searchQuery, ignoreCase = true) }
            selectedLabel != null -> tasks.filter { it.label.equals(selectedLabel, ignoreCase = true) }
            else -> emptyList()
        }
        "inbox" -> tasks
        else -> tasks
    }
}


// Separate function for grouping tasks - more efficient
@RequiresApi(Build.VERSION_CODES.O)
private fun groupTasks(
    tasksToDisplay: List<Task>,
    currentRoute: String,
    searchQuery: String,
    selectedLabel: String?,
    dateInfo: DateInfo,
    colors: DynamicColors,
    resources: Resources
): List<TaskGroup> {
    return when {
        currentRoute == "search" -> {
            val sortedTasks = tasksToDisplay.sortedBy { task ->
                (if (task.priority.isBlank()) "4" else task.priority).toInt()
            }
            if (sortedTasks.isNotEmpty()) {
                val title = when {
                    searchQuery.isNotBlank() -> resources.getString(R.string.search_results)
                    selectedLabel != null -> resources.getString(R.string.tasks_with_label, selectedLabel)
                    else -> resources.getString(R.string.tasks_title)
                }
                listOf(TaskGroup(title, sortedTasks, colors.accentText))
            } else {
                emptyList()
            }
        }
        currentRoute == "inbox" -> {
            if (tasksToDisplay.isNotEmpty()) {
                val sortedTasks = tasksToDisplay.sortedBy { it.date }
                listOf(TaskGroup(resources.getString(R.string.all_tasks), sortedTasks, colors.mutedText))
            } else {
                emptyList()
            }
        }
        else -> {
            val (overdueTasks, todayTasks, futureTasks) = categorizeTasksByDate(tasksToDisplay, dateInfo)

            val sortByPriority: (List<Task>) -> List<Task> = { taskList ->
                taskList.sortedBy { task ->
                    (if (task.priority.isBlank()) "4" else task.priority).toInt()
                }
            }

            listOfNotNull(
                if (overdueTasks.isNotEmpty()) TaskGroup(resources.getString(R.string.overdue), sortByPriority(overdueTasks), colors.redYesterday) else null,
                if (todayTasks.isNotEmpty()) TaskGroup(dateInfo.nicerDate, sortByPriority(todayTasks), colors.accentText) else null,
                if (futureTasks.isNotEmpty()) TaskGroup(resources.getString(R.string.upcoming), sortByPriority(futureTasks), colors.mutedText) else null
            )
        }
    }
}

// Helper function to categorize tasks by date
@RequiresApi(Build.VERSION_CODES.O)
private fun categorizeTasksByDate(
    tasks: List<Task>,
    dateInfo: DateInfo
): Triple<MutableList<Task>, MutableList<Task>, MutableList<Task>> {

    val overdueTasks = mutableListOf<Task>()
    val todayTasks = mutableListOf<Task>()
    val futureTasks = mutableListOf<Task>()

    tasks.forEach { task ->
        val taskDate = Deadline.parse(task.deadline, dateInfo.currentYear)

        when {
            taskDate == null -> todayTasks.add(task) // keep prior fallback behavior
            taskDate.isBefore(dateInfo.today) -> overdueTasks.add(task)
            taskDate.isEqual(dateInfo.today) -> todayTasks.add(task)
            else -> futureTasks.add(task)
        }
    }

    return Triple(overdueTasks, todayTasks, futureTasks)
}


@Composable
private fun SearchSection(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedLabel: String?,
    onLabelSelectionChange: (String?) -> Unit,
    onClearSelection: () -> Unit,
    labelData: List<Pair<String, Int>>,
    searchFocusRequester: FocusRequester,
    keyboardController: SoftwareKeyboardController?,
    focusManager: FocusManager
) {
    val colorScheme = MaterialTheme.colorScheme

    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = {
            Text(
                text = stringResource(R.string.search_hint),
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f) // subtle adaptive text
            )
        },
        leadingIcon = {
            Icon(
                Icons.Default.Search,
                                    contentDescription = stringResource(R.string.action_search),
                tint = colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = {
                        onSearchQueryChange("")
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                ) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .focusRequester(searchFocusRequester),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = colorScheme.surfaceContainer,
            focusedTextColor = colorScheme.onSurface,
            unfocusedTextColor = colorScheme.onSurface,
            cursorColor = colorScheme.primary
        ),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        )
    )

    // Label selection UI
    if (selectedLabel != null) {
        SelectedLabelSection(
            selectedLabel = selectedLabel,
            onClearSelection = onClearSelection
        )
    } else if (searchQuery.isBlank()) {
        LabelFilterSection(
            labelData = labelData,
            onLabelSelected = { label ->
                onLabelSelectionChange(label)
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        )
    }
}


@Composable
private fun SelectedLabelSection(
    selectedLabel: String,
    onClearSelection: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onClearSelection() }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = LocalDynamicColors.current.accentText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.action_back_to_labels),
                fontSize = 14.sp,
                color = LocalDynamicColors.current.accentText,
                fontWeight = FontWeight.Medium
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.labels_showing),
                fontSize = 14.sp,
                color = LocalDynamicColors.current.mutedText,
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(LocalDynamicColors.current.niceColor.copy(alpha = 0.1f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = selectedLabel,
                    fontSize = 14.sp,
                    color = LocalDynamicColors.current.accentText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelFilterSection(
    labelData: List<Pair<String, Int>>,
    onLabelSelected: (String) -> Unit
) {
    if (labelData.isNotEmpty()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.labels_filter_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(LocalDynamicColors.current.niceColor.copy(alpha = 0.1f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = pluralStringResource(R.plurals.label_count, labelData.size, labelData.size),
                        fontSize = 12.sp,
                        color = LocalDynamicColors.current.accentText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                labelData.forEach { (label, count) ->
                    LabelChip(
                        label = label,
                        count = count,
                        onClick = { onLabelSelected(label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LabelChip(
    label: String,
    count: Int,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LocalDynamicColors.current.niceColor.copy(alpha = 0.1f))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontSize = 14.sp,
                color = LocalDynamicColors.current.accentText,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(LocalDynamicColors.current.niceColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 10.sp,
                    color = LocalDynamicColors.current.onAccent,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 10.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

// ENHANCED: Lottie Animation Empty State Component with smooth loading
@Composable
private fun LottieEmptyState(
    currentRoute: String,
    modifier: Modifier = Modifier
) {
    // Different animations and messages for different screens
    val (animationResource, mainMessage, subMessage) = when (currentRoute) {
        "today" -> Triple(
            R.raw.reading_animation, // Replace with your actual animation resource name
            stringResource(R.string.empty_today_title),
            stringResource(R.string.empty_today_message)
        )
        "inbox" -> Triple(
            R.raw.travel_is_fun_animation, // Replace with your actual animation resource name
            stringResource(R.string.empty_inbox_title),
            stringResource(R.string.empty_inbox_message)
        )
        "search" -> Triple(
            R.raw.no_search_animation, // Add your search animation here
            stringResource(R.string.empty_search_title),
            ""
        )
        else -> Triple(
            R.raw.default_completed, // Default animation
            stringResource(R.string.empty_default_title),
            stringResource(R.string.empty_default_message)
        )
    }

    // Load the Lottie composition
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(animationResource)
    )

    // Animate the composition
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        speed = 1.0f,
        restartOnPlay = false
    )

    // Smooth entrance animation that works like search
    val componentAlpha by animateFloatAsState(
        targetValue = if (composition != null) 1f else 0f,
        animationSpec = tween(
            durationMillis = 600,
            easing = FastOutSlowInEasing
        ),
        label = "component_alpha"
    )

    val componentScale by animateFloatAsState(
        targetValue = if (composition != null) 1f else 0.8f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "component_scale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp)
            .alpha(componentAlpha)
            .scale(componentScale),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Enhanced Lottie Animation with better loading behavior
        Box(
            modifier = Modifier
                .size(280.dp)
                .offset(y = (-20).dp),
            contentAlignment = Alignment.Center
        ) {
            if (composition != null) {
                LottieAnimation(
                    composition = composition,
                    progress = { progress },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Much cleaner placeholder - invisible until loaded
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0f) // Completely transparent
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Main message with enhanced styling
        Text(
            text = mainMessage,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = LocalDynamicColors.current.greenTomorrow,
            textAlign = TextAlign.Center,
            lineHeight = 32.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Sub message with enhanced styling
        Text(
            text = subMessage,
            fontSize = 18.sp,
            color = LocalDynamicColors.current.mutedText,
            textAlign = TextAlign.Center,
            lineHeight = 26.sp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        // Add some bottom spacing for better visual balance
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun TaskList(
    currentRoute: String,
    searchQuery: String,
    selectedLabel: String?,
    groupedTasks: List<TaskGroup>,
    labelData: List<Pair<String, Int>>,
    viewModel: TaskViewModel,
    undoToastManager: UndoToastManager,
    keyboardController: SoftwareKeyboardController?,
    focusManager: FocusManager,
    listState: LazyListState,
    today: LocalDate,
) {
    val coroutineScope = rememberCoroutineScope()

    // Get the total number of tasks to determine if any exist
    val taskList = viewModel.getPendingTasks.collectAsStateWithLifecycle(initialValue = listOf())
    val totalTasks = taskList.value

    LazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
        when {
            currentRoute == "search" -> {
                when {
                    // Case 1: User has searched/selected label but no results found
                    (searchQuery.isNotBlank() || selectedLabel != null) && groupedTasks.isEmpty() -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "🔍",
                                        fontSize = 48.sp,
                                        modifier = Modifier.padding(bottom = 16.dp)
                                    )
                                    val message = when {
                                        searchQuery.isNotEmpty() -> stringResource(R.string.no_tasks_found_for, searchQuery)
                                        selectedLabel != null -> stringResource(R.string.no_tasks_found_with_label, selectedLabel)
                                        else -> stringResource(R.string.no_tasks_found)
                                    }
                                    Text(
                                        text = message,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.search_try_other),
                                        fontSize = 16.sp,
                                        color = LocalDynamicColors.current.mutedText,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Case 2: No search query and no selected label (default search screen state)
                    searchQuery.isBlank() && selectedLabel == null -> {
                        item {
                            when {
                                // Sub-case 2a: No tasks exist at all - show search animation
                                totalTasks.isEmpty() -> {
                                    LottieEmptyState(currentRoute = currentRoute)
                                }

                                // Sub-case 2b: Tasks exist but no labels - show no labels message
                                totalTasks.isNotEmpty() && labelData.isEmpty() -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "🏷️",
                                                fontSize = 48.sp,
                                                modifier = Modifier.padding(bottom = 16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.no_labels_found),
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = stringResource(R.string.no_labels_message),
                                                fontSize = 16.sp,
                                                color = LocalDynamicColors.current.mutedText,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                    }
                                }

                                // Sub-case 2c: Both tasks and labels exist - show ready to search message
                                totalTasks.isNotEmpty() && labelData.isNotEmpty() -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "🔍",
                                                fontSize = 48.sp,
                                                modifier = Modifier.padding(bottom = 16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.search_ready_title),
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = stringResource(R.string.search_ready_message),
                                                fontSize = 16.sp,
                                                color = LocalDynamicColors.current.mutedText,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                    }
                                }

                                // Fallback case
                                else -> {
                                    LottieEmptyState(currentRoute = currentRoute)
                                }
                            }
                        }
                    }

                    // Case 3: Has search results - show the tasks
                    groupedTasks.isNotEmpty() -> {
                        groupedTasks.forEach { group ->
                            item(key = "header_${group.title}") {
                                TaskGroupHeader(group = group)
                            }

                            items(
                                items = group.tasks,
                                key = { task -> "${group.title}_${task.id}" }
                            ) { task ->
                                SwipeableTaskItem(
                                    task = task,
                                    viewModel = viewModel,
                                    currentRoute = currentRoute,
                                    today = today,
                                    undoToastManager = undoToastManager,
                                    coroutineScope = coroutineScope,
                                    keyboardController = keyboardController,
                                    focusManager = focusManager,
                                    modifier = Modifier.animateItem() // Simple animation!
                                )
                            }

                            item(key = "spacer_${group.title}") {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }

            // Handle other routes (today, inbox)
            (currentRoute == "today" || currentRoute == "inbox") && groupedTasks.isEmpty() -> {
                item {
                    LottieEmptyState(currentRoute = currentRoute)
                }
            }

            // Default case: show tasks for non-search routes
            else -> {
                groupedTasks.forEach { group ->
                    item(key = "header_${group.title}") {
                        TaskGroupHeader(group = group)
                    }

                    items(
                        items = group.tasks,
                        key = { task -> "${group.title}_${task.id}" }
                    ) { task ->
                        SwipeableTaskItem(
                            task = task,
                            viewModel = viewModel,
                            currentRoute = currentRoute,
                            today = today,
                            undoToastManager = undoToastManager,
                            coroutineScope = coroutineScope,
                            keyboardController = keyboardController,
                            focusManager = focusManager,
                            modifier = Modifier.animateItem() // Simple animation!
                        )
                    }

                    item(key = "spacer_${group.title}") {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

/**
 * Share of the row width a swipe must cover before it deletes or reschedules a task.
 *
 * Keep it at half. The threshold counts from the side the finger moves away from, and a finger that
 * holds still goes to the nearest side. With any other value the limit depends on the last move:
 * with 0.6, a row that is swiped away 45% and drifts back a little would still be deleted.
 */
private const val SWIPE_THRESHOLD_FRACTION = 0.5f

// Update SwipeableTaskItem to accept modifier
@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTaskItem(
    task: Task,
    viewModel: TaskViewModel,
    currentRoute: String,
    today: LocalDate,
    undoToastManager: UndoToastManager,
    coroutineScope: CoroutineScope,
    keyboardController: SoftwareKeyboardController?,
    focusManager: FocusManager,
    modifier: Modifier = Modifier
) {
    var cardSize by remember { mutableStateOf(IntSize.Zero) }

    val hapticFeedback = LocalHapticFeedback.current

    // Not rememberSwipeToDismissBoxState: it saves the dismissed value, so a row that Undo brings
    // back would dismiss itself, and delete the task, again.
    val dismissState = remember {
        SwipeToDismissBoxState(
            initialValue = SwipeToDismissBoxValue.Settled,
            // Material 3 defaults to 56 dp, so a small sideways move while scrolling would
            // delete a task. Ask for a large part of the row width instead.
            positionalThreshold = { totalDistance -> totalDistance * SWIPE_THRESHOLD_FRACTION },
        )
    }

    // Runs once the finger is up and the row has settled. Do not move this to
    // confirmValueChange: that also runs in the middle of a drag, so passing halfway would
    // delete the task even when the user swipes back.
    val currentTask by rememberUpdatedState(task)
    val onDismiss: (SwipeToDismissBoxValue) -> Unit = remember(task.id, dismissState) {
        { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.setTaskToUpdate(currentTask)
                    viewModel.setShowDatePicker(true)
                    viewModel.setId(currentTask.id)
                    coroutineScope.launch { dismissState.reset() }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    undoToastManager.showTaskDeletedToast(
                        taskName = currentTask.title,
                        onDelete = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.deleteTask(task.id)
                        },
                        onRestore = {
                            viewModel.restoreTask(task.id)
                        }
                    )
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        }
    }

    Box(modifier = modifier.padding(vertical = 4.dp)) {
        SwipeToDismissBox(
            state = dismissState,
            onDismiss = onDismiss,
            backgroundContent = {
                val direction = dismissState.dismissDirection
                // The share of the row that is swiped away. dismissState.progress stays at 1 until
                // the row passes halfway, so it cannot drive the background.
                val progress = if (cardSize.width > 0) {
                    (abs(dismissState.requireOffset()) / cardSize.width).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val density = LocalDensity.current

                val shouldShowBackground = progress > 0.2f

                val color by animateColorAsState(
                    targetValue = if (shouldShowBackground) {
                        when (direction) {
                            SwipeToDismissBoxValue.StartToEnd -> SwipeDateBackground
                            SwipeToDismissBoxValue.EndToStart -> Color.Red
                            else -> Color.Transparent
                        }
                    } else Color.Transparent,
                    animationSpec = tween(150),
                    label = "swipe_background_color"
                )

                val alignment = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                    else -> Alignment.Center
                }

                val iconScale by animateFloatAsState(
                    targetValue = if (shouldShowBackground) {
                        val baseScale = 0.4f + (progress * 0.8f)
                        val pulseMultiplier = if (progress > 0.7f) {
                            1f + (sin((progress - 0.7f) * 15f) * 0.05f)
                        } else 1f
                        baseScale * pulseMultiplier
                    } else 0f,
                    animationSpec = tween(durationMillis = 100, easing = LinearOutSlowInEasing),
                    label = "icon_scale"
                )

                val iconAlpha by animateFloatAsState(
                    targetValue = if (shouldShowBackground) {
                        when {
                            progress < 0.2f -> 0f
                            progress < 0.5f -> (progress - 0.2f) / 0.3f
                            else -> 1f
                        }
                    } else 0f,
                    animationSpec = tween(durationMillis = 100, easing = LinearOutSlowInEasing),
                    label = "icon_alpha"
                )

                val iconRotation by animateFloatAsState(
                    targetValue = if (shouldShowBackground) {
                        when (direction) {
                            SwipeToDismissBoxValue.StartToEnd -> progress * 12f
                            SwipeToDismissBoxValue.EndToStart -> -progress * 15f
                            else -> 0f
                        }
                    } else 0f,
                    animationSpec = tween(durationMillis = 100, easing = LinearOutSlowInEasing),
                    label = "icon_rotation"
                )

                // Outer Box: fills full row
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Inner Box: slightly shorter than the card, with rounded corners
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (cardSize.height > 0) {
                                    Modifier.height(with(density) { cardSize.height.toDp() } - 4.dp)
                                } else {
                                    Modifier.fillMaxHeight()
                                }
                            )
                            .background(color)
                            .padding(horizontal = 20.dp),
                        contentAlignment = alignment
                    ) {
                        if (shouldShowBackground && iconScale > 0f) {
                            when (direction) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    Box(contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier
                                                .size((40f + (iconScale * 20f)).dp)
                                                .background(
                                                    Color.White.copy(alpha = 0.15f * iconAlpha),
                                                    CircleShape
                                                )
                                        )
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = stringResource(R.string.cd_set_date),
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .scale(iconScale)
                                                .alpha(iconAlpha)
                                                .rotate(iconRotation)
                                        )
                                    }
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    Box(contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier
                                                .size((40f + (iconScale * 25f)).dp)
                                                .background(
                                                    Color.White.copy(alpha = 0.2f * iconAlpha),
                                                    CircleShape
                                                )
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.cd_delete_task),
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .scale(iconScale)
                                                .alpha(iconAlpha)
                                                .rotate(iconRotation)
                                        )
                                    }
                                }
                                else -> {}
                            }
                        }
                    }
                }
            },
            content = {
                Box(modifier = Modifier.onSizeChanged { size ->
                    cardSize = size
                }) {
                    TaskItem(task, viewModel, currentRoute, today, undoToastManager) {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        viewModel.setId(task.id)
                        viewModel.setTaskBeingEdited(true)
                        viewModel.setShowBottomSheet(true)
                    }
                }
            }
        )
    }
}

@Composable
private fun TaskGroupHeader(group: TaskGroup) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(group.color, CircleShape)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.group_header, group.title, group.tasks.size),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = group.color
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}