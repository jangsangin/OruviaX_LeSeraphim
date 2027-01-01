package com.mi.oruviax.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mi.oruviax.R
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ReferenceDetailPage(
    kit: UiKit, entry: ProjectReference, back: () -> Unit, read: (ReferenceLicense) -> Unit,
) {
    val detail = checkNotNull(entry.detail)
    val open = rememberAboutLink()
    val copy = rememberFieldCopy(kit)
    val author = stringResource(entry.credit).substringBefore(" · ")
    kit.Frame(stringResource(R.string.reference_detail_title), back, {}, {}) { padding ->
        kit.PageColumn(padding) {
            kit.ContentCard {
                BasicText(
                    stringResource(entry.name),
                    Modifier.fillMaxWidth().testTag("referenceOverview").semantics { heading() }.padding(20.dp),
                    kit.bodyLarge.copy(
                        color = kit.palette.foreground, fontSize = 21.sp, lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineBreak = LineBreak.Heading,
                    ),
                )
            }

            kit.Group(stringResource(R.string.reference_info), buildList<Slot> {
                add { kit.CopyableDataItem(stringResource(R.string.reference_author), author, copy) }
                detail.version?.let { version ->
                    add { kit.CopyableDataItem(stringResource(R.string.reference_version), version, copy) }
                }
                val field = when {
                    detail.isModule -> R.string.reference_module
                    detail.isArtifact -> R.string.reference_artifact
                    else -> R.string.reference_identifier
                }
                add {
                    kit.CopyableDataItem(stringResource(field), detail.coordinates, copy, Modifier.testTag("referenceCoordinates"))
                }
                detail.revision?.let { revision ->
                    add {
                        kit.CopyableDataItem(stringResource(R.string.reference_revision), revision, copy,
                            Modifier.testTag("referenceRevision"))
                    }
                }
            })

            kit.Group(stringResource(R.string.reference_license), entry.licenses.mapIndexed { index, license ->
                @Composable {
                    kit.Item(
                        license.title,
                        Modifier.testTag(if (index == 0) "referenceLicense" else "referenceLicense$index"),
                        summary = "SPDX  ${license.code} · " + stringResource(R.string.reference_license_text),
                        onClick = { read(license) },
                        trailing = { kit.Chevron() },
                    )
                }
            })

            kit.Group(stringResource(R.string.reference_links), buildList<Slot> {
                add {
                    val label = if (detail.source == null) R.string.reference_source else R.string.reference_website
                    ReferenceLink(kit, stringResource(label), entry.url, "referenceWebsite", open)
                }
                detail.source?.let { source ->
                    add { ReferenceLink(kit, stringResource(R.string.reference_source), source, "referenceSource", open) }
                }
            })
        }
    }
}

@Composable
private fun ReferenceLink(kit: UiKit, label: String, url: String, tag: String, open: (String) -> Unit) {
    kit.Item(
        label, Modifier.testTag(tag),
        summary = url.removePrefix("https://").trimEnd('/'),
        onClick = { open(url) },
        trailing = { kit.Chevron() },
    )
}

@Composable
internal fun ReferenceLicensePage(
    kit: UiKit,
    license: ReferenceLicense,
    back: () -> Unit,
    asset: String = license.asset,
) {
    val assets = LocalContext.current.assets
    val open = rememberAboutLink()
    val body by produceState<String?>(null, license, asset, assets) {
        value = withContext(Dispatchers.IO) {
            fun text(path: String) = assets.open(path).bufferedReader().use { reader ->
                // Reflow the fixed-width text on narrow screens. Preserve headings and paragraph breaks.
                reader.lineSequence().map { it.trim() }.joinToString("\n").trim()
                    .replace(Regex("""(?m)^(.{55,})\n(?=\S)"""), "$1 ")
            }
            try {
                // The LGPL text incorporates the GPL terms by reference.
                if (license == ReferenceLicense.Lgpl) text(asset) + "\n\n" + text(ReferenceLicense.Gpl.asset)
                else text(asset)
            } catch (_: IOException) { "" }
        }
    }
    kit.Frame(license.code, back, {}, {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(null, listOf<Slot>({
                ReferenceLink(kit, license.title, license.url, "referenceLicenseSource", open)
            }))
            kit.ContentCard {
                val text = body
                if (text.isNullOrEmpty()) {
                    val label = if (text == null) R.string.diagnostics_loading else R.string.reference_license_text
                    kit.Item(stringResource(label), onClick = if (text == null) null else ({ open(license.url) }))
                } else {
                    SelectionContainer {
                        BasicText(text, Modifier.fillMaxWidth().padding(18.dp).testTag("referenceLicenseBody"),
                            kit.bodyMedium.copy(color = kit.palette.foreground, fontSize = 14.sp, lineHeight = 22.sp))
                    }
                }
            }
        }
    }
}
