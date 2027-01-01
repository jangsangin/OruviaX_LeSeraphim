package com.mi.oruviax.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mi.oruviax.R
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.navigation.Pages
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val contributors = listOf("Colorlaris", "Rove24", "zopulus", "ConcerroX", "fishcpy", "HeheJuice", "xiefei-github")

@Composable
internal fun ContributorsPage(kit: UiKit, back: () -> Unit) {
    val open = rememberAboutLink()
    kit.Frame(stringResource(R.string.about_contributors), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(stringResource(R.string.about_contributors_onextbox), contributors.map<String, Slot> { name ->
                {
                    kit.Item(
                        name,
                        summary = when (name) {
                            "Colorlaris", "Rove24" -> stringResource(R.string.about_contributor_accounts, name)
                            else -> "GitHub@$name"
                        },
                        leading = { ContributorAvatar(name) },
                        trailing = { kit.Chevron() },
                        onClick = { open("https://github.com/$name") },
                    )
                }
            })
        }
    }
}

// No avatar requests on startup or in the appearance preview.
private val avatars = LruCache<String, ImageBitmap>(contributors.size)

@Composable
private fun ContributorAvatar(name: String) {
    val avatar by produceState(avatars.get(name), name) {
        if (value == null) value = withContext(Dispatchers.IO) {
            val connection = URL("https://github.com/$name.png?size=160").openConnection() as HttpsURLConnection
            try {
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.inputStream.use { input ->
                    BitmapFactory.decodeStream(input)?.asImageBitmap()?.also { avatars.put(name, it) }
                }
            } catch (_: IOException) {
                null
            } finally {
                connection.disconnect()
            }
        }
    }
    val frame = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp))
    val image = avatar
    when {
        image != null -> Image(image, null, frame, contentScale = ContentScale.Crop)
        name == "Colorlaris" -> Image(painterResource(R.drawable.oruviax_avatar_colorlaris), null, frame, contentScale = ContentScale.Crop)
        else -> Image(painterResource(R.drawable.oruviax_about_github), null, frame,
            colorFilter = ColorFilter.tint(LocalPalette.current.foreground))
    }
}

@Composable
internal fun ReferencesPage(kit: UiKit, navigate: (Page) -> Unit, back: () -> Unit) {
    // Only stable catalogue keys cross activity recreation. Never restore a URL as an external action.
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var licenseCode by rememberSaveable { mutableStateOf<String?>(null) }
    kit.Pages(Page.References) { page, open, pop ->
        val entry = selected?.let { id ->
            projectReferences.firstNotNullOfOrNull { group -> group.items.find { it.detail?.identifier == id } }
        }
        val license = entry?.licenses?.firstOrNull { it.code == licenseCode }
        when {
            page == Page.References -> kit.Frame(stringResource(R.string.about_credits), back, {}, {}) { padding ->
                kit.PageColumn(padding) {
                    kit.Group(null, listOf<Slot>(
                        { kit.JumpItem(stringResource(R.string.about_agreements), "") { navigate(Page.Agreements) } },
                        { kit.JumpItem(stringResource(R.string.onextbox_snapshot_entry), "") { navigate(Page.ONextBoxSnapshot) } },
                    ))
                    kit.ReferenceGroups(projectReferences) {
                        selected = checkNotNull(it.detail).identifier
                        open(Page.ReferenceDetail)
                    }
                }
            }
            page == Page.ReferenceDetail && entry != null ->
                ReferenceDetailPage(kit, entry, pop) {
                    licenseCode = it.code
                    open(Page.ReferenceLicense)
                }
            page == Page.ReferenceLicense && license != null ->
                ReferenceLicensePage(kit, license, pop, entry.detail?.licenseAsset ?: license.asset)
            else -> LaunchedEffect(page) { pop() } // A saved entry may be retired in a later build.
        }
    }
}

@Composable
internal fun UiKit.ReferenceGroups(
    groups: List<ReferenceGroup>, bottomPadding: Dp? = null, onSelect: ((ProjectReference) -> Unit)? = null,
) {
    // The archived ONextBox list keeps its original link behavior.
    val open = rememberAboutLink()
    groups.forEach { group ->
        Group(stringResource(group.title), group.items.map<ProjectReference, Slot> { entry ->
            {
                Item(
                    title = stringResource(entry.name),
                    summary = stringResource(entry.credit),
                    onClick = { if (onSelect != null) onSelect(entry) else open(entry.url) },
                    trailing = { Chevron() },
                )
            }
        }, bottomPadding)
    }
}

@Composable
internal fun AgreementsPage(kit: UiKit, back: () -> Unit) {
    kit.Frame(stringResource(R.string.about_agreements), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) { ProjectAgreement(kit) }
    }
}
