package com.rix.mugenx.feature.settings.guide

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToDrive
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/**
 * Texts of the two setup guides (same content as docs/CLOUD_SYNC.md and docs/WATCH_TOGETHER.md,
 * reduced to what a user needs to set things up).
 */

internal const val RepositoryUrl = "https://github.com/FabioFapi/MugenX"

@Composable
fun CloudSyncSetupGuide(onDismiss: () -> Unit) {
    SetupGuideDialog(
        title = stringResource(Res.string.guide_sync_title),
        subtitle = stringResource(Res.string.guide_sync_subtitle),
        sections = cloudSyncGuideSections(),
        onDismissRequest = onDismiss,
    )
}

@Composable
fun WatchPartySetupGuide(onDismiss: () -> Unit) {
    SetupGuideDialog(
        title = stringResource(Res.string.guide_rooms_title),
        subtitle = stringResource(Res.string.guide_rooms_subtitle),
        sections = watchPartyGuideSections(),
        onDismissRequest = onDismiss,
    )
}

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun cloudSyncGuideSections(): List<GuideSection> {
    val schema by produceState("") {
        value = runCatching { Res.readBytes("files/supabase_schema.sql").decodeToString().trim() }.getOrDefault("")
    }
    return listOf(
        GuideSection(
            stringResource(Res.string.guide_sync_overview_title),
            Icons.Outlined.Cloud,
            listOf(GuideBlock.Paragraph(stringResource(Res.string.guide_sync_overview_text))),
        ),
        GuideSection(
            stringResource(Res.string.guide_sync_choice_title),
            Icons.Outlined.Checklist,
            listOf(GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_choice_points))),
        ),
        GuideSection(
            "Google Drive",
            Icons.Outlined.AddToDrive,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_drive_steps)),
                GuideBlock.Note(stringResource(Res.string.guide_sync_drive_note)),
            ),
        ),
        GuideSection(
            "WebDAV",
            Icons.Outlined.Dns,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_webdav_steps)),
                GuideBlock.Note(stringResource(Res.string.guide_sync_webdav_note)),
            ),
        ),
        GuideSection(
            "Supabase · " + stringResource(Res.string.guide_sync_project_title),
            Icons.Outlined.RocketLaunch,
            listOf(
                GuideBlock.Paragraph(stringResource(Res.string.guide_sync_overview_devices)),
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_project_steps)),
                GuideBlock.Link(stringResource(Res.string.guide_sync_open_supabase), "https://supabase.com/dashboard"),
            ),
        ),
        GuideSection(
            "Supabase · " + stringResource(Res.string.guide_sync_table_title),
            Icons.Outlined.TableChart,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_table_steps)),
                GuideBlock.Code(schema, label = "schema.sql"),
                GuideBlock.Note(stringResource(Res.string.guide_sync_table_note)),
            ),
        ),
        GuideSection(
            "Supabase · " + stringResource(Res.string.guide_sync_auth_title),
            Icons.Outlined.Lock,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_auth_steps)),
                GuideBlock.Note(stringResource(Res.string.guide_sync_auth_private)),
            ),
        ),
        GuideSection(
            "Supabase · " + stringResource(Res.string.guide_sync_keys_title),
            Icons.Outlined.VpnKey,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_keys_steps)),
                GuideBlock.Note(stringResource(Res.string.guide_sync_keys_warning), warning = true),
            ),
        ),
        GuideSection(
            "Supabase · " + stringResource(Res.string.guide_sync_connect_title),
            Icons.AutoMirrored.Outlined.Login,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_connect_steps)),
                GuideBlock.Note(stringResource(Res.string.guide_tv_typing)),
            ),
        ),
        GuideSection(
            stringResource(Res.string.guide_sync_accounts_title),
            Icons.Outlined.Devices,
            listOf(GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_accounts_points))),
        ),
        GuideSection(
            stringResource(Res.string.guide_troubleshooting_title),
            Icons.AutoMirrored.Outlined.HelpOutline,
            listOf(GuideBlock.Steps(stringArrayResource(Res.array.guide_sync_problems))),
        ),
        GuideSection(
            stringResource(Res.string.guide_developers_title),
            Icons.Outlined.Settings,
            listOf(
                GuideBlock.Paragraph(stringResource(Res.string.guide_sync_developers_text)),
                GuideBlock.Code(
                    "mugenx.supabaseUrl=https://<ref>.supabase.co\nmugenx.supabaseKey=<anon / publishable key>",
                    label = "local.properties",
                ),
                GuideBlock.Link(stringResource(Res.string.guide_full_docs), "$RepositoryUrl/blob/main/docs/CLOUD_SYNC.md"),
            ),
        ),
    )
}

