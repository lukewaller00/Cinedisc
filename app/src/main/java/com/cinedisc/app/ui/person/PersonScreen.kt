package com.cinedisc.app.ui.person

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.data.repository.PersonCredit
import com.cinedisc.app.data.repository.PersonDetails
import com.cinedisc.app.data.repository.TitleRepository
import com.cinedisc.app.ui.components.EmptyState
import com.cinedisc.app.ui.components.PosterImage
import com.cinedisc.app.ui.components.ProfileImage
import com.cinedisc.app.ui.components.SectionHeader
import com.cinedisc.app.ui.components.cinediscCardBorder
import com.cinedisc.app.ui.navigation.Routes
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.LocalCinediscColors
import com.cinedisc.app.ui.theme.rememberWindowWidthTier
import com.cinedisc.app.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PersonUiState(
    val loading: Boolean = true,
    val person: PersonDetails? = null,
    val openingKey: String? = null,
    val error: String? = null,
)

@HiltViewModel
class PersonViewModel @Inject constructor(
    private val titles: TitleRepository,
    handle: SavedStateHandle,
) : ViewModel() {

    private val personId: Int = checkNotNull(handle["id"])

    private val _state = MutableStateFlow(PersonUiState())
    val state: StateFlow<PersonUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { titles.person(personId) }
                .onSuccess { p -> _state.update { it.copy(loading = false, person = p) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load person") } }
        }
    }

    fun openCredit(c: PersonCredit, onReady: (String) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(openingKey = c.key, error = null) }
            runCatching { titles.ensure(c.mediaType, c.tmdbId) }
                .onSuccess {
                    _state.update { it.copy(openingKey = null) }
                    onReady(c.key)
                }
                .onFailure { e ->
                    _state.update { it.copy(openingKey = null, error = e.message) }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(
    nav: NavHostController,
    vm: PersonViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val semantic = LocalCinediscColors.current
    val screenMargin = CinediscSpacing.screenMargin(rememberWindowWidthTier())
    var bioExpanded by remember { mutableStateOf(false) }

    val person = state.person

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = {
                    Text(
                        person?.name ?: "Person",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    person?.imdbId?.takeIf { TitleRepository.IMDB_PERSON_ID_REGEX.matches(it) }?.let { imdb ->
                        TextButton(onClick = {
                            runCatching { uriHandler.openUri("https://www.imdb.com/name/$imdb/") }
                        }) {
                            Text("IMDb")
                            Spacer(Modifier.width(CinediscSpacing.xs))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp))
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            person == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = Icons.Outlined.Person,
                        title = "Couldn't load profile",
                        message = state.error ?: "Unable to fetch person details.",
                        actionLabel = "Retry",
                        onAction = vm::load,
                    )
                }
            }
            else -> {
                val ownedCount = remember(person) { person.credits.count { it.inCollection } }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = CinediscSpacing.xl),
                ) {
                    if (state.openingKey != null) {
                        item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = screenMargin, vertical = CinediscSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProfileImage(
                                path = person.profilePath,
                                modifier = Modifier
                                    .size(96.dp)
                                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs)) {
                                Text(person.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                person.knownFor?.let {
                                    Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                val dates = listOfNotNull(
                                    person.birthday?.let { "Born $it" },
                                    person.deathday?.let { "Died $it" },
                                ).joinToString(" · ")
                                if (dates.isNotEmpty()) {
                                    Text(dates, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                person.placeOfBirth?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (ownedCount > 0) {
                                    Spacer(Modifier.height(CinediscSpacing.xs))
                                    Surface(
                                        color = semantic.positiveContainer,
                                        contentColor = semantic.onPositiveContainer,
                                        shape = MaterialTheme.shapes.small,
                                    ) {
                                        Text(
                                            "$ownedCount in your collection",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    person.biography?.let { bio ->
                        item {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = screenMargin)
                                    .animateContentSize(),
                            ) {
                                Text(
                                    bio,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                    maxLines = if (bioExpanded) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { bioExpanded = !bioExpanded }) {
                                    Text(if (bioExpanded) "Show less" else "Read more")
                                }
                            }
                            Spacer(Modifier.height(CinediscSpacing.sm))
                        }
                    }

                    item {
                        SectionHeader("Filmography (${person.credits.size})")
                    }

                    items(person.credits, key = { it.key }) { credit ->
                        CreditRow(
                            credit = credit,
                            loading = state.openingKey == credit.key,
                            onClick = {
                                vm.openCredit(credit) { key -> nav.navigate(Routes.title(key)) }
                            },
                            modifier = Modifier.padding(horizontal = screenMargin, vertical = CinediscSpacing.xs),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditRow(
    credit: PersonCredit,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalCinediscColors.current
    Card(
        onClick = onClick,
        enabled = !loading,
        shape = MaterialTheme.shapes.medium,
        border = if (credit.inCollection) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        } else {
            cinediscCardBorder()
        },
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (credit.inCollection) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CinediscSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                path = credit.posterPath,
                contentDescription = credit.title,
                mediaType = credit.mediaType,
                size = "w185",
                modifier = Modifier.width(48.dp),
                corner = 8.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xxs)) {
                Text(
                    credit.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    credit.year?.toString(),
                    if (credit.mediaType == MediaType.TV) "TV" else "Movie",
                    credit.role,
                ).joinToString(" · ")
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (loading) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else if (credit.inCollection) {
                Surface(
                    color = semantic.positiveContainer,
                    contentColor = semantic.onPositiveContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                    ) {
                        Icon(Icons.Default.CheckCircle, null, Modifier.size(14.dp))
                        Text("Owned", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
