package app.homeplay.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.Prefs
import kotlinx.coroutines.launch

/**
 * Creates the podcast library on the Audiobookshelf server, so you never need its website.
 * Lists the folders the server can see; pick the podcasts one.
 */
@Composable
fun PodcastSetupScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    var busy by remember { mutableStateOf(false) }
    ScreenScaffold(title = "Set Up Podcasts") {
        item {
            Text(
                "Pick the folder on your NAS where podcasts should be saved. Audiobookshelf can only see folders that its Docker container has been given, so these are the ones it can use.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        item {
            Loader("abs-folders", load = { Abs.serverFolders() }) { folders ->
                // Folders Audiobookshelf uses for itself, which must never hold podcasts.
                val own = setOf("/config", "/metadata")
                val usable = folders.filter { it !in own }
                val suggested = usable.firstOrNull { it.trimEnd('/').substringAfterLast('/').contains("podcast", true) }
                Column {
                    if (suggested == null) {
                        Message("There's no podcasts folder yet. Add one to the Audiobookshelf container first (the steps are below), then come back here.")
                    }
                    usable.forEach { f ->
                        val isSuggested = f == suggested
                        val looksLikeBooks = !isSuggested && Regex("audiobook|book", RegexOption.IGNORE_CASE).containsMatchIn(f)
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !busy) {
                                if (looksLikeBooks) {
                                    Toast.makeText(ctx, "That looks like your audiobooks folder. Podcasts need a folder of their own.", Toast.LENGTH_LONG).show()
                                    return@clickable
                                }
                                busy = true
                                scope.launch {
                                    try {
                                        val id = Abs.createLibrary("Podcasts", f, "podcast")
                                        Prefs.podcastLibraryId = id
                                        LoadCache.clear()
                                        Toast.makeText(ctx, "Podcast library created. Now find some shows to add.", Toast.LENGTH_LONG).show()
                                        nav.pop()
                                        nav.push(Screen.PodcastSearch)
                                    } catch (e: Exception) {
                                        Toast.makeText(ctx, "Couldn't create it: ${e.message}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        busy = false
                                    }
                                }
                            }.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (isSuggested) Icons.Filled.Star else Icons.Filled.Folder, null, tint = if (isSuggested) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f, style = MaterialTheme.typography.bodyLarge)
                                if (isSuggested) Text("Use this one", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                if (looksLikeBooks) Text("Your audiobooks, don't use", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 58.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Text(
                        "No podcasts folder? On your NAS, open the Docker settings for the Audiobookshelf container and add a volume: pick or create a folder on the NAS (for example a Podcasts folder), and set the container path to /podcasts. Restart the container, then come back to this page.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}