@Composable
internal fun watchPartyGuideSections(): List<GuideSection> {
    return listOf(
        GuideSection(
            stringResource(Res.string.guide_rooms_overview_title),
            Icons.Outlined.Groups,
            listOf(
                GuideBlock.Paragraph(stringResource(Res.string.guide_rooms_overview_text)),
                GuideBlock.Note(stringResource(Res.string.guide_rooms_overview_host_only)),
            ),
        ),
        GuideSection(
            stringResource(Res.string.guide_rooms_join_title),
            Icons.AutoMirrored.Outlined.Login,
            listOf(GuideBlock.Steps(stringArrayResource(Res.array.guide_rooms_join_steps))),
        ),
        GuideSection(
            stringResource(Res.string.guide_rooms_deploy_title),
            Icons.Outlined.RocketLaunch,
            listOf(
                GuideBlock.Paragraph(stringResource(Res.string.guide_rooms_deploy_needs)),
                GuideBlock.Steps(stringArrayResource(Res.array.guide_rooms_deploy_steps)),
                GuideBlock.Code(
                    "git clone $RepositoryUrl.git\ncd MugenX/proxy/rooms\nnpx wrangler@4 login\nnpx wrangler@4 deploy",
                    label = stringResource(Res.string.guide_terminal),
                ),
                GuideBlock.Paragraph(stringResource(Res.string.guide_rooms_deploy_test)),
                GuideBlock.Code(
                    "node test-client.mjs https://composestream-rooms.<account>.workers.dev",
                    label = stringResource(Res.string.guide_terminal),
                ),
                GuideBlock.Note(stringResource(Res.string.guide_rooms_deploy_note)),
                GuideBlock.Link(stringResource(Res.string.guide_rooms_open_cloudflare), "https://dash.cloudflare.com/sign-up"),
                GuideBlock.Link(stringResource(Res.string.guide_rooms_open_node), "https://nodejs.org"),
            ),
        ),
        GuideSection(
            stringResource(Res.string.guide_rooms_app_title),
            Icons.Outlined.Dns,
            listOf(
                GuideBlock.Steps(stringArrayResource(Res.array.guide_rooms_app_steps)),
                GuideBlock.Note(stringResource(Res.string.guide_tv_typing)),
            ),
        ),
        GuideSection(
            stringResource(Res.string.guide_rooms_host_title),
            Icons.Outlined.Groups,
            listOf(GuideBlock.Steps(stringArrayResource(Res.array.guide_rooms_host_steps))),
        ),
        GuideSection(
            stringResource(Res.string.guide_rooms_key_title),
            Icons.Outlined.VpnKey,
            listOf(
                GuideBlock.Paragraph(stringResource(Res.string.guide_rooms_key_text)),
                GuideBlock.Code(
                    "openssl rand -hex 24\nnpx wrangler@4 secret put ACCESS_KEY\nnode test-client.mjs https://composestream-rooms.<account>.workers.dev/<ACCESS_KEY>",
                    label = stringResource(Res.string.guide_terminal),
                ),
                GuideBlock.Note(stringResource(Res.string.guide_rooms_key_warning), warning = true),
            ),
        ),
        GuideSection(
            stringResource(Res.string.guide_troubleshooting_title),
            Icons.AutoMirrored.Outlined.HelpOutline,
            listOf(GuideBlock.Steps(stringArrayResource(Res.array.guide_rooms_problems))),
        ),
        GuideSection(
            stringResource(Res.string.guide_developers_title),
            Icons.Outlined.Settings,
            listOf(
                GuideBlock.Paragraph(stringResource(Res.string.guide_rooms_developers_text)),
                GuideBlock.Code("mugenx.roomsUrl=https://composestream-rooms.<account>.workers.dev", label = "local.properties"),
                GuideBlock.Code("cd proxy/rooms\nnpx wrangler@4 dev\nnode test-client.mjs http://127.0.0.1:8787", label = stringResource(Res.string.guide_terminal)),
                GuideBlock.Link(stringResource(Res.string.guide_full_docs), "$RepositoryUrl/blob/main/docs/WATCH_TOGETHER.md"),
            ),
        ),
    )
}
